import Foundation

func check(_ condition: @autoclosure () -> Bool, line: Int = #line) { precondition(condition(), "line \(line)") }
MainActor.assumeIsolated {
    let navigation = AirQuickNavigation()
    var events: [String] = []
    check(!navigation.quickAction("unknown"))
    navigation.open(.send)
    check(navigation.quickAction("airquick.receive"))
    navigation.attach { events.append(AirQuickNavigation.eventJSON($0)) }
    let receive = #"{"type":"navigate","screen":"receive"}"#
    check(events == [receive])
    navigation.attach { events.append(AirQuickNavigation.eventJSON($0)) }
    check(navigation.quickAction("airquick.receive"))
    check(events == [receive, receive])
    let link = URL(string: "airquickapp://receive")!
    for value in ["airquickapp://receive?accept=1", "airquickapp://receive#key=anything",
                  "airquickapp://user@receive", "airquickapp://receive/peer", "airquickapp://receive:80",
                  "airquickapp://send", "airquickapp://qrcode#key=anything", "https://receive"] {
        check(!navigation.openReceiveLink(URL(string: value)!))
    }
    check(navigation.openReceiveLink(link))
    check(events == [receive, receive, receive])
    let cold = AirQuickNavigation()
    check(cold.openReceiveLink(link))
    cold.attach { events.append(AirQuickNavigation.eventJSON($0)) }
    check(events == [receive, receive, receive, receive])
}
print("AirQuickNavigation cold and warm start, Quick Action and receive-only URL tests passed")

check(AirQuickCommand.decode(#"{"action":"respond","id":"id","accept":true}"#)?.accept == true)
check(AirQuickCommand.decode(#"{"action":"deleteDownload","url":"file:///tmp/a.txt"}"#)?.url == "file:///tmp/a.txt")
check(AirQuickCommand.decode(#"{"action":"deleteAllDownloads"}"#)?.action == "deleteAllDownloads")
check(AirQuickCommand.decode(#"{"action":"respond","accept":"true"}"#) == nil)
check(AirQuickCommand.decode("not json") == nil)
let escaped = String(repeating: "\u{0001}", count: AirQuickCommand.maxTextBytes)
let escapedData = try JSONSerialization.data(withJSONObject: ["action": "send", "id": "edge", "deviceId": "peer", "text": escaped])
check(AirQuickCommand.decode(String(decoding: escapedData, as: UTF8.self))?.text == escaped)
check(AirQuickCommand.validText(escaped))
check(!AirQuickCommand.validText(escaped + "a") && !AirQuickCommand.validText(""))

check(AirQuickCommand.validID("peer-1"))
check(!AirQuickCommand.validID(""))
check(!AirQuickCommand.validID("a\nb"))
check(!AirQuickCommand.validID(String(repeating: "a", count: 129)))
print("AirQuickCommand tests passed")

let suiteName = "AirQuickTransportTests.\(UUID().uuidString)"
let preferences = UserDefaults(suiteName: suiteName)!
defer { preferences.removePersistentDomain(forName: suiteName) }
let background = MockBackgroundExecution()
let transport = AirQuickTransport(defaults: preferences, background: background)
var events: [[String: Any]] = []
transport.onEvent = { json in
    guard let data = json.data(using: .utf8), let event = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { preconditionFailure("Invalid event") }
    events.append(event)
}
func command(_ fields: [String: Any]) {
    transport.command(json: String(data: try! JSONSerialization.data(withJSONObject: fields), encoding: .utf8)!)
}
transport.command(json: #"{"action":"status"}"#)
check(events.last?["mediaSaveDestination"] as? String == "photos")
check(events.last?["deviceType"] as? Int == 1)
check(events.last?["appVersion"] is String && events.last?["appBuild"] is String)
command(["action": "setDeviceName", "deviceName": "  受信用 iPhone 📱  "])
check(events.last?["deviceName"] as? String == "受信用 iPhone 📱")
check(AQNearbyBridge.shared.identityRefreshes == 1)
check(UserDefaults(suiteName: suiteName)?.string(forKey: AQAppDeviceNameDefaultsKey) == "受信用 iPhone 📱")
check(EndpointInfo(data: EndpointInfo(name: AQCurrentHostName(defaults: preferences), deviceType: AQCurrentDeviceType()).serialize())?.name == "受信用 iPhone 📱")
for name in ["", "  \n  ", "a\nb", "a\u{7f}b", "a\u{85}b", String(repeating: "a", count: 101), String(repeating: "あ", count: 34)] {
    command(["action": "setDeviceName", "deviceName": name])
    check(events.last?["code"] as? String == "invalid_device_name")
    check(preferences.string(forKey: AQAppDeviceNameDefaultsKey) == "受信用 iPhone 📱")
}
for name in [String(repeating: "a", count: 100), String(repeating: "あ", count: 33) + "a"] {
    command(["action": "setDeviceName", "deviceName": name])
    check(events.last?["deviceName"] as? String == name)
}
command(["action": "setMediaSaveDestination", "mediaSaveDestination": "app"])
check(events.last?["mediaSaveDestination"] as? String == "app")
check(UserDefaults(suiteName: suiteName)?.string(forKey: "AirQuickApp.mediaSaveDestination") == "app")
command(["action": "setMediaSaveDestination", "mediaSaveDestination": "invalid"])
check(events.last?["code"] as? String == "invalid_save_destination")
check(preferences.string(forKey: "AirQuickApp.mediaSaveDestination") == "app")
command(["action": "setMediaSaveDestination", "mediaSaveDestination": "photos"])
transport.command(json: #"{"action":"startDiscovery"}"#)
transport.command(json: #"{"action":"startDiscovery"}"#)
check(AQNearbyBridge.shared.discoveries == 1)
check(events.last?["type"] as? String == "status")
check(events.last?["discovering"] as? Bool == true)
transport.command(json: #"{"action":"startReceiving"}"#)
check(AQNearbyBridge.shared.receivers == 1)
transport.setSuspended(true)
check(AQNearbyBridge.shared.receivers == 0)
check(AQNearbyBridge.shared.discoveries == 0)
check(events.last?["discovering"] as? Bool == false)
transport.setSuspended(true)
check(AQNearbyBridge.shared.discoveries == 0)
transport.setSuspended(false)
check(AQNearbyBridge.shared.receivers == 1)
check(AQNearbyBridge.shared.discoveries == 1)
check(events.last?["discovering"] as? Bool == true)
transport.setSuspended(true)
transport.command(json: #"{"action":"send","id":"offline","deviceId":"peer","text":"hello"}"#)
check(events.last?["error"] as? String == "backgrounded")
transport.command(json: #"{"action":"stopReceiving"}"#)
transport.command(json: #"{"action":"stopDiscovery"}"#)
transport.setSuspended(false)
check(AQNearbyBridge.shared.receivers == 0)
check(AQNearbyBridge.shared.discoveries == 0)
transport.command(json: #"{"action":"startDiscovery"}"#)
check(AQNearbyBridge.shared.discoveries == 1)
transport.command(json: #"{"action":"respond","id":"pending","accept":false}"#)
check(AQNearbyBridge.shared.responses.isEmpty)
check(events.last?["code"] as? String == "invalid_consent")
NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared, userInfo: ["id": "pending", "direction": "incoming", "state": "consent"])
transport.command(json: #"{"action":"respond","id":"pending","accept":false}"#)
transport.command(json: #"{"action":"respond","id":"pending","accept":false}"#)
check(AQNearbyBridge.shared.responses.count == 1)
transport.command(json: #"{"action":"send","id":"tx","deviceId":"peer","text":"hello"}"#)
check(transport.prefersBLE(for: "peer") && !transport.prefersBLE(for: "elsewhere"))
check(AQNearbyBridge.shared.sentTexts == ["hello"])
transport.command(json: #"{"action":"send","id":"tx","deviceId":"peer","text":"again"}"#)
check(AQNearbyBridge.shared.sentTexts == ["hello"])
let resultURL = URL(fileURLWithPath: "/test.txt")
NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared, userInfo: ["id": "pending", "direction": "incoming", "state": "finished", "urls": [resultURL]])
check((events.last?["urls"] as? [String]) == [resultURL.absoluteString])
check(events.last?["state"] as? String == "finished")
check(AirQuickPhotos.requests.isEmpty)

let photo = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".jpg")
let video = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".mov")
try Data("original photo".utf8).write(to: photo)
try Data("original video".utf8).write(to: video)
defer { try? FileManager.default.removeItem(at: photo); try? FileManager.default.removeItem(at: video) }
let photoInfo: [AnyHashable: Any] = ["id": "photos", "direction": "incoming", "state": "finished", "urls": [photo, resultURL, video]]
NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared, userInfo: photoInfo)
check(AirQuickPhotos.requests == [[photo, video]])
check(Thread.isMainThread)
check(events.last?["state"] as? String == "saving")
check(events.last?["thumbnail"] as? String == AirQuickThumbnails.preview)
check(events.last?["id"] as? String == "photos")
check((events.last?["urls"] as? [String]) == [photo, resultURL, video].map(\.absoluteString))
let eventCount = events.count
NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared, userInfo: photoInfo)
for late in ["receiving", "failed", "cancelled"] {
    NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared, userInfo: ["id": "photos", "direction": "incoming", "state": late])
}
check(events.count == eventCount && AirQuickPhotos.requests.count == 1)
transport.command(json: #"{"action":"cancel","id":"photos","direction":"incoming"}"#)
check(AQNearbyBridge.shared.cancelledTransfers.isEmpty)
let completion = AirQuickPhotos.completions.removeFirst()
completion(AirQuickPhotoSaveResult(savedCount: 1, failedCount: 1, error: "photo_save_failed", removedURLs: [photo]))
check(events.last?["state"] as? String == "finished")
check(events.last?["photoSavedCount"] as? Int == 1)
check(events.last?["photoFailedCount"] as? Int == 1)
check(events.last?["photoSaveError"] as? String == "photo_save_failed")
check((events.last?["urls"] as? [String]) == [resultURL, video].map(\.absoluteString))
check(events.last?["photoCleanupFailedCount"] as? Int == 0)
check((try? Data(contentsOf: photo)) == Data("original photo".utf8))
check((try? Data(contentsOf: video)) == Data("original video".utf8))
let afterCompletion = events.count
completion(AirQuickPhotoSaveResult(savedCount: 2, failedCount: 0, error: ""))
NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared, userInfo: photoInfo)
NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared, userInfo: ["id": "photos", "direction": "incoming", "state": "receiving"])
check(events.count == afterCompletion && AirQuickPhotos.requests.count == 1)
let deniedInfo: [AnyHashable: Any] = ["id": "denied", "direction": "incoming", "state": "finished", "urls": [photo]]
NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared, userInfo: deniedInfo)
check(events.last?["state"] as? String == "saving")
check(events.last?["thumbnail"] as? String == AirQuickThumbnails.preview)
AirQuickPhotos.completions.removeFirst()(AirQuickPhotoSaveResult(savedCount: 0, failedCount: 1, error: "photo_permission_denied"))
check(events.last?["state"] as? String == "finished")
check(events.last?["photoSaveError"] as? String == "photo_permission_denied")
check((try? Data(contentsOf: photo)) == Data("original photo".utf8))
for id in ["first-concurrent", "second-concurrent"] {
    NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared,
                                    userInfo: ["id": id, "direction": "incoming", "state": "finished", "urls": [photo]])
}
check(AirQuickPhotos.completions.count == 2)
let firstCompletion = AirQuickPhotos.completions.removeFirst()
let secondCompletion = AirQuickPhotos.completions.removeFirst()
secondCompletion(AirQuickPhotoSaveResult(savedCount: 1, failedCount: 0, error: ""))
check(events.last?["id"] as? String == "second-concurrent")
check(events.last?["photoSavedCount"] as? Int == 1)
let concurrentCount = events.count
NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared,
                                userInfo: ["id": "first-concurrent", "direction": "incoming", "state": "failed"])
check(events.count == concurrentCount)
firstCompletion(AirQuickPhotoSaveResult(savedCount: 1, failedCount: 0, error: "", cleanupFailedCount: 1))
check(events.last?["id"] as? String == "first-concurrent")
check(events.last?["photoSaveError"] as? String == "")
check(events.last?["photoCleanupFailedCount"] as? Int == 1)
check(events.last?["urls"] as? [String] == [photo.absoluteString])
command(["action": "setMediaSaveDestination", "mediaSaveDestination": "app"])
let requestsBeforeAppSave = AirQuickPhotos.requests.count
NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared,
                                userInfo: ["id": "app-only", "direction": "incoming", "state": "finished", "urls": [photo, video]])
check(events.last?["state"] as? String == "finished")
check(events.last?["urls"] as? [String] == [photo, video].map(\.absoluteString))
check(AirQuickPhotos.requests.count == requestsBeforeAppSave)
check((try? Data(contentsOf: photo)) == Data("original photo".utf8))
check((try? Data(contentsOf: video)) == Data("original video".utf8))
command(["action": "setMediaSaveDestination", "mediaSaveDestination": "photos"])
NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared,
                                userInfo: ["id": "photos-only", "direction": "incoming", "state": "finished", "urls": [photo, video]])
check(events.last?["state"] as? String == "saving")
check(events.last?["thumbnail"] as? String == AirQuickThumbnails.preview)
// Changing the destination applies to the next completed transfer, not an active Photos transaction.
command(["action": "setMediaSaveDestination", "mediaSaveDestination": "app"])
AirQuickPhotos.completions.removeFirst()(AirQuickPhotoSaveResult(savedCount: 2, failedCount: 0, error: "", removedURLs: [photo, video]))
check(events.last?["state"] as? String == "finished")
check((events.last?["urls"] as? [String])?.isEmpty == true)
check(events.last?["photoSavedCount"] as? Int == 2)
transport.command(json: #"{"action":"stopDiscovery"}"#)
check(AQNearbyBridge.shared.discoveries == 0)
NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared, userInfo: ["id": "tx", "direction": "outgoing", "state": "failed", "error": "sensitive path"])
check(events.last?["error"] as? String == "transfer_failed")
check(!transport.prefersBLE(for: "peer"))
for extra in ["", "!"] {
    let text = String(repeating: "📱", count: 1024) + extra
    command(["action": "send", "id": "size", "deviceId": "peer", "text": text])
    check(transport.prefersBLE(for: "peer") == extra.isEmpty)
    NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared,
                                    userInfo: ["id": "size", "direction": "outgoing", "state": "finished"])
    check(!transport.prefersBLE(for: "peer"))
}
do {
    let file = try FileManager.default.url(for: .cachesDirectory, in: .userDomainMask, appropriateFor: nil, create: true)
        .appendingPathComponent(UUID().uuidString)
    defer { try? FileManager.default.removeItem(at: file) }
    func checkPath(_ urls: [String], ble: Bool) {
        command(["action": "send", "id": "file-size", "deviceId": "peer", "urls": urls])
        check(transport.prefersBLE(for: "peer") == ble)
        NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared,
                                        userInfo: ["id": "file-size", "direction": "outgoing", "state": "finished"])
    }
    try Data(count: 65536).write(to: file)
    checkPath([file.absoluteString], ble: true)
    checkPath([file.absoluteString, file.absoluteString], ble: false)
    try Data(count: 65537).write(to: file)
    checkPath([file.absoluteString], ble: false)
    checkPath(["https://example.com/"], ble: true)
    checkPath(["https://example.com/" + String(repeating: "a", count: 4096)], ble: false)
}
let outside = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
try Data("test".utf8).write(to: outside)
defer { try? FileManager.default.removeItem(at: outside) }
let invalidFile: [String: Any] = ["action": "send", "id": "outside", "deviceId": "peer", "urls": [outside.absoluteString]]
let invalidJSON = String(data: try JSONSerialization.data(withJSONObject: invalidFile), encoding: .utf8)!
transport.command(json: invalidJSON)
check(events.last?["type"] as? String == "transfer")
check(events.last?["state"] as? String == "failed")
check(events.last?["id"] as? String == "outside")
check(events.last?["error"] as? String == "invalid_file")
print("AirQuickTransport tests passed")
let testRoot = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString, isDirectory: true)
defer { try? FileManager.default.removeItem(at: testRoot) }
do {
    let root = testRoot.appendingPathComponent("FolderReceived", isDirectory: true)
    for number in 0...1 {
        let batch = try AirQuickDownloads.makeDestination(root: root)
        let files = try ["CD1", "CD2/奥"].map { part -> URL in
            let dir = batch.appendingPathComponent("Album (2024)/" + part, isDirectory: true)
            try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
            let file = dir.appendingPathComponent("same.jpg")
            try Data("\(number)".utf8).write(to: file)
            return file
        }
        let published = AirQuickDownloads.publishFolder(files, in: batch)
        let name = number == 0 ? "Album (2024)" : "Album (2024) (1)"
        check(!FileManager.default.fileExists(atPath: batch.path))
        check(published.map(\.path) == ["CD1", "CD2/奥"].map { root.path + "/" + name + "/" + $0 + "/same.jpg" })
        check(published.allSatisfy { (try? Data(contentsOf: $0)) == Data("\(number)".utf8) })
    }
    let history = try AirQuickDownloads.files(root: root)
    check(history.count == 4 && Set(history.compactMap { $0["parentFolder"] as? String }).count == 4)
    let batch = try AirQuickDownloads.makeDestination(root: root)
    let loose = batch.appendingPathComponent("loose.txt")
    let nested = batch.appendingPathComponent("folder/nested.txt")
    check(AirQuickDownloads.publishFolder([loose, nested], in: batch) == [loose, nested])
    try FileManager.default.createSymbolicLink(at: batch.appendingPathComponent("folder"), withDestinationURL: root)
    check(AirQuickDownloads.publishFolder([nested], in: batch) == [nested])
    print("Folder publication, duplicate folder naming, history and mixed transfers passed")
}
let received = testRoot.appendingPathComponent("Received", isDirectory: true)
let first = try AirQuickDownloads.makeDestination(root: received)
let second = try AirQuickDownloads.makeDestination(root: received)
let empty = try AirQuickDownloads.makeDestination(root: received)
check(first != second && second != empty && first != empty)
let firstFile = first.appendingPathComponent("Shared Text.txt")
let secondFile = second.appendingPathComponent("Shared Text.txt")
try Data("one".utf8).write(to: firstFile)
try Data("two".utf8).write(to: secondFile)
try Data("hidden".utf8).write(to: first.appendingPathComponent(".hidden"))
let external = testRoot.appendingPathComponent("external", isDirectory: true)
try FileManager.default.createDirectory(at: external, withIntermediateDirectories: true)
try Data("secret".utf8).write(to: external.appendingPathComponent("secret.txt"))
try FileManager.default.createSymbolicLink(at: received.appendingPathComponent("outside"), withDestinationURL: external)
let files = try AirQuickDownloads.files(root: received)
check(files.count == 2)
check(files.allSatisfy { $0["name"] as? String == "Shared Text.txt" })
let parents = files.compactMap { ($0["url"] as? String).flatMap(URL.init(string:))?.deletingLastPathComponent().lastPathComponent }
check(Set(parents) == Set([first.lastPathComponent, second.lastPathComponent]))
check(files.allSatisfy { $0["size"] as? Int == 3 })
let absentFiles = try AirQuickDownloads.files(root: testRoot.appendingPathComponent("absent"))
check(absentFiles.isEmpty)

// AirQuickDownloads.deleteFile & deleteAll safety and cleanup tests.
let siblingFile = second.appendingPathComponent("Second.txt")
try Data("sibling".utf8).write(to: siblingFile)
let externalFile = external.appendingPathComponent("secret.txt")
let fileSymlink = second.appendingPathComponent("link.txt")
try FileManager.default.createSymbolicLink(at: fileSymlink, withDestinationURL: externalFile)

func expectThrows(_ block: () throws -> Void, line: Int = #line) {
    do {
        try block()
        preconditionFailure("Expected throw at line \(line)")
    } catch {}
}

// Reject outside paths, non-file URLs, directories, and symlinks without touching targets.
expectThrows { try AirQuickDownloads.deleteFile(at: externalFile, root: received) }
expectThrows { try AirQuickDownloads.deleteFile(at: URL(string: "https://example.com/file.txt")!, root: received) }
expectThrows { try AirQuickDownloads.deleteFile(at: received.appendingPathComponent("outside/secret.txt"), root: received) }
expectThrows { try AirQuickDownloads.deleteFile(at: fileSymlink, root: received) }
expectThrows { try AirQuickDownloads.deleteFile(at: second, root: received) }
check(FileManager.default.fileExists(atPath: externalFile.path))
check(FileManager.default.fileExists(atPath: fileSymlink.path))

// Reject deleting files in excluded (active transfer) directories.
let excludedPath = first.standardizedFileURL.resolvingSymlinksInPath().path
expectThrows { try AirQuickDownloads.deleteFile(at: firstFile, root: received, excludingDirectories: [excludedPath]) }
check(FileManager.default.fileExists(atPath: firstFile.path))

// Deleting one file in a multi-file directory removes only that file and keeps the directory.
try AirQuickDownloads.deleteFile(at: secondFile, root: received)
check(!FileManager.default.fileExists(atPath: secondFile.path))
check(FileManager.default.fileExists(atPath: siblingFile.path))
check(FileManager.default.fileExists(atPath: second.path))

// Deleting an already-missing file inside received is a no-op.
try AirQuickDownloads.deleteFile(at: secondFile, root: received)

// Deleting the sole non-hidden file in first leaves hidden file + dir intact, while a clean single-file dir is pruned.
let soloDir = try AirQuickDownloads.makeDestination(root: received)
let soloFile = soloDir.appendingPathComponent("solo.txt")
try Data("solo".utf8).write(to: soloFile)
try AirQuickDownloads.deleteFile(at: soloFile, root: received)
check(!FileManager.default.fileExists(atPath: soloFile.path))
check(!FileManager.default.fileExists(atPath: soloDir.path))

// deleteAll respects excludingDirectories, deletes remaining regular files, and never touches external symlink targets.
expectThrows { try AirQuickDownloads.deleteAll(root: received, excludingDirectories: [excludedPath]) }
check(FileManager.default.fileExists(atPath: firstFile.path))
check(!FileManager.default.fileExists(atPath: siblingFile.path))
check(FileManager.default.fileExists(atPath: externalFile.path))

try AirQuickDownloads.deleteAll(root: received)
let remainingAfterDeleteAll = try AirQuickDownloads.files(root: received)
check(remainingAfterDeleteAll.isEmpty)
check(FileManager.default.fileExists(atPath: received.path))
check(FileManager.default.fileExists(atPath: externalFile.path))

// AirQuickTransport deleteDownload / deleteAllDownloads integration with isolated downloadsRoot.
do {
    let transportDownloads = testRoot.appendingPathComponent("TransportReceived", isDirectory: true)
    let dlBackground = MockBackgroundExecution()
    // Both transports observe the same mock bridge. Only the one accepting this batch should import photos.
    let dlSuite = suiteName + ".downloads"
    let dlPreferences = UserDefaults(suiteName: dlSuite)!
    defer { dlPreferences.removePersistentDomain(forName: dlSuite) }
    let dlTransport = AirQuickTransport(defaults: dlPreferences, background: dlBackground, downloadsRoot: transportDownloads)
    var dlEvents: [[String: Any]] = []
    dlTransport.onEvent = { json in
        guard let data = json.data(using: .utf8), let event = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { preconditionFailure("Invalid event") }
        dlEvents.append(event)
    }
    func dlCommand(_ fields: [String: Any]) {
        dlTransport.command(json: String(data: try! JSONSerialization.data(withJSONObject: fields), encoding: .utf8)!)
    }
    let td1 = try AirQuickDownloads.makeDestination(root: transportDownloads)
    let td2 = try AirQuickDownloads.makeDestination(root: transportDownloads)
    let tf1 = td1.appendingPathComponent("one.txt")
    let tf2 = td2.appendingPathComponent("two.txt")
    try Data("1".utf8).write(to: tf1)
    try Data("2".utf8).write(to: tf2)
    dlCommand(["action": "listDownloads"])
    check((dlEvents.last?["files"] as? [[String: Any]])?.count == 2)
    let listedURLs = (dlEvents.last?["files"] as? [[String: Any]])?.compactMap { $0["url"] as? String } ?? []
    check(listedURLs.count == 2)
    let oneURL = listedURLs.first { $0.hasSuffix("one.txt") }!
    dlCommand(["action": "deleteDownload", "url": externalFile.absoluteString])
    check(dlEvents.last?["type"] as? String == "error" && dlEvents.last?["code"] as? String == "invalid_file")
    check(FileManager.default.fileExists(atPath: externalFile.path))
    dlCommand(["action": "deleteDownload", "url": oneURL])
    check(dlEvents.last?["type"] as? String == "history")
    check((dlEvents.last?["files"] as? [[String: Any]])?.count == 1)
    check(!FileManager.default.fileExists(atPath: tf1.path))
    check(!FileManager.default.fileExists(atPath: td1.path))
    dlCommand(["action": "deleteAllDownloads"])
    check(dlEvents.last?["type"] as? String == "history")
    check((dlEvents.last?["files"] as? [[String: Any]])?.isEmpty == true)
    check(!FileManager.default.fileExists(atPath: tf2.path))
    check(!FileManager.default.fileExists(atPath: td2.path))

    // Active incoming transfer destination is protected from deleteDownload / deleteAllDownloads until terminal.
    NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared,
                                    userInfo: ["id": "active-dl", "direction": "incoming", "state": "consent"])
    dlCommand(["action": "respond", "id": "active-dl", "accept": true])
    let activeDest = AQNearbyBridge.shared.destinations.last!
    let activeFile = activeDest.appendingPathComponent("in-progress.bin")
    try Data("partial".utf8).write(to: activeFile)
    dlCommand(["action": "deleteDownload", "url": activeFile.absoluteString])
    check(dlEvents.last?["type"] as? String == "error" && dlEvents.last?["code"] as? String == "delete_failed")
    check(FileManager.default.fileExists(atPath: activeFile.path))
    NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared,
                                    userInfo: ["id": "active-dl", "direction": "incoming", "state": "finished", "urls": [activeFile]])
    dlCommand(["action": "deleteDownload", "url": activeFile.absoluteString])
    check(dlEvents.last?["type"] as? String == "history" && (dlEvents.last?["files"] as? [[String: Any]])?.isEmpty == true)
    check(!FileManager.default.fileExists(atPath: activeFile.path))

    // A photo sent in a folder must not be imported and removed from the tree.
    dlCommand(["action": "setMediaSaveDestination", "mediaSaveDestination": "photos"])
    let beforeFolder = AirQuickPhotos.requests.count
    NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared,
                                    userInfo: ["id": "album", "direction": "incoming", "state": "consent"])
    dlCommand(["action": "respond", "id": "album", "accept": true])
    let nested = AQNearbyBridge.shared.destinations.last!.appendingPathComponent("Album/CD1/cover.jpg")
    try FileManager.default.createDirectory(at: nested.deletingLastPathComponent(), withIntermediateDirectories: true)
    try Data("cover".utf8).write(to: nested)
    NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared,
                                    userInfo: ["id": "album", "direction": "incoming", "state": "finished", "urls": [nested]])
    let cover = transportDownloads.appendingPathComponent("Album/CD1/cover.jpg")
    check((try? Data(contentsOf: cover)) == Data("cover".utf8))
    check(dlEvents.last?["state"] as? String == "finished")
    check(dlEvents.last?["urls"] as? [String] == [cover.absoluteString])
    check(AirQuickPhotos.requests.count == beforeFolder)
}
print("AirQuickDownloads tests passed")

// Late progress and duplicate completion cannot restart a transfer during preview work.
AirQuickThumbnails.deferCompletion = true
let delayedInfo: [AnyHashable: Any] = ["id": "preview-pending", "direction": "incoming", "state": "finished", "urls": [photo]]
let beforePreview = events.count
let beforeSave = AirQuickPhotos.requests.count
NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared, userInfo: delayedInfo)
NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared, userInfo: delayedInfo)
NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared, userInfo: ["id": "preview-pending", "direction": "incoming", "state": "failed"])
check(events.count == beforePreview)
check(AirQuickThumbnails.completions.count == 1)
check(AirQuickPhotos.requests.count == beforeSave)
command(["action": "cancel", "id": "preview-pending", "direction": "incoming"])
check(AQNearbyBridge.shared.cancelledTransfers.isEmpty)
command(["action": "setMediaSaveDestination", "mediaSaveDestination": "photos"])
AirQuickThumbnails.completions.removeFirst()("delayed-preview")
check(events.last?["state"] as? String == "finished")
check(events.last?["thumbnail"] as? String == "delayed-preview")
check(AirQuickPhotos.requests.count == beforeSave)
print("Thumbnail event ordering tests passed")

// Only foreground Send / Accept creates a lease; idle background discovery is not a transfer.
AirQuickThumbnails.deferCompletion = false
let documents = try FileManager.default.url(for: .documentDirectory, in: .userDomainMask, appropriateFor: nil, create: true)
let receiveRoot = documents.appendingPathComponent("Received", isDirectory: true)
let rootExisted = FileManager.default.fileExists(atPath: receiveRoot.path)
defer {
    for destination in AQNearbyBridge.shared.destinations { try? FileManager.default.removeItem(at: destination) }
    if !rootExisted, (try? FileManager.default.contentsOfDirectory(atPath: receiveRoot.path).isEmpty) == true {
        try? FileManager.default.removeItem(at: receiveRoot)
    }
}
func transferEvent(_ id: String, _ direction: String, _ state: String, _ extra: [String: Any] = [:]) {
    let fields: [String: Any] = ["id": id, "direction": direction, "state": state]
    NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared,
                                    userInfo: fields.merging(extra) { _, value in value })
}
command(["action": "startReceiving"])
command(["action": "startDiscovery"])
let idleBegins = background.begins
transport.setSuspended(true)
check(!background.isRunning && background.begins == idleBegins)
check(AQNearbyBridge.shared.receivers == 0 && AQNearbyBridge.shared.discoveries == 0)
transport.setSuspended(false)
transferEvent("bg-receive", "incoming", "consent")
command(["action": "respond", "id": "bg-receive", "accept": true])
check(background.isRunning && background.begins == idleBegins + 1)
transport.setSuspended(true)
check(AQNearbyBridge.shared.receivers == 1 && AQNearbyBridge.shared.discoveries == 0)
transferEvent("bg-receive", "incoming", "receiving", ["progress": 0.5])
check(background.progress == 0.5)
let beforeUnapproved = events.count
transferEvent("unapproved-background", "incoming", "consent")
check(events.count == beforeUnapproved)
check(AQNearbyBridge.shared.responses.last?.0 == "unapproved-background" && AQNearbyBridge.shared.responses.last?.1 == false)
transferEvent("bg-receive", "incoming", "finished", ["urls": [photo]])
check(background.isRunning && events.last?["state"] as? String == "saving")
check(AQNearbyBridge.shared.receivers == 0)
AirQuickPhotos.completions.removeFirst()(AirQuickPhotoSaveResult(savedCount: 1, failedCount: 0, error: ""))
check(!background.isRunning && background.completions.last == true)
check(events.contains { $0["id"] as? String == "bg-receive" && $0["state"] as? String == "finished" })
transport.setSuspended(false)

command(["action": "send", "id": "bg-send", "deviceId": "peer", "text": "background"])
check(background.isRunning)
transport.setSuspended(true)
transferEvent("bg-send", "outgoing", "sending", ["progress": 0.75])
check(background.progress == 0.75)
background.onExpiration?()
check(!background.isRunning && background.completions.last == false)
check(AQNearbyBridge.shared.cancelledOutgoing.contains("bg-send"))
check(!transport.prefersBLE(for: "peer"))
check(events.contains { $0["id"] as? String == "bg-send" && $0["error"] as? String == "background_expired" })
let afterExpiry = events.count
transferEvent("bg-send", "outgoing", "sending", ["progress": 0.9])
transferEvent("bg-send", "outgoing", "finished")
check(events.count == afterExpiry)
transport.setSuspended(false)
let sendsAfterExpiry = AQNearbyBridge.shared.sentTexts.count
let leasesAfterExpiry = background.begins
command(["action": "send", "id": "bg-send", "deviceId": "peer", "text": "stale retry"])
check(events.last?["error"] as? String == "invalid_send")
check(AQNearbyBridge.shared.sentTexts.count == sendsAfterExpiry && background.begins == leasesAfterExpiry)
command(["action": "send", "id": "fresh-retry", "deviceId": "peer", "text": "retry"])
check(background.isRunning && AQNearbyBridge.shared.sentTexts.count == sendsAfterExpiry + 1)
transferEvent("fresh-retry", "outgoing", "finished")
check(!background.isRunning && background.completions.last == true)

// Per-chunk progress is coalesced before it reaches the UI; state changes and completion are not.
command(["action": "send", "id": "chunked-send", "deviceId": "peer", "text": "chunks"])
let beforeChunks = events.count
transferEvent("chunked-send", "outgoing", "sending", ["progress": 0.100])
transferEvent("chunked-send", "outgoing", "sending", ["progress": 0.102])
transferEvent("chunked-send", "outgoing", "sending", ["progress": 0.104])
check(background.progress == 0.104)
transferEvent("chunked-send", "outgoing", "sending", ["progress": 0.2])
transferEvent("chunked-send", "outgoing", "sending", ["progress": 0.201])
transferEvent("chunked-send", "outgoing", "finished")
let chunkStates = events.dropFirst(beforeChunks).filter { $0["id"] as? String == "chunked-send" }
check(chunkStates.compactMap { $0["progress"] as? Double } == [0.100, 0.2])
check(chunkStates.last?["state"] as? String == "finished")
check(!background.isRunning && background.completions.last == true)

command(["action": "send", "id": "send-terminal-queued", "deviceId": "peer", "text": "finished before expiry"])
AQNearbyBridge.shared.outgoingCancellationAccepted = false
transport.setSuspended(true)
background.onExpiration?()
transferEvent("send-terminal-queued", "outgoing", "finished")
check(events.last?["id"] as? String == "send-terminal-queued" && events.last?["state"] as? String == "finished")
AQNearbyBridge.shared.outgoingCancellationAccepted = true
transport.setSuspended(false)

transferEvent("expired-receive", "incoming", "consent")
command(["action": "respond", "id": "expired-receive", "accept": true])
transport.setSuspended(true)
background.onExpiration?()
check(AQNearbyBridge.shared.cancelledTransfers.contains("expired-receive"))
check(AQNearbyBridge.shared.receivers == 0 && !background.isRunning)
let beforeExpiredProgress = events.count
transferEvent("expired-receive", "incoming", "receiving", ["progress": 0.9])
check(events.count == beforeExpiredProgress)
transferEvent("expired-receive", "incoming", "cancelled")
check(events.last?["id"] as? String == "expired-receive" && events.last?["error"] as? String == "background_expired")
let afterIncomingExpiry = events.count
transferEvent("expired-receive", "incoming", "finished", ["urls": [photo]])
check(events.count == afterIncomingExpiry)
transport.setSuspended(false)

// Core publication can reject cancellation and finish after expiry; do not tombstone that successful receive.
transferEvent("publication-wins", "incoming", "consent")
command(["action": "respond", "id": "publication-wins", "accept": true])
transport.setSuspended(true)
background.onExpiration?()
check(!events.contains { $0["id"] as? String == "publication-wins" && $0["state"] as? String == "failed" })
transferEvent("publication-wins", "incoming", "finished", ["urls": [photo]])
check(events.last?["id"] as? String == "publication-wins" && events.last?["state"] as? String == "saving")
AirQuickPhotos.completions.removeFirst()(AirQuickPhotoSaveResult(savedCount: 1, failedCount: 0, error: ""))
check(events.last?["id"] as? String == "publication-wins" && events.last?["state"] as? String == "finished")
check(events.last?["photoSavedCount"] as? Int == 1)
transport.setSuspended(false)
transferEvent("save-after-expiry", "incoming", "consent")
command(["action": "respond", "id": "save-after-expiry", "accept": true])
transport.setSuspended(true)
transferEvent("save-after-expiry", "incoming", "finished", ["urls": [photo]])
check(events.last?["state"] as? String == "saving" && background.isRunning)
background.onExpiration?()
check(!AQNearbyBridge.shared.cancelledTransfers.contains("save-after-expiry"))
AirQuickPhotos.completions.removeFirst()(AirQuickPhotoSaveResult(savedCount: 0, failedCount: 1, error: "photo_save_failed"))
check(events.last?["id"] as? String == "save-after-expiry" && events.last?["state"] as? String == "finished")
check((try? Data(contentsOf: photo)) == Data("original photo".utf8))
transport.setSuspended(false)

// If both background APIs are unavailable, foreground work still runs and stops at background entry.
background.available = false
command(["action": "send", "id": "no-background-time", "deviceId": "peer", "text": "foreground"])
check(!background.isRunning)
transport.setSuspended(true)
check(AQNearbyBridge.shared.cancelledOutgoing.contains("no-background-time"))
transport.setSuspended(false)
background.available = true
command(["action": "stopReceiving"])
command(["action": "stopDiscovery"])
check(AQNearbyBridge.shared.receivers == 0 && AQNearbyBridge.shared.discoveries == 0)
print("Background transfer lifecycle tests passed")

let legacySuite = "AirQuickLegacyTests.\(UUID().uuidString)"
let migratedSuite = "AirQuickMigratedTests.\(UUID().uuidString)"
let legacyDefaults = UserDefaults(suiteName: legacySuite)!
let migratedDefaults = UserDefaults(suiteName: migratedSuite)!
defer {
    legacyDefaults.removePersistentDomain(forName: legacySuite)
    migratedDefaults.removePersistentDomain(forName: migratedSuite)
}
legacyDefaults.set("Legacy iPhone", forKey: AQAppDeviceNameDefaultsKey)
legacyDefaults.set("app", forKey: AQAppMediaSaveDestinationDefaultsKey)
AQMigrateAppDefaults(from: legacyDefaults, to: migratedDefaults)
check(migratedDefaults.string(forKey: AQAppDeviceNameDefaultsKey) == "Legacy iPhone")
check(migratedDefaults.string(forKey: AQAppMediaSaveDestinationDefaultsKey) == "app")
migratedDefaults.set("Updated iPhone", forKey: AQAppDeviceNameDefaultsKey)
AQMigrateAppDefaults(from: legacyDefaults, to: migratedDefaults)
check(migratedDefaults.string(forKey: AQAppDeviceNameDefaultsKey) == "Updated iPhone")
print("App group defaults migration tests passed")

do {
    let qrTransport = AirQuickTransport(defaults: preferences, background: MockBackgroundExecution())
    var qrEvents: [[String: Any]] = []
    qrTransport.onEvent = { qrEvents.append(try! JSONSerialization.jsonObject(with: Data($0.utf8)) as! [String: Any]) }
    qrTransport.command(json: #"{"action":"startQRSend"}"#)
    check(qrEvents.last?["code"] as? String == "qr_unavailable")
    qrTransport.command(json: #"{"action":"startDiscovery"}"#)
    qrTransport.command(json: #"{"action":"startQRSend"}"#)
    check(qrEvents.last?["mode"] as? String == "send")
    check(qrEvents.last?["iosImage"] == nil)
    let encoded = qrEvents.last!["image"] as! String
    check(encoded.count <= 131072)
    let temp = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".png")
    defer { try? FileManager.default.removeItem(at: temp) }
    try Data(base64Encoded: encoded)!.write(to: temp)
    check(AirQuickQRImage.scan(temp) == AQNearbyBridge.shared.beginQRSend())
    try Data("not an image".utf8).write(to: temp)
    check(AirQuickQRImage.scan(temp) == nil)
    let count = AQNearbyBridge.shared.sentTexts.count
    qrTransport.command(json: #"{"action":"send","id":"stale","deviceId":"peer","text":"unpaired"}"#)
    check(AQNearbyBridge.shared.sentTexts.count == count)
    qrTransport.command(json: #"{"action":"send","id":"paired","deviceId":"peer","text":"pair","qr":true}"#)
    check(AQNearbyBridge.shared.sentTexts.count == count + 1 && AQNearbyBridge.shared.sentTexts.last == "pair")
    check(qrEvents.last?["mode"] as? String == "off")
    qrTransport.command(json: #"{"action":"send","id":"expired","deviceId":"peer","text":"again","qr":true}"#)
    check(AQNearbyBridge.shared.sentTexts.count == count + 1)
    check(qrEvents.last?["error"] as? String == "qr_expired")
    qrTransport.command(json: #"{"action":"stopDiscovery"}"#)
    qrTransport.command(json: #"{"action":"startReceiving"}"#)
    qrTransport.scannedQR(.success("not valid"))
    check(qrEvents.last?["code"] as? String == "qr_invalid")
    qrTransport.scannedQR(.success("fixture"))
    check(qrEvents.last?["mode"] as? String == "receive")
    qrTransport.setSuspended(true)
    check(AQNearbyBridge.shared.qrStops == 2)
    qrTransport.setSuspended(false)
    qrTransport.scannedQR(.success("fixture"))
    let responses = AQNearbyBridge.shared.responses.count
    NotificationCenter.default.post(name: .init("AQTransferChanged"), object: AQNearbyBridge.shared,
        userInfo: ["id": "qr-rx", "direction": "incoming", "state": "consent", "pin": ""])
    check(AQNearbyBridge.shared.qrStops == 3 && AQNearbyBridge.shared.responses.count == responses)
    check(qrEvents.last?["state"] as? String == "consent")
    qrTransport.command(json: #"{"action":"respond","id":"qr-rx","accept":false}"#)
    check(AQNearbyBridge.shared.responses.last?.1 == false)
    qrTransport.command(json: #"{"action":"stopReceiving"}"#)
    print("QR image, pairing lifecycle, stale send and consent tests passed")
}

do {
    let url = AQNearbyBridge.shared.qrFixture
    // Safari forwards the key fragment, not the Google URL or its query.
    let link = "airquickapp://qrcode#" + URLComponents(string: url)!.percentEncodedFragment!
    let canonical = AirQuickQRLink.quickShareURL(for: link)!
    check(link.hasPrefix("airquickapp://qrcode#key="))
    check(AQQRPairing.receiver(scanned: url)?.advertisingToken == AQQRPairing.receiver(scanned: canonical)?.advertisingToken)
    for invalid in [
        url, link + "&url=anything", String(link.dropLast()),
        link.replacingOccurrences(of: "qrcode#", with: "qrcode/?target=abc#"),
        link.replacingOccurrences(of: "qrcode#", with: "x@qrcode#"),
        link.replacingOccurrences(of: "qrcode#", with: "qrcode:123#"),
        link.replacingOccurrences(of: "qrcode#", with: "qrcode.example#"),
        "airquickapp://qrcode#key=AAAC" + String(repeating: "_", count: 43)
    ] { check(AirQuickQRLink.quickShareURL(for: invalid) == nil) }

    let receiver = AirQuickTransport(defaults: preferences, background: MockBackgroundExecution())
    var incoming: [[String: Any]] = []
    let before = AQNearbyBridge.shared.qrScans.count
    let external = URL(string: link)!
    // A cold launch queues a confirmation prompt, never an automatic pairing.
    receiver.offerQRLink(external)
    receiver.onEvent = { json in
        check(!json.contains("#key="))
        incoming.append(try! JSONSerialization.jsonObject(with: Data(json.utf8)) as! [String: Any])
    }
    check(incoming.last?["type"] as? String == "qrLink")
    let first = incoming.last!["id"] as! String
    receiver.command(json: #"{"action":"startReceiving"}"#)
    func resolve(_ id: String, _ accept: Bool) {
        receiver.command(json: #"{"action":"resolveQRLink","id":"\#(id)","accept":\#(accept)}"#)
    }
    receiver.offerQRLink(external)
    let second = incoming.last!["id"] as! String
    check(first != second)
    resolve(first, true)
    resolve(second, false)
    resolve(second, true)
    receiver.offerQRLink(external)
    let third = incoming.last!["id"] as! String
    receiver.setSuspended(true)
    receiver.setSuspended(false)
    resolve(third, true)
    check(AQNearbyBridge.shared.qrScans.count == before)
    receiver.offerQRLink(external)
    let fourth = incoming.last!["id"] as! String
    resolve(fourth, true)
    resolve(fourth, true)
    check(AQNearbyBridge.shared.qrScans.count == before + 1)
    check(AQNearbyBridge.shared.qrScans.last == canonical)
    check(incoming.last?["mode"] as? String == "receive")
    receiver.command(json: #"{"action":"stopQR"}"#)
    receiver.scannedQR(.success(link))
    check(incoming.last?["code"] as? String == "qr_invalid")
    receiver.scannedQR(.success(url))
    check(AQNearbyBridge.shared.qrScans.last == url)
    check(AQNearbyBridge.shared.qrScans.count == before + 3)
    receiver.command(json: #"{"action":"stopReceiving"}"#)
    print("Safari QR handoff, cold launch, stale prompts, suspension and explicit pairing passed")
}
