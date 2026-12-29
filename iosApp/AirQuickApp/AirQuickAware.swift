import DeviceDiscoveryUI
import Network
import UIKit
import WiFiAware
import os

/// Nearby upgrades an existing BLE session. Android publishes; only the main app can subscribe.
@available(iOS 26.4, *)
@objc(AQWiFiAwareSubscriber)
final class AirQuickAware: NSObject {
    private static let serviceName = "_8E70C42FBA2B._tcp"
    private static let connections = AwareConnectionManager()
    @MainActor private var task: Task<Void, Never>?
    @MainActor private weak var picker: DDDevicePickerViewController?

    @objc static func isSupported() -> Bool {
        let supported = WACapabilities.supportedFeatures.contains(.wifiAware) &&
            WASubscribableService.allServices[serviceName] != nil
        os_log("AirQuickBWU: Wi-Fi Aware subscriber available=%{public}d", supported ? 1 : 0)
        return supported
    }

    @MainActor
    @objc(connect:port:peer:completion:)
    func connect(_ name: String, port: Int, peer: String,
                 completion: @escaping (WiFiAwareConnectionWrapper?) -> Void) {
        guard UIApplication.shared.applicationState == .active,
              name == Self.serviceName, let service = WASubscribableService.allServices[name],
              (0...65535).contains(port), task == nil else { completion(nil); return }
        task = Task {
            defer { task = nil }
            do {
                let device = try await selectDevice(service: service, peer: peer)
                try Task.checkCancellation()
                let socket = try await NetworkManager().browse(
                    serviceName: name, connectionManager: Self.connections, port: port,
                    peerDevice: device, peerId: peer)
                guard !Task.isCancelled else { socket.close(); completion(nil); return }
                os_log("AirQuickBWU: Wi-Fi Aware TCP ready")
                completion(socket)
            } catch {
                os_log("AirQuickBWU: Wi-Fi Aware connection ended before upgrade")
                completion(nil)
            }
        }
    }

    @MainActor
    private func selectDevice(service: WASubscribableService, peer: String) async throws -> WAPairedDevice {
        if let device = await PairedPeerRegistry.pairedDevice(forPeerId: peer) { return device }
        try Task.checkCancellation()
        let subscriber: WASubscriberBrowser = .wifiAware(.connecting(to: .userSpecifiedDevices, from: service))
        guard let window = UIApplication.shared.connectedScenes.compactMap({ $0 as? UIWindowScene })
            .first(where: { $0.activationState == .foregroundActive })?.keyWindow,
              let host = window.rootViewController, host.presentedViewController == nil,
              let picker = DDDevicePickerViewController(browseDescriptor: subscriber.makeDescriptor(),
                                                        parameters: subscriber.configureParameters(nil))
        else { throw CancellationError() }
        self.picker = picker
        host.present(picker, animated: true)
        defer { picker.dismiss(animated: true); self.picker = nil }
        guard let endpoint = try await picker.endpoint.wifiAware else { throw CancellationError() }
        return endpoint.device
    }

    @MainActor @objc func cancel() {
        task?.cancel()
        picker?.dismiss(animated: true)
    }
}
