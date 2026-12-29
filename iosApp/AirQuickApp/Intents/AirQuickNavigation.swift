import Foundation

/// A shortcut can run before the Compose UI exists. Keep the latest request until it attaches.
@MainActor
final class AirQuickNavigation {
    static let shared = AirQuickNavigation()

    private var pending: AirQuickScreen?
    private var handler: ((AirQuickScreen) -> Void)?

    func open(_ screen: AirQuickScreen) {
        if let handler { handler(screen) } else { pending = screen }
    }

    @discardableResult
    func quickAction(_ type: String) -> Bool {
        guard type == "airquick.receive" else { return false }
        open(.receive)
        return true
    }

    // Shortcuts' Open URLs works even when the app action isn't listed. Never take a peer or a key.
    func openReceiveLink(_ url: URL) -> Bool {
        guard url.absoluteString == "airquickapp://receive" else { return false }
        open(.receive)
        return true
    }

    func attach(_ handler: @escaping (AirQuickScreen) -> Void) {
        self.handler = handler
        if let screen = pending {
            pending = nil
            handler(screen)
        }
    }

    static func eventJSON(_ screen: AirQuickScreen) -> String {
        #"{"type":"navigate","screen":""# + screen.rawValue + #""}"#
    }
}

#if canImport(UIKit)
import UIKit

final class AirQuickAppDelegate: NSObject, UIApplicationDelegate {
    func application(_ application: UIApplication, configurationForConnecting session: UISceneSession,
                     options: UIScene.ConnectionOptions) -> UISceneConfiguration {
        let configuration = UISceneConfiguration(name: nil, sessionRole: session.role)
        configuration.delegateClass = AirQuickSceneDelegate.self
        return configuration
    }
}

final class AirQuickSceneDelegate: NSObject, UIWindowSceneDelegate {
    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options: UIScene.ConnectionOptions) {
        if let item = options.shortcutItem { AirQuickNavigation.shared.quickAction(item.type) }
    }

    func windowScene(_ windowScene: UIWindowScene, performActionFor shortcutItem: UIApplicationShortcutItem,
                     completionHandler: @escaping (Bool) -> Void) {
        completionHandler(AirQuickNavigation.shared.quickAction(shortcutItem.type))
    }
}
#endif
