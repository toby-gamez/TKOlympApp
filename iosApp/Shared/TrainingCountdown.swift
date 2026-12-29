import AppIntents
import Foundation

// The "start countdown" button of the My Next Training widget. Compiled into the app, where the intent runs
// (a LiveActivityIntent always runs in the app's process, launched in the background if needed), and into
// the widget extension, which draws the button.

/// A training of `widget_snapshot.json` that can be counted down; mirror of `WidgetSnapshotCountdown` in
/// shared/.../widget/WidgetSnapshot.kt. Keep the field names in sync.
struct TrainingCountdown: Codable, Hashable {
    var instanceId: Int64
    var eventId: Int64
    var title: String
    var location: String?
    var trainer: String?
    var startEpochMs: Int64
    var status: String

    /// The system ends a Live Activity after 8 hours, so an earlier start would never reach the training.
    static let maxLead: TimeInterval = 8 * 60 * 60

    var start: Date { Date(timeIntervalSince1970: TimeInterval(startEpochMs) / 1000) }
    /// Same form as `LiveTrainingPlan.Training.key`: a training moved to another time is a new one.
    var key: String { "\(instanceId)@\(startEpochMs)" }

    func canStart(at date: Date) -> Bool { start > date && start.addingTimeInterval(-Self.maxLead) <= date }

    /// All trainings in the snapshot; empty when logged out or before the app has written one.
    static func load() -> [TrainingCountdown] {
        struct File: Decodable { var countdowns: [TrainingCountdown]? }
        guard let url = FileManager.default
            .containerURL(forSecurityApplicationGroupIdentifier: CountdownState.appGroup)?
            .appendingPathComponent("widget_snapshot.json"),
              let data = try? Data(contentsOf: url) else { return [] }
        return (try? JSONDecoder().decode(File.self, from: data))?.countdowns ?? []
    }
}

/// What the app tells the widget about countdowns, in the App Group defaults. The app is the only writer.
enum CountdownState {
    static let appGroup = "group.com.tkolymp.tkolympapp"
    private static let startedKey = "countdown.started"
    private static let disabledKey = "countdown.disabled"
    private static var defaults: UserDefaults? { UserDefaults(suiteName: appGroup) }

    /// Keys of the countdowns the user started from the widget.
    static var started: Set<String> {
        get { Set(defaults?.stringArray(forKey: startedKey) ?? []) }
        set { defaults?.set(newValue.sorted(), forKey: startedKey) }
    }

    /// Live Activities are switched off for the app in iOS Settings; the button would do nothing.
    static var disabled: Bool {
        get { defaults?.bool(forKey: disabledKey) ?? false }
        set { defaults?.set(newValue, forKey: disabledKey) }
    }
}

/// Set by the app (iOSApp.init); nil in the widget extension.
@MainActor
enum CountdownHandler {
    static var set: ((_ key: String, _ on: Bool) async -> Void)?
}

struct SetTrainingCountdownIntent: LiveActivityIntent {
    static let title: LocalizedStringResource = "Training Countdown"
    static let isDiscoverable = false

    @Parameter(title: "Training") var key: String
    @Parameter(title: "On") var on: Bool

    init() {}
    init(key: String, on: Bool) {
        self.key = key
        self.on = on
    }

    @MainActor
    func perform() async throws -> some IntentResult {
        await CountdownHandler.set?(key, on)
        return .result()
    }
}
