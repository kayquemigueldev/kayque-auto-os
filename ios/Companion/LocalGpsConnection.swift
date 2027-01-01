import Foundation
@preconcurrency import Network
@preconcurrency import CoreBluetooth

// The connection and model are isolated to the main actor. Network.framework
// delivers callbacks on the explicitly supplied main queue.
@MainActor
final class LocalGpsConnection {
    enum Event {
        case authenticating, authenticated, acknowledged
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
            armDeadline(seconds: 25)
            onEvent?(.authenticating)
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
            self.fail("Central sem resposta. Confira o IP, a chave e a rede local.")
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


/// A service-filtered CoreBluetooth central. All callbacks arrive on the main queue.
/// A fresh WireProtocol session is created by LocalGpsConnection on each reconnect.
@MainActor
private final class BleGpsLink: NSObject, @preconcurrency CBCentralManagerDelegate, @preconcurrency CBPeripheralDelegate {
    private let serviceId: CBUUID
    private let rxId = CBUUID(string: "8217a001-539d-4867-ae35-7711ea9b7a01")
    private let txId = CBUUID(string: "8217a002-539d-4867-ae35-7711ea9b7a01")
    private var central: CBCentralManager?
    private var peripheral: CBPeripheral?
    private var rx: CBCharacteristic?
    private var outgoing: [Data] = []
    private var writing = false
    private var closed = false
    var onData: ((Data) -> Void)?
    var onFailure: (() -> Void)?

    init(service: UUID) {
        serviceId = CBUUID(nsuuid: service)
        super.init()
    }

    func start() {
        guard central == nil, !closed else { return }
        central = CBCentralManager(delegate: self, queue: .main)
    }

    func close() {
        guard !closed else { return }
        closed = true
        central?.stopScan()
        if let peripheral = peripheral {
            peripheral.delegate = nil
            central?.cancelPeripheralConnection(peripheral)
        }
        central?.delegate = nil
        peripheral = nil
        central = nil
        rx = nil
        outgoing.removeAll()
        onData = nil
        onFailure = nil
    }

    private func fail() {
        guard !closed else { return }
        let callback = onFailure
        close()
        callback?()
    }

    func centralManagerDidUpdateState(_ central: CBCentralManager) {
        guard !closed else { return }
        switch central.state {
        case .poweredOn:
            if peripheral == nil { central.scanForPeripherals(withServices: [serviceId], options: nil) }
        case .unknown, .resetting: break
        default: fail()
        }
    }

    func centralManager(_ central: CBCentralManager, didDiscover peripheral: CBPeripheral,
                        advertisementData: [String: Any], rssi RSSI: NSNumber) {
        guard !closed, self.peripheral == nil else { return }
        self.peripheral = peripheral
        central.stopScan()
        peripheral.delegate = self
        central.connect(peripheral, options: nil)
    }

    func centralManager(_ central: CBCentralManager, didConnect peripheral: CBPeripheral) {
        guard !closed, self.peripheral === peripheral else { return }
        peripheral.discoverServices([serviceId])
    }

    func centralManager(_ central: CBCentralManager, didFailToConnect peripheral: CBPeripheral, error: Error?) {
        if self.peripheral === peripheral { fail() }
    }

    func centralManager(_ central: CBCentralManager, didDisconnectPeripheral peripheral: CBPeripheral, error: Error?) {
        if self.peripheral === peripheral { fail() }
    }

    func peripheral(_ peripheral: CBPeripheral, didDiscoverServices error: Error?) {
        guard !closed, self.peripheral === peripheral else { return }
        guard error == nil, let service = peripheral.services?.first(where: { $0.uuid == serviceId })
        else { fail(); return }
        peripheral.discoverCharacteristics([rxId, txId], for: service)
    }

    func peripheral(_ peripheral: CBPeripheral, didDiscoverCharacteristicsFor service: CBService, error: Error?) {
        guard !closed, self.peripheral === peripheral else { return }
        guard error == nil, service.uuid == serviceId,
              let rx = service.characteristics?.first(where: { $0.uuid == rxId }),
              let tx = service.characteristics?.first(where: { $0.uuid == txId }),
              rx.properties.contains(.write), tx.properties.contains(.indicate)
        else { fail(); return }
        self.rx = rx
        peripheral.setNotifyValue(true, for: tx)
    }

    func peripheral(_ peripheral: CBPeripheral, didUpdateNotificationStateFor characteristic: CBCharacteristic,
                    error: Error?) {
        guard !closed, self.peripheral === peripheral else { return }
        if error != nil || characteristic.uuid != txId || !characteristic.isNotifying { fail() }
    }

    func peripheral(_ peripheral: CBPeripheral, didUpdateValueFor characteristic: CBCharacteristic, error: Error?) {
        guard !closed, self.peripheral === peripheral else { return }
        guard error == nil, characteristic.uuid == txId, let data = characteristic.value,
              !data.isEmpty, data.count <= 20 else { fail(); return }
        onData?(data)
    }

    func write(_ data: Data) {
        guard !closed, rx != nil, !data.isEmpty, data.count <= 257, outgoing.count <= 16
        else { fail(); return }
        for offset in stride(from: 0, to: data.count, by: 20) {
            outgoing.append(data.subdata(in: offset..<min(offset + 20, data.count)))
        }
        pump()
    }

    private func pump() {
        guard !closed, !writing, !outgoing.isEmpty, let peripheral = peripheral, let rx = rx else { return }
        writing = true
        peripheral.writeValue(outgoing.removeFirst(), for: rx, type: .withResponse)
    }

    func peripheral(_ peripheral: CBPeripheral, didWriteValueFor characteristic: CBCharacteristic, error: Error?) {
        guard !closed, self.peripheral === peripheral else { return }
        guard error == nil, characteristic.uuid == rxId, writing else { fail(); return }
        writing = false
        pump()
    }
}
