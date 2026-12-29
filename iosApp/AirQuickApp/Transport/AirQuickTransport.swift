import Foundation
import os
#if AIRQUICK_P2P_TRANSPORT && !AIRQUICK_APP_EXTENSION
import NearbyConnections
#endif
#if canImport(UIKit)
import UIKit
#endif

private let transportLog = OSLog(subsystem: "com.yyyywaiwai.AirQuickApp", category: "transport")
private func logTransport(_ message: String, type: OSLogType = .default) {
    os_log("%{public}@", log: transportLog, type: type, message)
}

/// Nearby transport. All calls and events are serialized on the main queue.
public final class AirQuickTransport {
    public static let shared = AirQuickTransport()
    public var onEvent: ((String) -> Void)? {
        didSet {
            // A launch URL may arrive before the Compose host has attached.
            if let link = pendingQRLink { emit(["type": "qrLink", "id": link.id]) }
        }
    }

    private let bridge = AQNearbyBridge.shared
    private let defaults: UserDefaults
    private let background: AirQuickBackgroundExecuting
    private let downloadsRootOverride: URL?
    private var mediaSaveDestination: String {
        defaults.string(forKey: "AirQuickApp.mediaSaveDestination") == "app" ? "app" : "photos"
    }
    private var observers: [NSObjectProtocol] = []
    private var discovering = false
    private var receiving = false
    private var discoveryRunning = false
    private var receiverRunning = false
    private var suspended = false
    private enum QRMode: String { case send, receive }
    private var qrMode: QRMode?
    private var qrTimer: DispatchWorkItem?
    private var pendingQRLink: (id: String, value: String, deadline: DispatchTime)?
    private var pendingConsent = Set<String>()
    private var sending: [String: (peer: String, smallPayload: Bool)] = [:]
    private var photoSaves = Set<String>()
    private var completedIncoming = Set<String>()
    private var acceptedIncoming = Set<String>()
    private var incomingDestinations: [String: URL] = [:]
    private var backgroundTransfers: [String: Double] = [:]
    private var backgroundSucceeded = true
    private var expiredTransfers = Set<String>()
    private var expiringIncoming = Set<String>()
    /// When and at what fraction each running transfer last reached the UI; see `shouldForwardProgress`.
    private var forwardedProgress: [String: (time: UInt64, progress: Double)] = [:]

    private static func defaultDefaults() -> UserDefaults {
        #if AIRQUICK_APP_PUBLIC_TRANSPORT
        return AQAppDefaults
        #else
        return .standard
        #endif
    }

    init(defaults: UserDefaults = AirQuickTransport.defaultDefaults(),
         background: AirQuickBackgroundExecuting = AirQuickBackgroundTask.shared,
         downloadsRoot: URL? = nil) {
        self.defaults = defaults
        self.background = background
        self.downloadsRootOverride = downloadsRoot
        #if AIRQUICK_P2P_TRANSPORT && !AIRQUICK_APP_EXTENSION
        Discoverer.aqPrefersBLE = { [weak self] in self?.prefersBLE(for: $0) == true }
        #endif
        background.onExpiration = { [weak self] in self?.backgroundExpired() }
        let center = NotificationCenter.default
        observers.append(center.addObserver(forName: .init("AQDevicesChanged"), object: bridge, queue: .main) { [weak self] _ in
            // A notification queued before entering/leaving QR mode can carry a stale list.
            guard let self else { return }
            let devices = self.bridge.discoveredDevices
            logTransport("AQDiscovery: visible=\(devices.count) qr=\(self.qrMode == .send ? 1 : 0)")
            self.emit(["type": "devices", "devices": devices])
        })
        observers.append(center.addObserver(forName: .init("AQTransferChanged"), object: bridge, queue: .main) { [weak self] note in
            self?.transferChanged(note.userInfo ?? [:])
        })
        #if canImport(UIKit) && AIRQUICK_APP_EXTENSION
        observers.append(center.addObserver(forName: .NSExtensionHostDidEnterBackground, object: nil, queue: .main) { [weak self] _ in
            self?.setSuspended(true)
        })
        observers.append(center.addObserver(forName: .NSExtensionHostDidBecomeActive, object: nil, queue: .main) { [weak self] _ in
            self?.setSuspended(false)
        })
        #elseif canImport(UIKit)
        observers.append(center.addObserver(forName: UIApplication.didEnterBackgroundNotification, object: nil, queue: .main) { [weak self] _ in
            self?.setSuspended(true)
        })
        observers.append(center.addObserver(forName: UIApplication.didBecomeActiveNotification, object: nil, queue: .main) { [weak self] _ in
            self?.setSuspended(false)
        })
        #endif
    }

    deinit {
        for observer in observers {
            NotificationCenter.default.removeObserver(observer)
        }
    }

    public func command(json: String) {
        if !Thread.isMainThread {
            DispatchQueue.main.async { self.command(json: json) }
            return
        }
        guard let command = AirQuickCommand.decode(json) else { error("invalid_command"); return }
        switch command.action {
        case "startQRSend":
            guard qrMode == nil else { return }
            guard discoveryRunning, !suspended, sending.isEmpty,
                  let url = bridge.qr?.beginQRSend() else { error("qr_unavailable"); return }
            guard let image = AirQuickQRImage.pngBase64(url) else {
                bridge.qr?.stopQR()
                error("qr_unavailable")
                return
            }
            showQR(.send, image: image)
        case "resolveQRLink":
            guard let link = pendingQRLink, command.id == link.id, let accept = command.accept else { return }
            clearQRLink()
            guard accept else { return }
            guard DispatchTime.now() < link.deadline else { error("qr_expired"); return }
            guard receiverRunning, !suspended, qrMode == nil, sending.isEmpty else { error("qr_unavailable"); return }
            scannedQR(.success(link.value))
        case "stopQR":
            stopQR()
        case "startDiscovery":
            discovering = true
            updateAvailability()
            status()
        case "stopDiscovery":
            if qrMode == .send { stopQR() }
            discovering = false
            updateAvailability()
            status()
        case "startReceiving":
            receiving = true
            updateAvailability()
            status()
        case "stopReceiving":
            if qrMode == .receive { stopQR() }
            receiving = false
            updateAvailability()
            status()
        case "status":
            status()
        case "setDeviceName":
            guard let value = command.deviceName, let name = AQNormalizedDeviceName(value) else { error("invalid_device_name"); return }
            defaults.set(name, forKey: AQAppDeviceNameDefaultsKey)
            bridge.refreshLocalIdentity()
            status()
        case "setMediaSaveDestination":
            guard let destination = command.mediaSaveDestination, ["photos", "app"].contains(destination) else { error("invalid_save_destination"); return }
            defaults.set(destination, forKey: "AirQuickApp.mediaSaveDestination")
            status()
        case "listDownloads":
            listDownloads()
        case "deleteDownload":
            deleteDownload(command.url)
        case "deleteAllDownloads":
            deleteAllDownloads()
        case "send":
            // A late tap after expiry must never turn into a regular, unpaired send.
            guard (command.qr == true) == (qrMode == .send) else {
                failSend(command.id, code: "qr_expired")
                return
            }
            send(command)
            if qrMode == .send { stopQR() }
        case "respond":
            guard AirQuickCommand.validID(command.id), let id = command.id,
                  let accept = command.accept, pendingConsent.remove(id) != nil else { error("invalid_consent"); return }
            if accept && !suspended {
                do {
                    let root = try downloadsRootURL()
                    let destination = try AirQuickDownloads.makeDestination(root: root)
                    acceptedIncoming.insert(id)
                    incomingDestinations[id] = destination
                    beginTransfer(id, direction: "incoming")
                    bridge.respond(to: id, accept: true, destination: destination)
                } catch {
                    bridge.respond(to: id, accept: false, destination: nil)
                    self.error("destination_unavailable")
                }
            } else {
                bridge.respond(to: id, accept: false, destination: nil)
            }
        case "cancel":
            guard AirQuickCommand.validID(command.id), let id = command.id,
                  command.direction == "incoming" || command.direction == "outgoing" else { error("invalid_cancel"); return }
            if command.direction == "incoming" {
                guard !photoSaves.contains(id), !completedIncoming.contains(id) else { return }
                pendingConsent.remove(id)
                bridge.cancelTransfer(id)
            } else {
                _ = bridge.cancelOutgoingTransfer(id)
            }
        default:
            error("unknown_action")
        }
    }

    // A link may come from any app. Do not advertise its token until the
    // user confirms it, and never pass the key itself to navigation or logs.
    func offerQRLink(_ url: URL) {
        guard let value = AirQuickQRLink.quickShareURL(for: url.absoluteString) else {
            error("qr_invalid")
            return
        }
        guard qrMode == nil, pendingConsent.isEmpty, acceptedIncoming.isEmpty, sending.isEmpty else {
            error("qr_unavailable")
            return
        }
        let id = UUID().uuidString
        let deadline = DispatchTime.now() + 120
        pendingQRLink = (id, value, deadline)
        emit(["type": "qrLink", "id": id])
        DispatchQueue.main.asyncAfter(deadline: deadline) { [weak self] in
            guard let self, self.pendingQRLink?.id == id else { return }
            self.clearQRLink()
            self.error("qr_expired")
        }
    }

    private func clearQRLink() {
        guard pendingQRLink != nil else { return }
        pendingQRLink = nil
        emit(["type": "qrLink", "id": ""])
    }

    func scannedQR(_ result: Result<String?, AirQuickQRError>) {
        guard receiverRunning, !suspended, qrMode == nil else { return }
        switch result {
        case .failure(let failure): error(failure.rawValue)
        case .success(nil): return
        case .success(let scanned?):
            guard let qr = bridge.qr, pendingConsent.isEmpty, acceptedIncoming.isEmpty else {
                error("qr_unavailable")
                return
            }
            guard qr.beginQRReceive(scanned) else { error("qr_invalid"); return }
            showQR(.receive)
        }
    }

    private func showQR(_ mode: QRMode, image: String = "") {
        clearQRLink()
        qrMode = mode
        let timer = DispatchWorkItem { [weak self] in
            guard let self, self.qrMode != nil else { return }
            self.stopQR()
            self.error("qr_expired")
        }
        qrTimer = timer
        DispatchQueue.main.asyncAfter(deadline: .now() + 120, execute: timer)
        emit(["type": "qr", "mode": mode.rawValue, "image": image])
    }

    private func stopQR() {
        guard qrMode != nil else { return }
        qrTimer?.cancel()
        qrTimer = nil
        qrMode = nil
        bridge.qr?.stopQR()
        emit(["type": "qr", "mode": "off"])
    }

    func prefersBLE(for peer: String) -> Bool {
        sending.count == 1 && sending.values.contains { $0.peer == peer && $0.smallPayload }
    }

    private func send(_ command: AirQuickCommand) {
        guard !suspended else { failSend(command.id, code: "backgrounded"); return }
        guard AirQuickCommand.validID(command.id), let id = command.id,
              AirQuickCommand.validID(command.deviceId), let device = command.deviceId,
              sending[id] == nil, !expiredTransfers.contains("outgoing:" + id),
              (command.urls == nil) != (command.text == nil) else { failSend(command.id, code: "invalid_send"); return }
        if let text = command.text {
            guard AirQuickCommand.validText(text) else { failSend(id, code: "invalid_send"); return }
            // Keep the shared LAN first, but don't negotiate a new network for a short message.
            sending[id] = (device, text.utf8.count <= 4096)
            beginTransfer(id, direction: "outgoing")
            bridge.send(to: device, text: text, identifier: id)
        } else if let strings = command.urls {
            guard !strings.isEmpty, strings.count <= 1024 else { failSend(id, code: "invalid_send"); return }
            let urls = strings.compactMap(URL.init(string:))
            guard urls.count == strings.count, AQOutgoingURLsAreSupported(urls) else { failSend(id, code: "invalid_send"); return }
            var smallPayload = urls.count == 1 && !urls[0].isFileURL && urls[0].absoluteString.utf8.count <= 4096
            // The document picker copies selected files into the app sandbox before sending.
            if urls.allSatisfy(\.isFileURL) {
                let container = URL(fileURLWithPath: NSHomeDirectory()).standardizedFileURL.resolvingSymlinksInPath().path + "/"
                let outgoing = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first?
                    .appendingPathComponent("Outgoing").standardizedFileURL.resolvingSymlinksInPath().path
                guard urls.allSatisfy({ url in
                    let path = url.standardizedFileURL.resolvingSymlinksInPath().path
                    guard path.hasPrefix(container), FileManager.default.isReadableFile(atPath: path),
                          let values = try? url.resourceValues(forKeys: [.isRegularFileKey, .isDirectoryKey, .isSymbolicLinkKey, .fileSizeKey]),
                          values.isSymbolicLink == false else { return false }
                    if values.isRegularFile == true {
                        // Skip the upgrade entirely; never start a file on BLE during a handoff.
                        smallPayload = urls.count == 1 && (values.fileSize ?? .max) <= 64 * 1024
                        return true
                    }
                    guard values.isDirectory == true, let outgoing, path.hasPrefix(outgoing + "/") else { return false }
                    let parts = path.dropFirst(outgoing.count + 1).split(separator: "/")
                    return parts.count == 3 && UUID(uuidString: String(parts[0])) != nil && UUID(uuidString: String(parts[1])) != nil
                }) else { failSend(id, code: "invalid_file"); return }
            }
            sending[id] = (device, smallPayload)
            beginTransfer(id, direction: "outgoing")
            bridge.send(to: device, urls: urls, identifier: id)
        }
    }

    private func failSend(_ id: String?, code: String) {
        guard AirQuickCommand.validID(id), let id, sending[id] == nil else { error(code); return }
        emit(["type": "transfer", "id": id, "direction": "outgoing", "state": "failed", "error": code])
    }

    private func transferChanged(_ info: [AnyHashable: Any]) {
        guard let id = info["id"] as? String, let direction = info["direction"] as? String,
              let state = info["state"] as? String else { return }
        let key = direction + ":" + id
        guard !expiredTransfers.contains(key) else { return }
        if direction == "incoming" && (photoSaves.contains(id) || completedIncoming.contains(id)) { return }
        let incomingExpired = direction == "incoming" && expiringIncoming.contains(id)
        if incomingExpired {
            guard ["finished", "failed", "cancelled"].contains(state) else { return }
            expiringIncoming.remove(id)
            if state != "finished" { expiredTransfers.insert(key) }
        }
        if direction == "incoming" && state == "consent" {
            clearQRLink()
            if qrMode == .receive { stopQR() }
            guard !suspended else { bridge.respond(to: id, accept: false, destination: nil); return }
            pendingConsent.insert(id)
        }
        if let progress = info["progress"] as? Double, progress.isFinite, backgroundTransfers[key] != nil {
            // Reserve the final unit for preview generation and the Photos transaction.
            backgroundTransfers[key] = min(0.99, max(0, progress))
            updateBackgroundProgress()
        }
        if ["consent", "finished", "failed", "cancelled"].contains(state) {
            logTransport("AirQuickApp: transfer direction=\(direction) state=\(state)", type: state == "failed" ? .error : .default)
        }
        if ["finished", "failed", "cancelled"].contains(state) {
            if direction == "incoming" {
                pendingConsent.remove(id)
                acceptedIncoming.remove(id)
                if state != "finished" { incomingDestinations.removeValue(forKey: id) }
            }
            if direction == "outgoing" { sending[id] = nil }
        }
        var event = info.reduce(into: [String: Any]()) { result, item in
            if let key = item.key as? String { result[key] = item.value }
        }
        event["type"] = "transfer"
        let original = event["urls"] as? [URL] ?? []
        let batch = incomingDestinations[id]
        let urls: [URL]
        if direction == "incoming", state == "finished", let batch {
            urls = AirQuickDownloads.publishFolder(original, in: batch)
            if urls != original, let file = urls.first {
                let root = batch.deletingLastPathComponent()
                let folder = file.pathComponents[root.pathComponents.count]
                incomingDestinations[id] = root.appendingPathComponent(folder, isDirectory: true)
            }
        } else { urls = original }
        if event["urls"] is [URL] { event["urls"] = urls.map(\.absoluteString) }
        if state == "failed" { event["error"] = "transfer_failed" }
        if incomingExpired && state != "finished" {
            event["state"] = "failed"
            event["error"] = "background_expired"
        }
        if direction == "incoming" && state == "finished" {
            completedIncoming.insert(id)
            let saveToPhotos = mediaSaveDestination == "photos"
            // Capture the preview before Photos can remove the app's original.
            AirQuickThumbnails.load(urls) { [weak self] thumbnail in
                guard let self else { return }
                var previewEvent = event
                previewEvent["thumbnail"] = thumbnail
                #if !AIRQUICK_APP_EXTENSION
                // Folder members must stay together in Files, including photos and videos.
                let media = original.filter { url in
                    guard url.isFileURL, AirQuickPhotos.isMedia(url) else { return false }
                    guard let batch else { return true }
                    let directory = url.deletingLastPathComponent().standardizedFileURL.path
                    return !directory.hasPrefix(batch.standardizedFileURL.path + "/")
                }
                guard saveToPhotos, !media.isEmpty else {
                    self.incomingDestinations.removeValue(forKey: id)
                    self.emit(previewEvent)
                    self.finishTransfer(id, direction: direction, success: true)
                    return
                }
                self.photoSaves.insert(id)
                var savingEvent = previewEvent
                savingEvent["state"] = "saving"
                self.emit(savingEvent)
                AirQuickPhotos.save(media) { [weak self] result in
                    guard let self, self.photoSaves.remove(id) != nil else { return }
                    self.incomingDestinations.removeValue(forKey: id)
                    var finishedEvent = previewEvent
                    finishedEvent["photoSavedCount"] = result.savedCount
                    finishedEvent["photoFailedCount"] = result.failedCount
                    finishedEvent["photoSaveError"] = result.error
                    finishedEvent["photoCleanupFailedCount"] = result.cleanupFailedCount
                    let removed = Set(result.removedURLs.map(\.standardizedFileURL))
                    finishedEvent["urls"] = urls.filter { !removed.contains($0.standardizedFileURL) }.map(\.absoluteString)
                    self.emit(finishedEvent)
                    self.finishTransfer(id, direction: direction, success: result.failedCount == 0)
                }
                #else
                _ = saveToPhotos
                self.incomingDestinations.removeValue(forKey: id)
                self.emit(previewEvent)
                self.finishTransfer(id, direction: direction, success: true)
                #endif
            }
            updateAvailability()
            return
        }
        if ["finished", "failed", "cancelled"].contains(state) {
            forwardedProgress.removeValue(forKey: key)
        } else if !shouldForwardProgress(key, state: state, info: info) {
            return
        }
        emit(event)
        if ["finished", "failed", "cancelled"].contains(state) {
            finishTransfer(id, direction: direction, success: state == "finished")
        }
    }

    /// Progress arrives once per payload chunk, up to hundreds of times a second on a fast link,
    /// and every event is decoded again on the main thread and redraws the transfer UI. Forward a
    /// progress update only after 50 ms or a 1% step; state changes always pass.
    private func shouldForwardProgress(_ key: String, state: String, info: [AnyHashable: Any]) -> Bool {
        guard state == "sending" || state == "receiving",
              let progress = info["progress"] as? Double, progress.isFinite else { return true }
        let now = DispatchTime.now().uptimeNanoseconds
        if let last = forwardedProgress[key], now &- last.time < 50_000_000, abs(progress - last.progress) < 0.01 {
            return false
        }
        forwardedProgress[key] = (now, progress)
        return true
    }

    func setSuspended(_ value: Bool) {
        guard suspended != value else { return }
        suspended = value
        if value {
            clearQRLink()
            stopQR()
            for id in pendingConsent { bridge.respond(to: id, accept: false, destination: nil) }
            pendingConsent.removeAll()
            if !backgroundTransfers.isEmpty && !background.isRunning { backgroundExpired() }
        }
        updateAvailability()
        status()
    }

    private func updateAvailability() {
        let discover = discovering && !suspended
        let discoveryChanged = discover != discoveryRunning
        if discoveryChanged {
            discoveryRunning = discover
            if discover { bridge.startDiscovery() } else { bridge.stopDiscovery() }
        }
        let receive = receiving && (!suspended || (!acceptedIncoming.isEmpty && background.isRunning))
        let receiveChanged = receive != receiverRunning
        if receiveChanged {
            receiverRunning = receive
            if receive { bridge.startReceiving() } else { bridge.stopReceiving() }
        }
        if discoveryChanged || receiveChanged {
            logTransport("AirQuickApp: availability discovery=\(discoveryRunning ? 1 : 0) receiving=\(receiverRunning ? 1 : 0)")
        }
    }

    private func beginTransfer(_ id: String, direction: String) {
        if backgroundTransfers.isEmpty { backgroundSucceeded = true; background.begin() }
        backgroundTransfers[direction + ":" + id] = 0
        updateBackgroundProgress()
    }

    private func finishTransfer(_ id: String, direction: String, success: Bool) {
        guard backgroundTransfers.removeValue(forKey: direction + ":" + id) != nil else { return }
        backgroundSucceeded = backgroundSucceeded && success
        if backgroundTransfers.isEmpty { background.end(success: backgroundSucceeded) }
        else { updateBackgroundProgress() }
        updateAvailability()
        if suspended { status() }
    }

    private func updateBackgroundProgress() {
        guard !backgroundTransfers.isEmpty else { return }
        background.update(progress: backgroundTransfers.values.reduce(0, +) / Double(backgroundTransfers.count))
    }

    private func backgroundExpired() {
        let active = Array(backgroundTransfers.keys)
        backgroundTransfers.removeAll()
        for key in active {
            let incoming = key.hasPrefix("incoming:")
            let id = String(key.dropFirst(9))
            // PhotoKit owns a committed save; preserve its files and reconcile the callback after resuming.
            if incoming && completedIncoming.contains(id) { continue }
            if incoming {
                // Publication can win cancellation; let the core's terminal decide whether files finished.
                acceptedIncoming.remove(id)
                expiringIncoming.insert(id)
                bridge.cancelTransfer(id)
                continue
            }
            // A queued terminal may already have removed the native outgoing transfer.
            guard bridge.cancelOutgoingTransfer(id) else { continue }
            expiredTransfers.insert(key)
            sending[id] = nil
            emit(["type": "transfer", "id": id, "direction": incoming ? "incoming" : "outgoing",
                  "state": "failed", "error": "background_expired"])
        }
        background.end(success: false)
        updateAvailability()
        status()
    }

    private func status() {
        emit(["type": "status", "deviceName": AQCurrentHostName(defaults: defaults),
              "deviceType": AQCurrentDeviceType().rawValue, "mediaSaveDestination": mediaSaveDestination,
              "appVersion": Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "",
              "appBuild": Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? "",
              "receiving": receiverRunning, "discovering": discoveryRunning])
    }

    private func downloadsRootURL() throws -> URL {
        if let downloadsRootOverride { return downloadsRootOverride }
        let documents = try FileManager.default.url(for: .documentDirectory, in: .userDomainMask, appropriateFor: nil, create: true)
        return documents.appendingPathComponent("Received", isDirectory: true)
    }

    private func activeIncomingDirectoryPaths() -> Set<String> {
        Set(incomingDestinations.values.map { $0.standardizedFileURL.resolvingSymlinksInPath().path })
    }

    private func listDownloads() {
        do {
            let root = try downloadsRootURL()
            let files = try AirQuickDownloads.files(root: root)
            emit(["type": "history", "files": files])
        } catch { self.error("history_unavailable") }
    }

    private func deleteDownload(_ rawURL: String?) {
        guard let rawURL, let url = URL(string: rawURL) else {
            error("invalid_file")
            return
        }
        do {
            let root = try downloadsRootURL()
            try AirQuickDownloads.deleteFile(at: url, root: root, excludingDirectories: activeIncomingDirectoryPaths())
            listDownloads()
        } catch AirQuickDownloadsError.invalidURL {
            error("invalid_file")
        } catch {
            listDownloads()
            self.error("delete_failed")
        }
    }

    private func deleteAllDownloads() {
        do {
            let root = try downloadsRootURL()
            try AirQuickDownloads.deleteAll(root: root, excludingDirectories: activeIncomingDirectoryPaths())
            listDownloads()
        } catch {
            listDownloads()
            self.error("delete_failed")
        }
    }

    private func error(_ code: String) {
        logTransport("AirQuickApp: transport_error code=\(code)", type: .error)
        emit(["type": "error", "code": code])
    }
    private func emit(_ event: [String: Any]) {
        guard JSONSerialization.isValidJSONObject(event),
              let data = try? JSONSerialization.data(withJSONObject: event),
              let json = String(data: data, encoding: .utf8) else { return }
        onEvent?(json)
    }
}
