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
}

/// Entries at "now", at every upcoming slot start (so passed trainings drop off) and at each of the next
/// midnights (day counters). The data itself only changes when the app writes a new snapshot.
func snapshotTimeline(now: Date = Date()) -> Timeline<SnapshotEntry> {
    let snapshot = WidgetSnapshot.load() ?? .placeholder
    let calendar = Calendar.current
    var dates: Set<Date> = [now]
    var midnight = calendar.startOfDay(for: now)
    for _ in 0..<7 {
        midnight = calendar.date(byAdding: .day, value: 1, to: midnight)!
        dates.insert(midnight)
    }
    let horizon = midnight
    for event in snapshot.events {
        for ms in event.slotsEpochMs {
            let d = Date(timeIntervalSince1970: TimeInterval(ms) / 1000)
            if d > now && d < horizon { dates.insert(d) }
        }
    }
    let entries = dates.sorted().prefix(60).map { SnapshotEntry(date: $0, snapshot: snapshot) }
    return Timeline(entries: Array(entries), policy: .atEnd)
}

struct SnapshotProvider: TimelineProvider {
    func placeholder(in context: Context) -> SnapshotEntry { SnapshotEntry(date: Date(), snapshot: .placeholder) }
    func getSnapshot(in context: Context, completion: @escaping (SnapshotEntry) -> Void) {
        completion(SnapshotEntry(date: Date(), snapshot: WidgetSnapshot.load() ?? .placeholder))
    }
    func getTimeline(in context: Context, completion: @escaping (Timeline<SnapshotEntry>) -> Void) {
        completion(snapshotTimeline())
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
