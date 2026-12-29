import SwiftUI
import AVFoundation
import PhotosUI
import Shared
import UniformTypeIdentifiers
import Darwin
import os

private let appLog = OSLog(subsystem: "com.yyyywaiwai.AirQuickApp", category: "app")

// If a legacy icon is set on 26+, revert it, if it isn't set on 16-18, set it
@MainActor
private func syncAppIconToOS() {
    let app = UIApplication.shared
    guard app.supportsAlternateIcons else { return }

    if #available(iOS 26, *) {
        if app.alternateIconName != nil { app.setAlternateIconName(nil) }
    } else if app.alternateIconName != "AppIconLegacy" {
        app.setAlternateIconName("AppIconLegacy")
    }
}

@main
struct AirQuickApp: App {
    @UIApplicationDelegateAdaptor(AirQuickAppDelegate.self) private var delegate

    init() {
        // Nearby stream writes must report EPIPE instead of terminating this app.
        signal(SIGPIPE, SIG_IGN)
    }
    var body: some Scene {
        WindowGroup { ComposeScreen().ignoresSafeArea()
                .onOpenURL { url in
                    guard url.scheme == "airquickapp", !AirQuickNavigation.shared.openReceiveLink(url) else { return }
                    AirQuickTransport.shared.offerQRLink(url)
                } }
    }
}

struct ComposeScreen: UIViewControllerRepresentable {
    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIViewController(context: Context) -> UIViewController {
        let controller = MainViewControllerKt.MainViewController(bridge: context.coordinator.bridge)
        context.coordinator.controller = controller
        return controller
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}

    final class Coordinator: NSObject, UIDocumentPickerDelegate, PHPickerViewControllerDelegate, UIAdaptivePresentationControllerDelegate {
        let bridge = AppBridge(initialDeviceType: AQCurrentDeviceType().rawValue)
        weak var controller: UIViewController?
        private var audioPlayer: AVAudioPlayer?
        private var sounds = SoundEvents()
        private var wakeLock = TransferWakeLock()
        private var previousIdleTimerDisabled: Bool?
        private var selectionPending = false
        private var logsRequestID: UInt64 = 0

        override init() {
            super.init()
            wakeLock.isActive = UIApplication.shared.applicationState == .active
            let center = NotificationCenter.default
            center.addObserver(self, selector: #selector(willResignActive), name: UIApplication.willResignActiveNotification, object: nil)
            center.addObserver(self, selector: #selector(didBecomeActive), name: UIApplication.didBecomeActiveNotification, object: nil)
            center.addObserver(self, selector: #selector(didEnterBackground), name: UIApplication.didEnterBackgroundNotification, object: nil)
            center.addObserver(self, selector: #selector(reduceMotionChanged), name: UIAccessibility.reduceMotionStatusDidChangeNotification, object: nil)
            bridge.onCommand = { [weak self] json in self?.handle(json) }
            if !UserDefaults.standard.bool(forKey: "AirQuickApp.onboardingSeen") {
                bridge.update(json: #"{"type":"onboarding","show":true}"#)
            }
            sendAccessibility()
            MainActor.assumeIsolated {
                AirQuickNavigation.shared.attach { [weak self] screen in
                    self?.bridge.update(json: AirQuickNavigation.eventJSON(screen))
                }
            }
            AirQuickTransport.shared.onEvent = { [weak self] json in
                DispatchQueue.main.async {
                    self?.wakeLock.update(json)
                    self?.updateIdleTimer()
                    self?.playEventSound(json)
                    self?.bridge.update(json: json)
                }
            }
        }

        deinit {
            NotificationCenter.default.removeObserver(self)
            if let previousIdleTimerDisabled { UIApplication.shared.isIdleTimerDisabled = previousIdleTimerDisabled }
        }

        @objc private func willResignActive() { wakeLock.isActive = false; updateIdleTimer() }
        @objc private func didBecomeActive() { wakeLock.isActive = true; updateIdleTimer(); Task { @MainActor in syncAppIconToOS() } }
        @objc private func didEnterBackground() { wakeLock.background(); updateIdleTimer() }
        @objc private func reduceMotionChanged() { sendAccessibility() }

        private func sendAccessibility() {
            bridge.update(json: UIAccessibility.isReduceMotionEnabled
                ? #"{"type":"accessibility","reduceMotion":true}"#
                : #"{"type":"accessibility","reduceMotion":false}"#)
        }

        private func updateIdleTimer() {
            if wakeLock.shouldKeepAwake {
                if previousIdleTimerDisabled == nil {
                    previousIdleTimerDisabled = UIApplication.shared.isIdleTimerDisabled
                    UIApplication.shared.isIdleTimerDisabled = true
                }
            } else if let previous = previousIdleTimerDisabled {
                UIApplication.shared.isIdleTimerDisabled = previous
                previousIdleTimerDisabled = nil
            }
        }

        private func playEventSound(_ json: String) {
            guard let name = sounds.sound(for: json),
                  let url = Bundle.main.url(forResource: name, withExtension: "wav") else { return }
            do {
                // Ambient mixes effects with music and respects the silent switch.
                try AVAudioSession.sharedInstance().setCategory(.ambient)
                audioPlayer = try AVAudioPlayer(contentsOf: url)
                let started = audioPlayer?.play() == true ? 1 : 0
                os_log("%{public}@", log: appLog, type: .default, "AirQuickApp: sound=\(name) started=\(started)")
            } catch {
                os_log("%{public}@", log: appLog, type: .error, "AirQuickApp: sound=\(name) playback_failed")
            }
        }

        private func handle(_ json: String) {
            guard let data = json.data(using: .utf8),
                  let object = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
                  let type = object["action"] as? String else { return }
            switch type {
            case "onboardingSeen":
                UserDefaults.standard.set(true, forKey: "AirQuickApp.onboardingSeen")
            case "scanQR":
                guard canSelect(), let controller else { return }
                selectionPending = true
                AirQuickQRScanner.present(from: controller) { [weak self] result in
                    guard let self else { return }
                    self.selectionPending = false
                    AirQuickTransport.shared.scannedQR(result)
                }
            case "selectFiles":
                guard canSelect() else { return }
                selectionPending = true
                let types: [UTType] = [.item, .folder]
                let picker = UIDocumentPickerViewController(forOpeningContentTypes: types, asCopy: false)
                picker.allowsMultipleSelection = true
                picker.delegate = self
                controller?.present(picker, animated: true)
                picker.presentationController?.delegate = self
            case "selectPhotos":
                guard canSelect() else { return }
                selectionPending = true
                var configuration = PHPickerConfiguration()
                configuration.filter = .any(of: [.images, .videos])
                configuration.selectionLimit = 1024
                configuration.selection = .ordered
                configuration.preferredAssetRepresentationMode = .current
                let picker = PHPickerViewController(configuration: configuration)
                picker.delegate = self
                controller?.present(picker, animated: true)
                picker.presentationController?.delegate = self
            case "openURL":
                guard let value = object["url"] as? String, let url = URL(string: value),
                      ["http", "https"].contains(url.scheme?.lowercased() ?? ""),
                      url.host != nil, UIApplication.shared.canOpenURL(url) else { return }
                UIApplication.shared.open(url)
            case "shareFile":
                guard let value = object["url"] as? String, let url = URL(string: value),
                      url.isFileURL, let documents = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first else { return }
                let path = url.standardizedFileURL.resolvingSymlinksInPath().path
                let root = documents.standardizedFileURL.resolvingSymlinksInPath().path + "/"
                guard path.hasPrefix(root), FileManager.default.fileExists(atPath: path) else { return }
                let activity = UIActivityViewController(activityItems: [URL(fileURLWithPath: path)], applicationActivities: nil)
                if let popover = activity.popoverPresentationController, let view = controller?.view {
                    popover.sourceView = view
                    popover.sourceRect = CGRect(x: view.bounds.midX, y: view.bounds.midY, width: 1, height: 1)
                }
                controller?.present(activity, animated: true)
            case "loadLogs":
                logsRequestID &+= 1
                let requestID = logsRequestID
                AirQuickLogs.fetch { [weak self] result in
                    let json = AirQuickLogs.eventJSON(result)
                    DispatchQueue.main.async {
                        guard let self, self.logsRequestID == requestID else { return }
                        self.bridge.update(json: json)
                    }
                }
            case "clearLogs":
                logsRequestID &+= 1
                AirQuickLogs.clear()
            case "exportLogs":
                guard canSelect() else { return }
                selectionPending = true
                AirQuickLogs.fetch { [weak self] result in
                    let file = result.flatMap { entries in Result { try AirQuickLogs.export(entries) } }
                    DispatchQueue.main.async { self?.presentLogExport(file) }
                }
            default:
                wakeLock.startOutgoing(json)
                updateIdleTimer()
                AirQuickTransport.shared.command(json: json)
            }
        }

        private func presentLogExport(_ file: Result<URL, Error>) {
            selectionPending = false
            guard let controller, controller.presentedViewController == nil else { return }
            switch file {
            case .success(let url):
                let activity = UIActivityViewController(activityItems: [url], applicationActivities: nil)
                if let popover = activity.popoverPresentationController {
                    popover.sourceView = controller.view
                    popover.sourceRect = CGRect(x: controller.view.bounds.midX, y: controller.view.bounds.midY, width: 1, height: 1)
                }
                controller.present(activity, animated: true)
            case .failure(let error):
                let alert = UIAlertController(title: NSLocalizedString("log_export_failed", comment: ""), message: error.localizedDescription, preferredStyle: .alert)
                alert.addAction(UIAlertAction(title: NSLocalizedString("ok", comment: ""), style: .default))
                controller.present(alert, animated: true)
            }
        }

        private func canSelect() -> Bool {
            !selectionPending && controller != nil && controller?.presentedViewController == nil
        }

        func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) { selectionPending = false }

        func presentationControllerDidDismiss(_ presentationController: UIPresentationController) { selectionPending = false }

        func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
            guard !urls.isEmpty else { selectionPending = false; return }
            DispatchQueue.global(qos: .userInitiated).async { [weak self] in
                self?.selectionCompleted(Result { try AirQuickSelection.copy(urls) })
            }
        }

        func picker(_ picker: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
            picker.dismiss(animated: true)
            guard !results.isEmpty else { selectionPending = false; return }
            AirQuickSelection.loadPhotos(results.map(\.itemProvider)) { [weak self] result in
                self?.selectionCompleted(result)
            }
        }

        private func selectionCompleted(_ result: Result<[[String: Any]], Error>) {
            DispatchQueue.global(qos: .userInitiated).async { [weak self] in
                let selection = result.flatMap { files in Result { () -> String in
                    let data = try JSONSerialization.data(withJSONObject: ["type": "selection", "files": files])
                    return String(decoding: data, as: UTF8.self)
                } }
                DispatchQueue.main.async {
                    guard let self else { return }
                    self.selectionPending = false
                    switch selection {
                    case .success(let json):
                        // Sending must not wait for a potentially slow video decoder.
                        self.bridge.update(json: json)
                        let urls = self.bridge.selection.compactMap { URL(string: $0.url) }
                        AirQuickThumbnails.load(urls) { [weak self] thumbnail in
                            guard !thumbnail.isEmpty,
                                  let data = try? JSONSerialization.data(withJSONObject: ["type": "selectionThumbnail", "urls": urls.map(\.absoluteString), "thumbnail": thumbnail]) else { return }
                            self?.bridge.update(json: String(decoding: data, as: UTF8.self))
                        }
                    case .failure(let error):
                        let alert = UIAlertController(title: NSLocalizedString("file_read_failed", comment: ""), message: error.localizedDescription, preferredStyle: .alert)
                        alert.addAction(UIAlertAction(title: NSLocalizedString("ok", comment: ""), style: .default))
                        self.controller?.present(alert, animated: true)
                    }
                }
            }
        }
    }
}
