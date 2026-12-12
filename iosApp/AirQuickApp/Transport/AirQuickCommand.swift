import Foundation

struct AirQuickCommand: Decodable {
    let action: String
    let id: String?
    let deviceId: String?
    let qr: Bool?
    let url: String?
    let urls: [String]?
    let text: String?
    let accept: Bool?
    let direction: String?
    let deviceName: String?
    let mediaSaveDestination: String?

    static let maxTextBytes = 4 * 1024 * 1024

    static func validText(_ text: String) -> Bool {
        !text.isEmpty && text.utf8.count <= maxTextBytes
    }

    static func decode(_ json: String) -> AirQuickCommand? {
        // A single UTF-8 control byte can take six bytes in the JSON envelope (\u0000).
        guard json.utf8.count <= 6 * maxTextBytes + 2048, let data = json.data(using: .utf8) else { return nil }
        return try? JSONDecoder().decode(Self.self, from: data)
    }

    static func validID(_ id: String?) -> Bool {
        guard let id = id, !id.isEmpty, id.utf8.count <= 128 else { return false }
        return !id.unicodeScalars.contains { CharacterSet.controlCharacters.contains($0) }
    }
}
