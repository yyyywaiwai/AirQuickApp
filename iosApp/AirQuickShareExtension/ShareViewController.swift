import UIKit
import AVFoundation
import Shared
import Darwin
import os

private let shareLog = OSLog(subsystem: "com.yyyywaiwai.AirQuickApp", category: "share-extension")

final class ShareViewController: UIViewController, UIAdaptivePresentationControllerDelegate {
    private let bridge = AppBridge(initialDeviceType: AQCurrentDeviceType().rawValue)
    private var composeController: UIViewController?
    private var audioPlayer: AVAudioPlayer?
    private var sounds = SoundEvents()
    private var activeTransfers = Set<String>()
    private var didFinishTransfer = false
    private var tornDown = false

    override init(nibName nibNameOrNil: String?, bundle nibBundleOrNil: Bundle?) {
        signal(SIGPIPE, SIG_IGN)
        super.init(nibName: nibNameOrNil, bundle: nibBundleOrNil)
    }

    required init?(coder: NSCoder) {
        signal(SIGPIPE, SIG_IGN)
        super.init(coder: coder)
    }

    deinit {
        teardown()
    }

    override func viewDidLoad() {
        super.viewDidLoad()
        bridge.onCommand = { [weak self] json in
            self?.handleCommand(json)
        }
        NotificationCenter.default.addObserver(
            self,
            selector: #selector(reduceMotionChanged),
            name: UIAccessibility.reduceMotionStatusDidChangeNotification,
            object: nil
        )
        emitAccessibility()
        AirQuickTransport.shared.onEvent = { [weak self] json in
            DispatchQueue.main.async {
                self?.handleTransportEvent(json)
            }
        }

        // Start the radios before Compose startup and file-provider preparation.
        bridge.command(action: "startDiscovery")
        AirQuickSelection.cleanupOutgoing()

        let child = MainViewControllerKt.ShareViewController(bridge: bridge) { [weak self] in
            self?.close()
        }
        composeController = child
        addChild(child)
        child.view.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(child.view)
        NSLayoutConstraint.activate([
            child.view.topAnchor.constraint(equalTo: view.topAnchor),
            child.view.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            child.view.trailingAnchor.constraint(equalTo: view.trailingAnchor),
            child.view.bottomAnchor.constraint(equalTo: view.bottomAnchor),
        ])
        child.didMove(toParent: self)

        loadSharedAttachments()
    }

    override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        presentationController?.delegate = self
    }

    override func viewDidDisappear(_ animated: Bool) {
        super.viewDidDisappear(animated)
        if isBeingDismissed || isMovingFromParent {
            teardown()
        }
    }

    func presentationControllerDidDismiss(_ presentationController: UIPresentationController) {
        teardown()
    }

    private func handleCommand(_ json: String) {
        guard let data = json.data(using: .utf8),
              let object = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let action = object["action"] as? String else { return }
        switch action {
        case "selectFiles", "selectPhotos", "openURL", "shareFile", "deleteDownload", "deleteAllDownloads", "loadLogs", "clearLogs", "exportLogs", "onboardingSeen":
            return
        default:
            AirQuickTransport.shared.command(json: json)
        }
    }

    private func handleTransportEvent(_ json: String) {
        guard !tornDown else { return }
        trackTransferEvent(json)
        playEventSound(json)
        bridge.update(json: json)
    }

    private func trackTransferEvent(_ json: String) {
        guard let data = json.data(using: .utf8),
              let event = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              event["type"] as? String == "transfer",
              event["direction"] as? String == "outgoing",
              let id = event["id"] as? String, !id.isEmpty,
              let state = event["state"] as? String else { return }
        if ["finished", "failed", "cancelled"].contains(state) {
            activeTransfers.remove(id)
            if state == "finished" {
                didFinishTransfer = true
            }
        } else {
            activeTransfers.insert(id)
        }
        isModalInPresentation = !activeTransfers.isEmpty
    }

    private func loadSharedAttachments() {
        let items = extensionContext?.inputItems.compactMap { $0 as? NSExtensionItem } ?? []
        let providers = items.compactMap(\.attachments).flatMap { $0 }
        let supported = AirQuickSelection.filterSupportedAttachments(providers)
        guard !supported.isEmpty else { return }

        emitBridgeEvent(["type": "sharePreparation", "preparing": true])
        AirQuickSelection.loadSharedItems(supported) { [weak self] result in
            DispatchQueue.global(qos: .userInitiated).async { [weak self] in
                let serialized = result.flatMap { files in Result { () -> String in
                    let data = try JSONSerialization.data(withJSONObject: ["type": "selection", "files": files])
                    return String(decoding: data, as: UTF8.self)
                } }
                DispatchQueue.main.async {
                    guard let self, !self.tornDown else {
                        AirQuickSelection.cleanupOutgoing()
                        return
                    }
                    switch serialized {
                    case .success(let json):
                        self.bridge.update(json: json)
                        let urls = self.bridge.selection.compactMap { URL(string: $0.url) }
                        AirQuickThumbnails.load(urls) { [weak self] thumbnail in
                            guard let self, !self.tornDown, !thumbnail.isEmpty else { return }
                            self.emitBridgeEvent([
                                "type": "selectionThumbnail",
                                "urls": urls.map(\.absoluteString),
                                "thumbnail": thumbnail,
                            ])
                        }
                    case .failure(let error):
                        self.emitBridgeEvent(["type": "sharePreparation", "preparing": false])
                        self.emitBridgeEvent([
                            "type": "error",
                            "code": "invalid_files",
                            "message": error.localizedDescription,
                        ])
                    }
                }
            }
        }
    }

    @objc private func reduceMotionChanged() { emitAccessibility() }

    private func emitAccessibility() {
        emitBridgeEvent(["type": "accessibility", "reduceMotion": UIAccessibility.isReduceMotionEnabled])
    }

    private func emitBridgeEvent(_ event: [String: Any]) {
        guard JSONSerialization.isValidJSONObject(event),
              let data = try? JSONSerialization.data(withJSONObject: event) else { return }
        bridge.update(json: String(decoding: data, as: UTF8.self))
    }

    private func playEventSound(_ json: String) {
        guard let name = sounds.sound(for: json),
              let url = Bundle.main.url(forResource: name, withExtension: "wav") else { return }
        do {
            // Ambient mixes effects with music and respects the silent switch.
            try AVAudioSession.sharedInstance().setCategory(.ambient)
            audioPlayer = try AVAudioPlayer(contentsOf: url)
            let started = audioPlayer?.play() == true ? 1 : 0
            os_log("%{public}@", log: shareLog, type: .default, "AirQuickApp: share_sound=\(name) started=\(started)")
        } catch {
            os_log("%{public}@", log: shareLog, type: .error, "AirQuickApp: share_sound=\(name) playback_failed")
        }
    }

    private func close() {
        let completed = didFinishTransfer && activeTransfers.isEmpty
        teardown()
        if completed {
            extensionContext?.completeRequest(returningItems: nil)
        } else {
            extensionContext?.cancelRequest(withError: NSError(domain: NSCocoaErrorDomain, code: NSUserCancelledError))
        }
    }

    private func teardown() {
        guard !tornDown else { return }
        tornDown = true
        let cancelIDs = Array(activeTransfers)
        activeTransfers.removeAll()
        let stop = {
            AirQuickTransport.shared.onEvent = nil
            self.bridge.onCommand = nil
            for id in cancelIDs {
                if let data = try? JSONSerialization.data(withJSONObject: ["action": "cancel", "id": id]) {
                    AirQuickTransport.shared.command(json: String(decoding: data, as: UTF8.self))
                }
            }
            AirQuickTransport.shared.command(json: #"{"action":"stopDiscovery"}"#)
            AirQuickSelection.cleanupOutgoing()
        }
        if Thread.isMainThread {
            stop()
        } else {
            DispatchQueue.main.async { stop() }
        }
    }
}
