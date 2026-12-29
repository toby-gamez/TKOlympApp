import Foundation
import SwiftUI
import WidgetKit

/// App Group shared with the app; the app's `WidgetSync.ios.kt` writes `widget_snapshot.json` here.
let tkAppGroup = "group.com.tkolymp.tkolympapp"

/// Mirror of `shared/.../widget/WidgetSnapshot.kt`. Keep the field names in sync.
struct WidgetSnapshot: Codable {
    struct Strings: Codable {
        var myTrainings, notLoggedIn, noUpcomingEvents, myNearestEvent, noNearestEvent: String
        var birthdays, noUpcomingBirthdays, nearestCompetition, noUpcomingCompetition: String
        var turns, today, tomorrow, inXDays, daysAway, dayAway: String
        // Missing in a snapshot written by an older version of the app.
        var startCountdown, stopCountdown, previousTrainings, nextTrainings: String?
    }
    struct Event: Codable, Hashable {
        var title: String
        var colorRgb: String?
        var location: String?
        var slotsEpochMs: [Int64]
        var route: String
    }
    struct Nearest: Codable {
        var date: String
        var title: String
        var colorRgb: String?
        var location: String?
        var firstSlotEpochMs: Int64?
        var route: String
    }
    struct Birthday: Codable, Hashable {
        var name: String
        var colorRgb: String?
        var nextBirthday: String
        var age: Int
    }
    struct Competition: Codable {
        var name: String
        var date: String
        var meta: String?
    }
    struct ToolboxEntry: Codable {
        var id: String
        var label: String
        var route: String
    }

    var version: Int
    var generatedAtEpochMs: Int64
    var loggedIn: Bool
    var accentLight: String?
    var accentDark: String?
    var strings: Strings
    var events: [Event]
    var nearest: Nearest?
    var birthdays: [Birthday]
    var competition: Competition?
    var toolbox: [ToolboxEntry]
    var countdowns: [TrainingCountdown]?

    static func load() -> WidgetSnapshot? {
        guard let url = FileManager.default
            .containerURL(forSecurityApplicationGroupIdentifier: tkAppGroup)?
            .appendingPathComponent("widget_snapshot.json"),
              let data = try? Data(contentsOf: url) else { return nil }
        return try? JSONDecoder().decode(WidgetSnapshot.self, from: data)
    }

    /// Shown before the app has written anything (installed, never opened).
    static var placeholder: WidgetSnapshot {
        let cs = Locale.current.language.languageCode?.identifier == "cs"
        let open = cs ? "Otevřete aplikaci TK Olymp" : "Open TK Olymp"
        return WidgetSnapshot(
            version: 1, generatedAtEpochMs: 0, loggedIn: false, accentLight: nil, accentDark: nil,
            strings: Strings(
                myTrainings: cs ? "Moje tréninky" : "My Trainings", notLoggedIn: open,
                noUpcomingEvents: "", myNearestEvent: cs ? "Nejbližší trénink" : "My Next Training", noNearestEvent: "",
                birthdays: cs ? "Narozeniny" : "Birthdays", noUpcomingBirthdays: "",
                nearestCompetition: cs ? "Nejbližší soutěž" : "Nearest competition", noUpcomingCompetition: "",
                turns: "", today: cs ? "Dnes" : "Today", tomorrow: cs ? "Zítra" : "Tomorrow",
                inXDays: cs ? "Za %d dní" : "In %d days", daysAway: "", dayAway: ""
            ),
            events: [], nearest: nil, birthdays: [], competition: nil,
            toolbox: [
                ToolboxEntry(id: "CALENDAR", label: cs ? "Kalendář" : "Calendar", route: "calendar"),
                ToolboxEntry(id: "BOARD", label: cs ? "Nástěnka" : "Board", route: "board"),
                ToolboxEntry(id: "EVENTS", label: cs ? "Soustředění" : "Events", route: "events"),
                ToolboxEntry(id: "COMPETITIONS", label: cs ? "Soutěže" : "Competitions", route: "organization/csts"),
            ]
        )
    }
}

// MARK: - Timeline

struct SnapshotEntry: TimelineEntry {
    let date: Date
    let snapshot: WidgetSnapshot
    /// How strongly iOS should surface this widget in a Smart Stack / StandBy at [date].
    var relevance: TimelineEntryRelevance? = nil
    /// First row to show in My Trainings, when the user has paged it.
    var firstRow = 0
}

/// What makes a widget worth rotating to the top of a Smart Stack.
enum SnapshotRelevance {
    /// From an hour before a training until half an hour after it starts.
    case trainings
    /// All day on a day with a birthday.
    case birthdays
    /// The day before and the day of the nearest competition.
    case competition

    static let leadTime: TimeInterval = 60 * 60
    static let afterStart: TimeInterval = 30 * 60

    func relevance(at date: Date, snapshot: WidgetSnapshot) -> TimelineEntryRelevance? {
        guard snapshot.loggedIn else { return nil }
        let calendar = Calendar.current
        let endOfDay = calendar.date(byAdding: .day, value: 1, to: calendar.startOfDay(for: date))!
        switch self {
        case .trainings:
            // The training in progress or the next one starting within the lead time.
            let window = snapshot.slotDates
                .filter { $0.addingTimeInterval(Self.afterStart) > date && $0.addingTimeInterval(-Self.leadTime) <= date }
                .min()
            guard let start = window else { return nil }
            return TimelineEntryRelevance(score: 1, duration: start.addingTimeInterval(Self.afterStart).timeIntervalSince(date))
        case .birthdays:
            let today = snapshot.birthdays.contains { b in parseDate(b.nextBirthday).map { calendar.isDate($0, inSameDayAs: date) } ?? false }
            return today ? TimelineEntryRelevance(score: 0.5, duration: endOfDay.timeIntervalSince(date)) : nil
        case .competition:
            guard let c = snapshot.competition, let day = parseDate(c.date) else { return nil }
            let days = calendar.dateComponents([.day], from: calendar.startOfDay(for: date), to: day).day ?? -1
            guard days == 0 || days == 1 else { return nil }
            return TimelineEntryRelevance(score: days == 0 ? 0.8 : 0.4, duration: endOfDay.timeIntervalSince(date))
        }
    }
}

extension WidgetSnapshot {
    var slotDates: [Date] {
        events.flatMap { $0.slotsEpochMs }.map { Date(timeIntervalSince1970: TimeInterval($0) / 1000) }
    }
}

/// Entries at "now", at every upcoming slot start (so passed trainings drop off), an hour before each slot
/// (when it becomes relevant) and at each of the next midnights (day counters). The data itself only
/// changes when the app writes a new snapshot. [pagedFamily] is the widget size whose paging applies.
func snapshotTimeline(
    now: Date = Date(), relevance: SnapshotRelevance? = nil, pagedFamily: Int? = nil
) -> Timeline<SnapshotEntry> {
    let snapshot = WidgetSnapshot.load() ?? .placeholder
    let calendar = Calendar.current
    var dates: Set<Date> = [now]
    var midnight = calendar.startOfDay(for: now)
    for _ in 0..<7 {
        midnight = calendar.date(byAdding: .day, value: 1, to: midnight)!
        dates.insert(midnight)
    }
    let horizon = midnight
    for d in snapshot.slotDates {
        if d > now && d < horizon { dates.insert(d) }
        if relevance == .trainings {
            let before = d.addingTimeInterval(-SnapshotRelevance.leadTime)
            if before > now && before < horizon { dates.insert(before) }
        }
    }
    if relevance == .trainings {
        // The countdown button appears and disappears.
        for c in snapshot.countdowns ?? [] {
            for d in [c.start.addingTimeInterval(-TrainingCountdown.maxLead), c.start] where d > now && d < horizon {
                dates.insert(d)
            }
        }
    }
    let paging = pagedFamily.flatMap { TrainingsPaging.load(family: $0, now: now) }
    if let paging { dates.insert(paging.until) }
    let entries = dates.sorted().prefix(60).map { date in
        SnapshotEntry(
            date: date, snapshot: snapshot, relevance: relevance?.relevance(at: date, snapshot: snapshot),
            firstRow: paging.map { date < $0.until ? $0.start : 0 } ?? 0
        )
    }
    return Timeline(entries: Array(entries), policy: .atEnd)
}

struct SnapshotProvider: TimelineProvider {
    var relevance: SnapshotRelevance? = nil
    var paged = false

    func placeholder(in context: Context) -> SnapshotEntry { SnapshotEntry(date: Date(), snapshot: .placeholder) }
    func getSnapshot(in context: Context, completion: @escaping (SnapshotEntry) -> Void) {
        completion(SnapshotEntry(date: Date(), snapshot: WidgetSnapshot.load() ?? .placeholder))
    }
    func getTimeline(in context: Context, completion: @escaping (Timeline<SnapshotEntry>) -> Void) {
        completion(snapshotTimeline(relevance: relevance, pagedFamily: paged ? context.family.rawValue : nil))
    }
}

// MARK: - Helpers

/// `tkolymp://open?route=<app route>`, handled by `iOSApp.onOpenURL`.
func deepLink(_ route: String) -> URL {
    var c = URLComponents()
    c.scheme = "tkolymp"
    c.host = "open"
    c.queryItems = [URLQueryItem(name: "route", value: route)]
    return c.url!
}

func parseDate(_ iso: String) -> Date? {
    let f = DateFormatter()
    f.calendar = Calendar(identifier: .gregorian)
    f.locale = Locale(identifier: "en_US_POSIX")
    f.timeZone = .current
    f.dateFormat = "yyyy-MM-dd"
    return f.date(from: String(iso.prefix(10)))
}

/// Whole days from [now]'s day to [date]'s day, never negative.
func daysFrom(_ now: Date, to date: Date) -> Int {
    let cal = Calendar.current
    let d = cal.dateComponents([.day], from: cal.startOfDay(for: now), to: cal.startOfDay(for: date)).day ?? 0
    return max(0, d)
}

extension Color {
    init?(hex: String?) {
        guard var s = hex?.trimmingCharacters(in: .whitespaces), !s.isEmpty else { return nil }
        if s.hasPrefix("#") { s.removeFirst() }
        if s.count == 8 { s = String(s.suffix(6)) }
        guard s.count == 6, let v = UInt32(s, radix: 16) else { return nil }
        self.init(red: Double((v >> 16) & 0xFF) / 255, green: Double((v >> 8) & 0xFF) / 255, blue: Double(v & 0xFF) / 255)
    }
}
