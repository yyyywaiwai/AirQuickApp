import Foundation

final class AQNearbyBridge: NSObject {
    static let shared = AQNearbyBridge()
    var qr: AQNearbyBridge? { self }
    var discoveredDevices: [[String: Any]] = []
    var qrStops = 0
    let qrFixture = AQQRPairing.sender().urlString
    var qrScans: [String] = []
    func beginQRSend() -> String? { qrFixture }
    func beginQRReceive(_ scanned: String) -> Bool {
        qrScans.append(scanned)
        return scanned == "fixture" || AQQRPairing.receiver(scanned: scanned) != nil
    }
    func stopQR() { qrStops += 1 }
    var discoveries = 0
    var receivers = 0
    var responses: [(String, Bool)] = []
    var destinations: [URL] = []
    var sentTexts: [String] = []
    var cancelledTransfers: [String] = []
    var cancelledOutgoing: [String] = []
    var outgoingCancellationAccepted = true
    var identityRefreshes = 0
    func refreshLocalIdentity() { identityRefreshes += 1 }
    func startDiscovery() { discoveries += 1 }
    func stopDiscovery() { discoveries -= 1 }
    func startReceiving() { receivers += 1 }
    func stopReceiving() { receivers -= 1 }
    func respond(to id: String, accept: Bool, destination: URL?) {
        responses.append((id, accept))
        if let destination { destinations.append(destination) }
    }
    func cancelOutgoingTransfer(_ id: String) -> Bool { cancelledOutgoing.append(id); return outgoingCancellationAccepted }
    func cancelTransfer(_ id: String) { cancelledTransfers.append(id) }
    func send(to: String, text: String, identifier: String) { sentTexts.append(text) }
    func send(to: String, urls: [URL], identifier: String) {}
}

final class MockBackgroundExecution: AirQuickBackgroundExecuting {
    var onExpiration: (() -> Void)?
    var isRunning = false
    var available = true
    var begins = 0
    var completions: [Bool] = []
    var progress = 0.0
    func begin() { begins += 1; isRunning = available }
    func update(progress: Double) { self.progress = progress }
    func end(success: Bool) { if isRunning { completions.append(success) }; isRunning = false }
}
func AQOutgoingURLsAreSupported(_ urls: [URL]) -> Bool { !urls.isEmpty }
struct RemoteDeviceInfo {
    enum DeviceType: Int32 {
        case unknown = 0, phone, tablet, computer
        static func fromRawValue(value: Int) -> DeviceType { DeviceType(rawValue: Int32(value)) ?? .unknown }
    }
}

struct AirQuickPhotoSaveResult {
    let savedCount: Int
    let failedCount: Int
    let error: String
    var removedURLs: [URL] = []
    var cleanupFailedCount: Int = 0
}
enum AirQuickPhotos {
    static var requests: [[URL]] = []
    static var completions: [(AirQuickPhotoSaveResult) -> Void] = []
    static func isMedia(_ url: URL) -> Bool { ["jpg", "png", "mov", "mp4"].contains(url.pathExtension.lowercased()) }
    static func save(_ urls: [URL], completion: @escaping (AirQuickPhotoSaveResult) -> Void) {
        requests.append(urls); completions.append(completion)
    }
}


enum AirQuickThumbnails {
    static var requests: [[URL]] = []
    static var preview = "fixture-preview"
    static var deferCompletion = false
    static var completions: [(String) -> Void] = []
    static func load(_ urls: [URL], completion: @escaping (String) -> Void) {
        requests.append(urls)
        if deferCompletion { completions.append(completion) }
        else { completion(preview) }
    }
}
