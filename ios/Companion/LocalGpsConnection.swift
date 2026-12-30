import Foundation
@preconcurrency import Network

// The connection and model are isolated to the main actor. Network.framework
// delivers callbacks on the explicitly supplied main queue.
@MainActor
final class LocalGpsConnection {
    enum Event {
        case authenticating, authenticated, acknowledged
        case disconnected(String), invalidReceiver
    }

    var onEvent: ((Event) -> Void)?
    private let address: IPv4Address
    private var session: ClientSession
    private var decoder = LineDecoder()
    private var connection: NWConnection?
    private var deadlineID = UUID()
    private var stopped = false
    private var startedReceiving = false

    init(address: String, secret: Data) throws {
        guard let local = LocalEndpoint.address(address), let ip = IPv4Address(local) else {
            throw WireError.invalidMessage
        }
        self.address = ip
        self.session = try ClientSession(secret: secret, nonce: WireProtocol.randomNonce())
    }

    var canSend: Bool { !stopped && session.canSend }

    func start() {
        guard connection == nil, !stopped else { return }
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
            armDeadline(seconds: 3)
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
            armDeadline(seconds: 3)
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
            armDeadline(seconds: 3)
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
