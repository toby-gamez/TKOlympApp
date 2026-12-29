import SwiftUI
import WidgetKit
import UserNotifications
import ComposeApp
import FirebaseCore
import FirebaseAnalytics

@main
struct iOSApp: App {
    // Only for Home Screen quick actions, which SwiftUI has no modifier for (see QuickActionSceneDelegate).
    @UIApplicationDelegateAdaptor private var appDelegate: AppDelegate

    init() {
        // WidgetCenter is Swift-only; WidgetSync.ios.kt calls this after it writes a new widget snapshot.
        WidgetSync.shared.reloadTimelines = {
            WidgetCenter.shared.reloadAllTimelines()
            Task { @MainActor in await LiveTrainingActivities.reconcileManual() }
        }
        // The countdown button of the My Next Training widget (Shared/TrainingCountdown.swift) runs in this process.
        CountdownHandler.set = { key, on in await LiveTrainingActivities.setManual(key: key, on: on) }
        // Control Center controls (Shared/OpenRouteIntents.swift) run in this process and navigate here.
        ControlRouteHandler.open = { route in _ = DeepLinks.shared.open(route: route) }
        // ActivityKit is Swift-only too: the shared code hands over the live training plan as JSON.
        LiveActivities.shared.sync = { json in Task { @MainActor in LiveTrainingActivities.sync(json: json) } }
        // The Profile tip's "Turn on" (SiriShortcuts.ios.kt); the shortcuts themselves are in SiriShortcuts.swift.
        SiriShortcutsBridge.shared.updateParameters = { TKOlympShortcuts.updateAppShortcutParameters() }
        // Screens the user opens teach Siri when to suggest a shortcut (donateSiriActivity in SiriShortcuts.ios.kt).
        SiriShortcutsBridge.shared.donate = { kind in SiriDonations.donate(kind: kind) }
    }

    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            ContentView()
                .onChange(of: scenePhase, initial: true) { _, phase in
                    if phase == .active { Task { await LiveTrainingActivities.reconcileManual() } }
                }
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
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        AnalyticsConsent.start()
        // Must be set before launch finishes so a tap that launched the app is delivered too.
        UNUserNotificationCenter.current().delegate = NotificationTapHandler.shared
        return true
    }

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

// MARK: - Local notifications

/// Reminders scheduled by NotificationSchedulerIos.kt: a tap opens the event (same route as Android's
/// NotificationReceiver), and a reminder that fires while the app is open is still shown as a banner.
final class NotificationTapHandler: NSObject, UNUserNotificationCenterDelegate {
    static let shared = NotificationTapHandler()

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification
    ) async -> UNNotificationPresentationOptions {
        [.banner, .list, .sound]
    }

    @MainActor
    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse) async {
        let info = response.notification.request.content.userInfo
        guard response.actionIdentifier == UNNotificationDefaultActionIdentifier,
              let eventId = info["eventId"] as? String, Int64(eventId) != nil else { return }
        let tab = (info["tab"] as? String).flatMap { Int($0) } ?? 0
        // DeepLinks keeps the route until navigation is up, so a cold launch works too.
        _ = DeepLinks.shared.open(route: "event/\(eventId)?tab=\(tab)")
    }
}

// MARK: - Firebase Analytics

/// Firebase Analytics, the iOS counterpart of Android's MainActivity.syncAnalyticsConsent. Collection is off
/// in Info.plist (FIREBASE_ANALYTICS_COLLECTION_ENABLED = false) and is switched on only once the analytics
/// consent is stored: OnboardingStorage.ios.kt writes "analytics_consent_accepted" to the standard UserDefaults
/// when the consent screen or the legal-update dialog (both disclose the analytics) is accepted. No advertising ID, no ad personalisation, no Crashlytics: crashes go through ErrorReporter.
enum AnalyticsConsent {
    private static let consentKey = "analytics_consent_accepted"
    private static var applied: Bool?
    private static var observer: NSObjectProtocol?

    static func start() {
        // Without GoogleService-Info.plist FirebaseApp.configure() throws, so skip Firebase altogether.
        guard Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist") != nil else { return }
        FirebaseApp.configure()
        sync()
        observer = NotificationCenter.default.addObserver(
            forName: UserDefaults.didChangeNotification, object: nil, queue: .main
        ) { _ in sync() }
    }

    private static func sync() {
        let accepted = UserDefaults.standard.bool(forKey: consentKey)
        guard accepted != applied else { return }
        let wasCollecting = applied == true
        applied = accepted
        Analytics.setAnalyticsCollectionEnabled(accepted)
        // Withdrawn in Settings: also drop the app instance id and the data not yet uploaded.
        if wasCollecting && !accepted { Analytics.resetAnalyticsData() }
    }
}
