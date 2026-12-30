import Foundation
import CryptoKit
import Security

enum WireError: Error, Equatable {
    case invalidHex, invalidMessage, invalidFix, invalidSequence, randomFailure, authentication
}

enum WireProtocol {
    static let version = "KAOSGPS1"
    static let maxLine = 256

    static func hex(_ bytes: Data) -> String {
        bytes.map { String(format: "%02x", $0) }.joined()
    }

    static func unhex(_ text: String, bytes: Int) throws -> Data {
        let characters = Array(text.utf8)
        guard characters.count == bytes * 2 else { throw WireError.invalidHex }
        func digit(_ value: UInt8) throws -> UInt8 {
            switch value {
            case 48...57: return value - 48
            case 65...70: return value - 55
            case 97...102: return value - 87
            default: throw WireError.invalidHex
            }
        }
        var result = Data()
        for index in stride(from: 0, to: characters.count, by: 2) {
            let high = try digit(characters[index])
            let low = try digit(characters[index + 1])
            result.append((high << 4) | low)
        }
        return result
    }

    static func randomNonce() throws -> Data {
        var bytes = [UInt8](repeating: 0, count: 16)
        let result = bytes.withUnsafeMutableBytes { buffer in
            SecRandomCopyBytes(kSecRandomDefault, buffer.count, buffer.baseAddress!)
        }
        guard result == errSecSuccess else { throw WireError.randomFailure }
        return Data(bytes)
    }

    private static func transcript(_ role: String, server: Data, client: Data) -> Data {
        var bytes = Data("\(version)/\(role)".utf8)
        bytes.append(server)
        bytes.append(client)
        return bytes
    }

    static func proof(secret: Data, role: String, server: Data, client: Data) -> Data {
        Data(HMAC<SHA256>.authenticationCode(
            for: transcript(role, server: server, client: client),
            using: SymmetricKey(data: secret)))
    }

    static func verifyServer(secret: Data, server: Data, client: Data, proof: Data) -> Bool {
        HMAC<SHA256>.isValidAuthenticationCode(
            proof, authenticating: transcript("server", server: server, client: client),
            using: SymmetricKey(data: secret))
    }

    static func sessionKey(secret: Data, server: Data, client: Data) -> Data {
        Data(proof(secret: secret, role: "key", server: server, client: client).prefix(16))
    }

    static func encode(key: Data, sequence: Int64, fix: PhoneGpsFix) throws -> String {
        guard fix.isValid else { throw WireError.invalidFix }
        guard sequence > 0, key.count == 16 else { throw WireError.invalidSequence }
        var plain = Data([fix.simulated ? 1 : 0])
        for value in [fix.latitude, fix.longitude, fix.accuracyMeters, fix.speedMps,
                      fix.speedAccuracyMps, fix.courseDegrees] {
            appendBigEndian(value.bitPattern, to: &plain)
        }
        appendBigEndian(UInt64(fix.ageMillis), to: &plain)
        var iv = Data(repeating: 0, count: 4)
        appendBigEndian(UInt64(sequence), to: &iv)
        let nonce = try AES.GCM.Nonce(data: iv)
        let sealed = try AES.GCM.seal(plain, using: SymmetricKey(data: key),
                                      nonce: nonce, authenticating: Data(version.utf8))
        var ciphertext = sealed.ciphertext
        ciphertext.append(sealed.tag)
        return "\(sequence):\(hex(ciphertext))"
    }

    private static func appendBigEndian(_ value: UInt64, to data: inout Data) {
        var big = value.bigEndian
        Swift.withUnsafeBytes(of: &big) { data.append(contentsOf: $0) }
    }
}

// TCP may fragment a line or deliver multiple lines. Never accumulate an unbounded buffer.
struct LineDecoder {
    private var pending = Data()

    mutating func append(_ bytes: Data) throws -> [String] {
        var result: [String] = []
        for byte in bytes {
            if byte == 10 {
                guard !pending.isEmpty else { throw WireError.invalidMessage }
                result.append(String(decoding: pending, as: UTF8.self))
                pending.removeAll(keepingCapacity: true)
            } else {
                guard (32...126).contains(byte), pending.count < WireProtocol.maxLine else {
                    throw WireError.invalidMessage
                }
                pending.append(byte)
            }
        }
        return result
    }
}
