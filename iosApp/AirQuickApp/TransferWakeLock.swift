import Foundation

struct TransferWakeLock {
    private var transfers = Set<String>()
    var isActive = false
    var shouldKeepAwake: Bool { isActive && !transfers.isEmpty }

    mutating func startOutgoing(_ json: String) {
        guard let object = Self.object(json), object["action"] as? String == "send",
              let id = object["id"] as? String, !id.isEmpty, id.utf8.count <= 128,
              !id.unicodeScalars.contains(where: CharacterSet.controlCharacters.contains) else { return }
        transfers.insert("outgoing:" + id)
    }

    mutating func update(_ json: String) {
        guard let object = Self.object(json) else { return }
        if object["type"] as? String == "qr" {
            if ["send", "receive"].contains(object["mode"] as? String) { transfers.insert("qr") }
            else { transfers.remove("qr") }
            return
        }
        guard object["type"] as? String == "transfer",
              let direction = object["direction"] as? String, ["incoming", "outgoing"].contains(direction),
              let id = object["id"] as? String, !id.isEmpty,
              let state = object["state"] as? String else { return }
        let key = direction + ":" + id
        switch state {
        case "connecting", "waiting", "consent", "sending", "receiving": transfers.insert(key)
        case "saving": transfers.insert(key)
        case "finished", "failed", "cancelled": transfers.remove(key)
        default: break
        }
    }

    mutating func background() { isActive = false }

    private static func object(_ json: String) -> [String: Any]? {
        guard let data = json.data(using: .utf8) else { return nil }
        return (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
    }
}
