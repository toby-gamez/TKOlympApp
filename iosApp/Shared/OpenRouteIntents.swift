import AppIntents
import Foundation

// Control Center / Lock Screen controls (TKOlympWidgets/ControlWidgets.swift) run these intents.
// openAppWhenRun makes the system launch the app and run perform() in the app process, which only
// works when the intent is compiled into both the app and the widget extension: this folder is a
// member of both targets. (Returning an OpenURLIntent from the extension does not open the app.)

/// Set by the app (iOSApp.init) to hand a route to the shared navigation; nil in the widget extension.
@MainActor
enum ControlRouteHandler {
    static var open: ((String) -> Void)?
}

struct OpenCalendarIntent: AppIntent {
    static let title: LocalizedStringResource = "Open Calendar"
    static let description = IntentDescription("Opens the calendar in TK Olymp.")
    static let isDiscoverable = false
    static let openAppWhenRun = true

    @MainActor
    func perform() async throws -> some IntentResult {
        ControlRouteHandler.open?("calendar")
        return .result()
    }
}

struct AddSelfTrainingIntent: AppIntent {
    static let title: LocalizedStringResource = "New Training"
    static let description = IntentDescription("Opens the form for a new self-training in TK Olymp.")
    static let isDiscoverable = false
    static let openAppWhenRun = true

    @MainActor
    func perform() async throws -> some IntentResult {
        ControlRouteHandler.open?("personal_event_edit")
        return .result()
    }
}
