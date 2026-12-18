import SwiftUI
import WidgetKit
import ComposeApp

@main
struct iOSApp: App {
    // Only for Home Screen quick actions, which SwiftUI has no modifier for (see QuickActionSceneDelegate).
    @UIApplicationDelegateAdaptor private var appDelegate: AppDelegate

    init() {
        // WidgetCenter is Swift-only; WidgetSync.ios.kt calls this after it writes a new widget snapshot.
        WidgetSync.shared.reloadTimelines = { WidgetCenter.shared.reloadAllTimelines() }
        // Control Center controls (Shared/OpenRouteIntents.swift) run in this process and navigate here.
        ControlRouteHandler.open = { route in _ = DeepLinks.shared.open(route: route) }
        // ActivityKit is Swift-only too: the shared code hands over the live training plan as JSON.
        LiveActivities.shared.sync = { json in Task { @MainActor in LiveTrainingActivities.sync(json: json) } }
    }

    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            ContentView()
                // Home-screen widget taps: tkolymp://open?route=<app route> (see TKOlympWidgets/WidgetSnapshot.swift).
                .onOpenURL { url in
                    guard url.scheme == "tkolymp", url.host == "open",
                          let route = URLComponents(url: url, resolvingAgainstBaseURL: false)?
                            .queryItems?.first(where: { $0.name == "route" })?.value
                    else { return }
                    _ = DeepLinks.shared.open(route: route)
                }
        }
        .commands {
            // Hardware keyboard: ⌘1–⌘5 switch tabs (listed in the iPad ⌘ overlay and menu bar).
            CommandGroup(after: .sidebar) {
                let titles = KeyboardShortcuts.shared.tabTitles()
                ForEach(Array(titles.enumerated()), id: \.offset) { item in
                    Button(item.element) { KeyboardShortcuts.shared.openTab(index: Int32(item.offset)) }
                        .keyboardShortcut(KeyEquivalent(Character(String(item.offset + 1))), modifiers: .command)
                }
            }
        }
    }
}

// MARK: - Home Screen quick actions

// AppShortcuts.ios.kt publishes the items (type = app route); a tapped one reaches the scene delegate.
final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        configurationForConnecting connectingSceneSession: UISceneSession,
        options: UIScene.ConnectionOptions
    ) -> UISceneConfiguration {
        let config = UISceneConfiguration(name: nil, sessionRole: connectingSceneSession.role)
        config.delegateClass = QuickActionSceneDelegate.self
        return config
    }
}

final class QuickActionSceneDelegate: NSObject, UIWindowSceneDelegate {
    // Cold launch: the item arrives with the connection options; DeepLinks keeps it until navigation is up.
    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options connectionOptions: UIScene.ConnectionOptions) {
        if let item = connectionOptions.shortcutItem { _ = DeepLinks.shared.open(route: item.type) }
    }

    // App already running.
    func windowScene(
        _ windowScene: UIWindowScene,
        performActionFor shortcutItem: UIApplicationShortcutItem,
        completionHandler: @escaping (Bool) -> Void
    ) {
        completionHandler(DeepLinks.shared.open(route: shortcutItem.type))
    }
}
