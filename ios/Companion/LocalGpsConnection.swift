import Foundation
@preconcurrency import Network
@preconcurrency import CoreBluetooth

// The connection and model are isolated to the main actor. Network.framework
// delivers callbacks on the explicitly supplied main queue.
@MainActor
final class LocalGpsConnection {
    enum Event {
        case waitingForCentral, authenticating, authenticated, acknowledged
        case disconnected(String), invalidReceiver
    }

    var onEvent: ((Event) -> Void)?
    private let address: IPv4Address?
    private let bleService: UUID?
    private var ble: BleGpsLink?
    private var session: ClientSession
    private var decoder = LineDecoder()
    private var connection: NWConnection?
    private var deadlineID = UUID()
    private var stopped = false
    private var startedReceiving = false

    init(address: String, secret: Data) throws {
        let service = LocalEndpoint.bleService(address)
        let ip = LocalEndpoint.address(address).flatMap { IPv4Address($0) }
        guard service != nil || ip != nil else { throw WireError.invalidMessage }
        self.address = ip
        self.bleService = service
        self.session = try ClientSession(secret: secret, nonce: WireProtocol.randomNonce())
    }

    var canSend: Bool { !stopped && session.canSend }

    func start() {
        guard connection == nil, ble == nil, !stopped else { return }
        if let service = bleService {
            let link = BleGpsLink(service: service)
            ble = link
            link.onData = { [weak self] data in self?.handleRead(data, closed: false) }
            link.onFailure = { [weak self] in self?.fail("Bluetooth indisponível ou central desconectada.") }
            link.onSubscribed = { [weak self] in
                self?.armDeadline(seconds: 12)
                self?.onEvent?(.authenticating)
            }
            armDeadline(seconds: 40)
            onEvent?(.waitingForCentral)
            link.start()
            return
        }
        guard let address = address else { return }
        let parameters = NWParameters.tcp
        // Do not send location over the mobile data interface.
        parameters.prohibitedInterfaceTypes = [.cellular]
        let port = NWEndpoint.Port(rawValue: LocalEndpoint.port)!
        let socket = NWConnection(host: .ipv4(address), port: port, using: parameters)
        connection = socket
        socket.stateUpdateHandler = { [weak self] state in
            Task { @MainActor [weak self] in self?.handleState(state) }
        }
        armDeadline(seconds: 8)
        socket.start(queue: .main)
    }

    func send(_ fix: PhoneGpsFix) {
        guard canSend else { return }
        do {
            let frame = try session.frame(fix)
            armDeadline(seconds: bleService == nil ? 3 : 5)
            write(frame)
        } catch {
            fail("Não foi possível preparar a leitura GPS.")
        }
    }

    func close() {
        guard !stopped else { return }
        stopped = true
        deadlineID = UUID()
        connection?.stateUpdateHandler = nil
        connection?.cancel()
        connection = nil
        ble?.close()
        ble = nil
        onEvent = nil
    }

    private func armDeadline(seconds: TimeInterval) {
        let id = UUID()
        deadlineID = id
        DispatchQueue.main.asyncAfter(deadline: .now() + seconds) { [weak self] in
            guard let self = self, !self.stopped, self.deadlineID == id else { return }
            self.fail(self.bleService == nil ? "Central sem resposta. Confira o IP, a chave e a rede local."
                : "Central BLE sem resposta. Abra o Companion e volte ao dashboard.")
        }
    }

    private func handleState(_ state: NWConnection.State) {
        guard !stopped else { return }
        switch state {
        case .ready:
            guard !startedReceiving else { return }
            startedReceiving = true
            armDeadline(seconds: bleService == nil ? 3 : 5)
            onEvent?(.authenticating)
            receive()
        case .failed(_), .cancelled:
            fail("Conexão encerrada. Confira a rede e o dashboard.")
        case .waiting(_):
            // The local-network permission prompt may still be visible.
            // Leave the bounded connection deadline active.
            break
        default: break
        }
    }

    private func receive() {
        guard !stopped, let socket = connection else { return }
        socket.receive(minimumIncompleteLength: 1, maximumLength: 257) { [weak self] data, _, complete, error in
            Task { @MainActor [weak self] in
                self?.handleRead(data, closed: complete || error != nil)
            }
        }
    }

    private func handleRead(_ data: Data?, closed: Bool) {
        guard !stopped else { return }
        if closed {
            fail("Central desconectada. Confira o dashboard e a chave.")
            return
        }
        do {
            if let data = data {
                let lines = try decoder.append(data)
                for line in lines {
                    guard !stopped else { return }
                    try handle(line)
                }
            }
            receive()
        } catch {
            // Never continue talking to a server that fails protocol validation.
            finish(.invalidReceiver)
        }
    }

    private func handle(_ line: String) throws {
        switch try session.receive(line) {
        case .send(let response):
            armDeadline(seconds: bleService == nil ? 3 : 5)
            write(response)
        case .authenticated:
            deadlineID = UUID()
            onEvent?(.authenticated)
        case .acknowledged:
            deadlineID = UUID()
            onEvent?(.acknowledged)
        }
    }

    private func write(_ line: String) {
        guard !stopped else { return }
        if let ble = ble {
            ble.write(Data((line + "\n").utf8))
            return
        }
        connection?.send(content: Data((line + "\n").utf8), completion: .contentProcessed { [weak self] error in
            if error != nil {
                Task { @MainActor [weak self] in self?.fail("Não foi possível enviar à central.") }
            }
        })
    }

    private func fail(_ message: String) { finish(.disconnected(message)) }

    private func finish(_ event: Event) {
        guard !stopped else { return }
        let callback = onEvent
        close()
        callback?(event)
    }
}


/// The iPhone is the GATT peripheral. The central sends the authenticated
/// protocol challenge by writing RX, and receives phone replies via TX indications.
@MainActor
private final class BleGpsLink: NSObject, @preconcurrency CBPeripheralManagerDelegate {
    private let serviceId: CBUUID
    private let rxId = CBUUID(string: "8217a001-539d-4867-ae35-7711ea9b7a01")
    private let txId = CBUUID(string: "8217a002-539d-4867-ae35-7711ea9b7a01")
    private var peripheral: CBPeripheralManager?
    private var service: CBMutableService?
    private var rx: CBMutableCharacteristic?
    private var tx: CBMutableCharacteristic?
    private var peer: CBCentral?
    private var outgoing: [Data] = []
    private var closed = false
    var onData: ((Data) -> Void)?
    var onSubscribed: (() -> Void)?
    var onFailure: (() -> Void)?

    init(service: UUID) {
        serviceId = CBUUID(nsuuid: service)
        super.init()
    }

    func start() {
        guard peripheral == nil, !closed else { return }
        peripheral = CBPeripheralManager(delegate: self, queue: .main)
    }

    func close() {
        guard !closed else { return }
        closed = true
        if let peripheral = peripheral, peripheral.state == .poweredOn {
            peripheral.stopAdvertising()
            peripheral.removeAllServices()
        }
        peripheral?.delegate = nil
        peripheral = nil
        service = nil
        rx = nil
        tx = nil
        peer = nil
        outgoing.removeAll()
        onData = nil
        onSubscribed = nil
        onFailure = nil
    }

    private func fail() {
        guard !closed else { return }
        let callback = onFailure
        close()
        callback?()
    }

    func peripheralManagerDidUpdateState(_ peripheral: CBPeripheralManager) {
        guard !closed else { return }
        switch peripheral.state {
        case .poweredOn:
            guard service == nil else { return }
            let rx = CBMutableCharacteristic(type: rxId, properties: [.write], value: nil, permissions: [.writeable])
            let tx = CBMutableCharacteristic(type: txId, properties: [.indicate], value: nil, permissions: [])
            let service = CBMutableService(type: serviceId, primary: true)
            service.characteristics = [rx, tx]
            self.rx = rx
            self.tx = tx
            self.service = service
            peripheral.add(service)
        case .unknown: break
        default: fail()
        }
    }

    func peripheralManager(_ peripheral: CBPeripheralManager, didAdd service: CBService, error: Error?) {
        guard !closed else { return }
        guard error == nil, service.uuid == serviceId else { fail(); return }
        peripheral.startAdvertising([CBAdvertisementDataServiceUUIDsKey: [serviceId]])
    }

    func peripheralManagerDidStartAdvertising(_ peripheral: CBPeripheralManager, error: Error?) {
        if !closed, error != nil { fail() }
    }

    func peripheralManager(_ peripheral: CBPeripheralManager, central: CBCentral,
                           didSubscribeTo characteristic: CBCharacteristic) {
        guard !closed, characteristic.uuid == txId, peer == nil else { return }
        guard central.maximumUpdateValueLength >= 20 else { fail(); return }
        peer = central
        peripheral.stopAdvertising()
        onSubscribed?()
    }

    func peripheralManager(_ peripheral: CBPeripheralManager, central: CBCentral,
                           didUnsubscribeFrom characteristic: CBCharacteristic) {
        guard !closed, characteristic.uuid == txId, peer?.identifier == central.identifier else { return }
        // A new subscriber must use a fresh protocol session with fresh nonces.
        fail()
    }

    func peripheralManager(_ peripheral: CBPeripheralManager, didReceiveWrite requests: [CBATTRequest]) {
        guard !closed, let request = requests.first else { return }
        guard requests.count == 1, request.central.identifier == peer?.identifier,
              request.characteristic.uuid == rxId, request.offset == 0,
              let data = request.value, !data.isEmpty, data.count <= 20 else {
            peripheral.respond(to: request, withResult: .requestNotSupported)
            if request.central.identifier == peer?.identifier { fail() }
            return
        }
        peripheral.respond(to: request, withResult: .success)
        onData?(data)
    }

    func write(_ data: Data) {
        guard !closed, peer != nil, !data.isEmpty, data.count <= 257,
              outgoing.count + (data.count + 19) / 20 <= 16 else { fail(); return }
        for offset in stride(from: 0, to: data.count, by: 20) {
            outgoing.append(data.subdata(in: offset..<min(offset + 20, data.count)))
        }
        pump()
    }

    private func pump() {
        guard !closed, let peripheral = peripheral, let peer = peer, let tx = tx else { return }
        while !outgoing.isEmpty {
            if !peripheral.updateValue(outgoing[0], for: tx, onSubscribedCentrals: [peer]) { return }
            outgoing.removeFirst()
        }
    }

    func peripheralManagerIsReady(toUpdateSubscribers peripheral: CBPeripheralManager) { pump() }
}
