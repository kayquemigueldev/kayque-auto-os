import Foundation

enum LocalEndpoint {
    static let port: UInt16 = 8765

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
