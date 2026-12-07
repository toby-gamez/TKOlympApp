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

/// An intent that opens the app on one route.
protocol OpenRouteIntent: AppIntent {
    static var route: String { get }
}

// Each intent also declares openAppWhenRun/isDiscoverable itself: the build-time App Intents metadata
// (which the system reads) doesn't pick up values from a protocol extension.
extension OpenRouteIntent {
    @MainActor
    func perform() async throws -> some IntentResult {
        ControlRouteHandler.open?(Self.route)
        return .result()
    }
}

struct OpenCalendarIntent: OpenRouteIntent {
    static let title: LocalizedStringResource = "Open Calendar"
    static let description = IntentDescription("Opens the calendar in TK Olymp.")
    static let route = "calendar"
    static let openAppWhenRun = true
    static let isDiscoverable = false
}

struct AddSelfTrainingIntent: OpenRouteIntent {
    static let title: LocalizedStringResource = "New Training"
    static let description = IntentDescription("Opens the form for a new self-training in TK Olymp.")
    static let route = "personal_event_edit"
    static let openAppWhenRun = true
    static let isDiscoverable = false
}

struct OpenBoardIntent: OpenRouteIntent {
    static let title: LocalizedStringResource = "Open Board"
    static let description = IntentDescription("Opens the board in TK Olymp.")
    static let route = "board"
    static let openAppWhenRun = true
    static let isDiscoverable = false
}

struct OpenPaymentsIntent: OpenRouteIntent {
    static let title: LocalizedStringResource = "Open Payments"
    static let description = IntentDescription("Opens payments in TK Olymp.")
    static let route = "payments"
    static let openAppWhenRun = true
    static let isDiscoverable = false
}

struct OpenCstsIdIntent: OpenRouteIntent {
    static let title: LocalizedStringResource = "Show ČSTS ID"
    static let description = IntentDescription("Shows my ČSTS ID barcode for competition check-in.")
    static let route = "barcode"
    static let openAppWhenRun = true
    static let isDiscoverable = false
}
