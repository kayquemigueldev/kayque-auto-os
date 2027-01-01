import Foundation

enum LocalEndpoint {
    static let port: UInt16 = 8765

    // The BLE service is a randomly generated UUID, not an IP or remote URI.
    static func bleService(_ input: String) -> UUID? {
        let value = input.trimmingCharacters(in: .whitespacesAndNewlines)
        guard value.hasPrefix("ble2:") else { return nil }
        let raw = String(value.dropFirst(5))
        guard raw.utf8.count == 36, let uuid = UUID(uuidString: raw),
              uuid.uuidString.lowercased() == raw.lowercased() else { return nil }
        return uuid
    }

    static func transportAddress(_ input: String) -> String? {
        if let service = bleService(input) { return "ble2:" + service.uuidString.lowercased() }
        return address(input)
    }

    // Accept only the numeric local IPv4 displayed by the Android setup dialog.
    // Never resolve hostnames or connect to arbitrary public servers.
    static func address(_ input: String) -> String? {
        let value = input.trimmingCharacters(in: .whitespacesAndNewlines)
        let parts = value.split(separator: ":", omittingEmptySubsequences: false)
        guard parts.count == 1 || (parts.count == 2 && parts[1] == "8765") else { return nil }
        let address = String(parts[0])
        let octets = address.split(separator: ".", omittingEmptySubsequences: false)
        guard octets.count == 4 else { return nil }
        var bytes: [UInt8] = []
        for octet in octets {
            guard (1...3).contains(octet.count),
                  octet.utf8.allSatisfy({ (48...57).contains($0) }),
                  let number = UInt8(octet), String(number) == String(octet) else { return nil }
            bytes.append(number)
        }
        let local = bytes[0] == 10
            || (bytes[0] == 172 && (16...31).contains(bytes[1]))
            || (bytes[0] == 192 && bytes[1] == 168)
            || (bytes[0] == 169 && bytes[1] == 254 && (1...254).contains(bytes[2]))
        return local ? address : nil
    }
}

/// Parse only our versioned local invitation; never open URLs found in arbitrary QR codes.
struct PairingPayload {
    let address: String
    let key: String

    static func parse(_ raw: String) -> PairingPayload? {
        guard raw.utf8.count <= 80 else { return nil }
        let parts = raw.split(separator: "|", omittingEmptySubsequences: false)
        guard parts.count == 3, parts[2].utf8.count == 32,
              parts[2].utf8.allSatisfy({ (48...57).contains($0) || (65...70).contains($0) || (97...102).contains($0) })
        else { return nil }
        let key = String(parts[2]).lowercased()
        if parts[0] == "KAOSBLE2", let uuid = LocalEndpoint.bleService("ble2:" + String(parts[1])),
           uuid.uuidString.lowercased() == String(parts[1]).lowercased() {
            return PairingPayload(address: "ble2:" + uuid.uuidString.lowercased(), key: key)
        }
        guard parts[0] == "KAOSGPS1",
              let ip = LocalEndpoint.address(String(parts[1])),
              String(parts[1]) == "\(ip):\(LocalEndpoint.port)" else { return nil }
        return PairingPayload(address: String(parts[1]), key: key)
    }
}
