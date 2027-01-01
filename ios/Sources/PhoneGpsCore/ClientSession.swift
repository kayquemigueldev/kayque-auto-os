import Foundation

// Single-use per TCP connection. An authenticated server proof is mandatory
// before any location can be encoded by this state machine.
struct ClientSession {
    enum Response: Equatable {
        case send(String), authenticated, acknowledged
    }
    private enum Phase: Equatable {
        case hello, serverProof, ready, acknowledgement
    }

    private var phase = Phase.hello
    private let secret: Data
    private let client: Data
    private var server = Data()
    private var key = Data()
    private var sequence: Int64 = 0

    init(secret: Data, nonce: Data) throws {
        guard secret.count == 16, nonce.count == 16 else { throw WireError.invalidHex }
        self.secret = secret
        self.client = nonce
    }

    var canSend: Bool { phase == .ready }

    mutating func receive(_ line: String) throws -> Response {
        let fields = line.split(separator: " ", omittingEmptySubsequences: false)
        switch phase {
        case .hello:
            guard fields.count == 2, fields[0] == WireProtocol.version else {
                throw WireError.invalidMessage
            }
            server = try WireProtocol.unhex(String(fields[1]), bytes: 16)
            let proof = WireProtocol.proof(secret: secret, role: "client", server: server, client: client)
            phase = .serverProof
            return .send("AUTH \(WireProtocol.hex(client)) \(WireProtocol.hex(proof))")
        case .serverProof:
            guard fields.count == 2, fields[0] == "AUTHOK",
                  let proof = try? WireProtocol.unhex(String(fields[1]), bytes: 32),
                  WireProtocol.verifyServer(secret: secret, server: server, client: client, proof: proof) else {
                throw WireError.authentication
            }
            key = WireProtocol.sessionKey(secret: secret, server: server, client: client)
            phase = .ready
            return .authenticated
        case .acknowledgement:
            guard line == "OK" else { throw WireError.invalidMessage }
            phase = .ready
            return .acknowledged
        case .ready:
            throw WireError.invalidMessage
        }
    }

    mutating func frame(_ fix: PhoneGpsFix) throws -> String {
        guard canSend, sequence < Int64.max else { throw WireError.invalidSequence }
        let next = sequence + 1
        let encoded = try WireProtocol.encode(key: key, sequence: next, fix: fix)
        sequence = next
        phase = .acknowledgement
        return encoded
    }
}

/// Initial pairing failures are bounded. After confirmed delivery, an explicitly
/// started sharing session can ride out outages with capped retry intervals.
/// The caller must still stop on invalid server proof/protocol, user stop,
/// permission revocation; suspend transport when no fresh location is available.
struct ConnectionRetryPolicy {
    private(set) var confirmed = false
    private(set) var consecutiveFailures = 0

    mutating func recordAcknowledgement() {
        confirmed = true
        consecutiveFailures = 0
    }

    mutating func recordDisconnect() -> TimeInterval? {
        consecutiveFailures = min(consecutiveFailures + 1, 5)
        if !confirmed && consecutiveFailures >= 5 { return nil }
        return [3.0, 6.0, 12.0, 24.0, 30.0][consecutiveFailures - 1]
    }
}
