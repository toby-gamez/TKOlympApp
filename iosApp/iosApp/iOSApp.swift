import SwiftUI
import WidgetKit
import ComposeApp

@main
struct iOSApp: App {
    init() {
        // WidgetCenter is Swift-only; WidgetSync.ios.kt calls this after it writes a new widget snapshot.
        WidgetSync.shared.reloadTimelines = { WidgetCenter.shared.reloadAllTimelines() }
        // Control Center controls (Shared/OpenRouteIntents.swift) run in this process and navigate here.
        ControlRouteHandler.open = { route in _ = DeepLinks.shared.open(route: route) }
    }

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
    }
}
