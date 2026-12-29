import AppIntents
import Foundation
import WidgetKit

/// Which row the My Trainings widget starts at after the user pages it. Kept per widget size, because the
/// sizes show a different number of rows, and only for a while: then the widget is back at the next training.
enum TrainingsPaging {
    static let resetAfter: TimeInterval = 5 * 60
    private static var defaults: UserDefaults? { UserDefaults(suiteName: tkAppGroup) }
    private static func key(_ family: Int, _ name: String) -> String { "trainingsPaging.\(family).\(name)" }

    static func save(start: Int, family: Int, now: Date = Date()) {
        defaults?.set(start, forKey: key(family, "start"))
        defaults?.set(now.addingTimeInterval(resetAfter), forKey: key(family, "until"))
    }

    /// The paged position and when it expires; nil at the beginning of the list.
    static func load(family: Int, now: Date) -> (start: Int, until: Date)? {
        guard let start = defaults?.integer(forKey: key(family, "start")), start > 0,
              let until = defaults?.object(forKey: key(family, "until")) as? Date, until > now else { return nil }
        return (start, until)
    }
}

/// Runs in the widget extension; WidgetKit redraws the widget when it finishes.
struct PageTrainingsIntent: AppIntent {
    static let title: LocalizedStringResource = "Page Trainings"
    static let isDiscoverable = false

    @Parameter(title: "Start") var start: Int
    @Parameter(title: "Widget Size") var family: Int

    init() {}
    init(start: Int, family: Int) {
        self.start = start
        self.family = family
    }

    func perform() async throws -> some IntentResult {
        TrainingsPaging.save(start: max(0, start), family: family)
        return .result()
    }
}
