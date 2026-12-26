import AppIntents
import Foundation
import SwiftUI

// Siri / Shortcuts / Spotlight / Action button. Siri has no Czech, so the phrases and the spoken answers are
// English (the development language). The answering intents run in the app process without opening the app
// and read the widget snapshot the app keeps in the App Group (WidgetSync.ios.kt), so they need no network
// or Kotlin services; the open-route intents hand a route to the shared navigation (ControlRouteHandler).

// MARK: - Snapshot

/// The part of `widget_snapshot.json` Siri answers from; mirror of `shared/.../widget/WidgetSnapshot.kt`
/// (unknown keys are ignored, so this only lists what it reads).
struct SiriSnapshot: Decodable {
    struct Event: Decodable {
        var title: String
        var location: String?
        var slotsEpochMs: [Int64]
    }
    struct Nearest: Decodable {
        var title: String
        var location: String?
        var firstSlotEpochMs: Int64?
    }
    struct Birthday: Decodable {
        var name: String
        var nextBirthday: String
        var age: Int
    }
    struct Competition: Decodable {
        var name: String
        var date: String
        var meta: String?
    }

    var generatedAtEpochMs: Int64
    var loggedIn: Bool
    var events: [Event]
    var nearest: Nearest?
    var birthdays: [Birthday]
    var competition: Competition?

    static func load() -> SiriSnapshot? {
        guard let url = FileManager.default
            .containerURL(forSecurityApplicationGroupIdentifier: "group.com.tkolymp.tkolympapp")?
            .appendingPathComponent("widget_snapshot.json"),
              let data = try? Data(contentsOf: url) else { return nil }
        return try? JSONDecoder().decode(SiriSnapshot.self, from: data)
    }
}

/// One training time: an event row of the snapshot expanded into its slots.
struct Slot {
    var date: Date
    var title: String
    var location: String?
}

extension SiriSnapshot {
    var slots: [Slot] {
        events.flatMap { e in
            e.slotsEpochMs.map { Slot(date: Date(timeIntervalSince1970: TimeInterval($0) / 1000), title: e.title, location: e.location) }
        }.sorted { $0.date < $1.date }
    }

    /// The snapshot is rewritten whenever the app runs; after a day without the app it may miss changes.
    func staleHint(now: Date) -> String {
        let age = now.timeIntervalSince1970 - TimeInterval(generatedAtEpochMs) / 1000
        return age > 24 * 3600 ? " Open TK Olymp to refresh your schedule." : ""
    }
}

// MARK: - Spoken English formatting

enum Speech {
    static let locale = Locale(identifier: "en_GB")

    static func time(_ date: Date) -> String {
        date.formatted(Date.FormatStyle(date: .omitted, time: .shortened).locale(locale))
    }

    /// "today", "tomorrow", "on Monday", or "on Saturday 10 January" beyond a week.
    static func day(_ date: Date, now: Date) -> String {
        let n = days(from: now, to: date)
        if n == 0 { return "today" }
        if n == 1 { return "tomorrow" }
        let style = n < 7
            ? Date.FormatStyle().weekday(.wide).locale(locale)
            : Date.FormatStyle().weekday(.wide).day().month(.wide).locale(locale)
        return "on " + date.formatted(style)
    }

    /// Calendar days from [now]'s day to [date]'s day (negative in the past).
    static func days(from now: Date, to date: Date) -> Int {
        let cal = Calendar.current
        return cal.dateComponents([.day], from: cal.startOfDay(for: now), to: cal.startOfDay(for: date)).day ?? 0
    }

    static func list(_ items: [String]) -> String {
        items.formatted(.list(type: .and).locale(locale))
    }

    /// `yyyy-MM-dd` from the snapshot, as a local date.
    static func parseDay(_ s: String) -> Date? {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = "yyyy-MM-dd"
        return f.date(from: s)
    }

    static func place(_ location: String?) -> String {
        guard let l = location?.trimmingCharacters(in: .whitespaces), !l.isEmpty else { return "" }
        return " in \(l)"
    }
}

// MARK: - Answers

/// The spoken answers, apart from the intents so they can be checked without Siri.
enum SiriAnswers {
    static func today(_ snapshot: SiriSnapshot?, now: Date = Date()) -> String {
        if let answer = unavailableAnswer(snapshot) { return answer }
        let s = snapshot!
        let all = s.slots
        let today = all.filter { Calendar.current.isDate($0.date, inSameDayAs: now) && $0.date >= now }
        guard !today.isEmpty else {
            var text = "You have no more trainings today."
            if let next = all.first(where: { $0.date >= now }) {
                text += " Your next one is \(next.title) \(Speech.day(next.date, now: now)) at \(Speech.time(next.date))."
            }
            return text + s.staleHint(now: now)
        }
        // One part per trainer/event, in time order: "Novák at 17:00 and 18:30 at Sál 1".
        var order: [String] = []
        var byTitle: [String: [Slot]] = [:]
        for slot in today {
            if byTitle[slot.title] == nil { order.append(slot.title) }
            byTitle[slot.title, default: []].append(slot)
        }
        let parts = order.map { title -> String in
            let slots = byTitle[title]!
            return "\(title) at \(Speech.list(slots.map { Speech.time($0.date) }))\(Speech.place(slots[0].location))"
        }
        let count = today.count == 1 ? "one training" : "\(today.count) trainings"
        // Semicolons keep "17:00 and 18:30" apart from the next trainer when spoken.
        return "Today you have \(count): \(parts.joined(separator: "; "))." + s.staleHint(now: now)
    }

    static func next(_ snapshot: SiriSnapshot?, now: Date = Date()) -> String {
        if let answer = unavailableAnswer(snapshot) { return answer }
        let s = snapshot!
        if let next = s.slots.first(where: { $0.date >= now }) {
            return "Your next training is \(next.title) \(Speech.day(next.date, now: now)) at \(Speech.time(next.date))\(Speech.place(next.location))."
                + s.staleHint(now: now)
        }
        // The event list covers two weeks; the nearest day looks up to a year ahead.
        if let n = s.nearest, let ms = n.firstSlotEpochMs {
            let date = Date(timeIntervalSince1970: TimeInterval(ms) / 1000)
            if date >= now {
                return "Your next training is \(n.title) \(Speech.day(date, now: now)) at \(Speech.time(date))\(Speech.place(n.location))."
                    + s.staleHint(now: now)
            }
        }
        return "You have no upcoming trainings." + s.staleHint(now: now)
    }

    static func competition(_ snapshot: SiriSnapshot?, now: Date = Date()) -> String {
        if let answer = unavailableAnswer(snapshot) { return answer }
        let s = snapshot!
        guard let c = s.competition, let date = Speech.parseDay(c.date), Speech.days(from: now, to: date) >= 0 else {
            return "There is no upcoming competition." + s.staleHint(now: now)
        }
        let days = Speech.days(from: now, to: date)
        let when = days <= 1 ? Speech.day(date, now: now) : "\(Speech.day(date, now: now)), in \(days) days"
        return "The nearest competition is \(c.name) \(when)." + s.staleHint(now: now)
    }

    static func birthdays(_ snapshot: SiriSnapshot?, now: Date = Date()) -> String {
        if let answer = unavailableAnswer(snapshot) { return answer }
        let s = snapshot!
        let upcoming = s.birthdays.compactMap { b -> (SiriSnapshot.Birthday, Date)? in
            guard let d = Speech.parseDay(b.nextBirthday), Speech.days(from: now, to: d) >= 0 else { return nil }
            return (b, d)
        }.sorted { $0.1 < $1.1 }
        guard !upcoming.isEmpty else { return "Nobody has a birthday in the next month." + s.staleHint(now: now) }
        let spokenCount = 3
        var parts = upcoming.prefix(spokenCount).map { b, d in "\(b.name) turns \(b.age) \(Speech.day(d, now: now))" }
        if upcoming.count > spokenCount { parts.append("\(upcoming.count - spokenCount) more soon") }
        return Speech.list(parts) + "." + s.staleHint(now: now)
    }

    /// The answer when there is no snapshot to read, or nil when there is one for a logged-in user.
    private static func unavailableAnswer(_ snapshot: SiriSnapshot?) -> String? {
        guard let snapshot else { return "Open TK Olymp once, then I can tell you about your schedule." }
        return snapshot.loggedIn ? nil : "Log in to TK Olymp first, then I can tell you about your schedule."
    }
}

// MARK: - Answering intents

private func spoken(_ text: String) -> IntentDialog { IntentDialog(stringLiteral: text) }

struct TodayTrainingsIntent: AppIntent {
    static let title: LocalizedStringResource = "Today's Trainings"
    static let description = IntentDescription("Tells you which trainings you have today in TK Olymp.")

    func perform() async throws -> some IntentResult & ProvidesDialog & ShowsSnippetView {
        let snapshot = SiriSnapshot.load()
        return .result(dialog: spoken(SiriAnswers.today(snapshot)), view: SiriSnippetView(card: SiriCards.today(snapshot)))
    }
}

struct NextTrainingIntent: AppIntent {
    static let title: LocalizedStringResource = "Next Training"
    static let description = IntentDescription("Tells you when your next training in TK Olymp is.")

    func perform() async throws -> some IntentResult & ProvidesDialog & ShowsSnippetView {
        let snapshot = SiriSnapshot.load()
        return .result(dialog: spoken(SiriAnswers.next(snapshot)), view: SiriSnippetView(card: SiriCards.next(snapshot)))
    }
}

struct NextCompetitionIntent: AppIntent {
    static let title: LocalizedStringResource = "Next Competition"
    static let description = IntentDescription("Tells you when the nearest competition in TK Olymp is.")

    func perform() async throws -> some IntentResult & ProvidesDialog & ShowsSnippetView {
        let snapshot = SiriSnapshot.load()
        return .result(dialog: spoken(SiriAnswers.competition(snapshot)), view: SiriSnippetView(card: SiriCards.competition(snapshot)))
    }
}

struct UpcomingBirthdaysIntent: AppIntent {
    static let title: LocalizedStringResource = "Upcoming Birthdays"
    static let description = IntentDescription("Tells you who in the club has a birthday soon.")

    func perform() async throws -> some IntentResult & ProvidesDialog & ShowsSnippetView {
        let snapshot = SiriSnapshot.load()
        return .result(dialog: spoken(SiriAnswers.birthdays(snapshot)), view: SiriSnippetView(card: SiriCards.birthdays(snapshot)))
    }
}

// MARK: - Open-route intents

// Separate from the Control Center intents (Shared/OpenRouteIntents.swift): those are compiled into the widget
// extension too and stay hidden, while these live only in the app and show up in Shortcuts and Spotlight.

struct SiriOpenCstsIdIntent: OpenRouteIntent {
    static let title: LocalizedStringResource = "Show ČSTS ID"
    static let description = IntentDescription("Shows my ČSTS ID barcode for competition check-in.")
    static let route = "barcode"
    static let openAppWhenRun = true
}

struct SiriOpenCalendarIntent: OpenRouteIntent {
    static let title: LocalizedStringResource = "Open Calendar"
    static let description = IntentDescription("Opens the calendar in TK Olymp.")
    static let route = "calendar"
    static let openAppWhenRun = true
}

struct SiriOpenBoardIntent: OpenRouteIntent {
    static let title: LocalizedStringResource = "Open Board"
    static let description = IntentDescription("Opens the board in TK Olymp.")
    static let route = "board"
    static let openAppWhenRun = true
}

struct SiriOpenPaymentsIntent: OpenRouteIntent {
    static let title: LocalizedStringResource = "Open Payments"
    static let description = IntentDescription("Opens payments in TK Olymp.")
    static let route = "payments"
    static let openAppWhenRun = true
}

struct SiriAddTrainingIntent: OpenRouteIntent {
    static let title: LocalizedStringResource = "New Training"
    static let description = IntentDescription("Opens the form for a new self-training in TK Olymp.")
    static let route = "personal_event_edit"
    static let openAppWhenRun = true
}

// MARK: - Donations

/// Called through SiriShortcutsBridge.donate when the user opens the matching screen (SiriShortcuts.ios.kt).
enum SiriDonations {
    static func donate(kind: String) {
        let manager = IntentDonationManager.shared
        switch kind {
        case "today": _ = manager.donate(intent: TodayTrainingsIntent())
        case "next": _ = manager.donate(intent: NextTrainingIntent())
        case "competition": _ = manager.donate(intent: NextCompetitionIntent())
        case "cstsId": _ = manager.donate(intent: SiriOpenCstsIdIntent())
        case "board": _ = manager.donate(intent: SiriOpenBoardIntent())
        case "payments": _ = manager.donate(intent: SiriOpenPaymentsIntent())
        case "newTraining": _ = manager.donate(intent: SiriAddTrainingIntent())
        default: break
        }
    }
}

// MARK: - App Shortcuts

/// Registered with Siri when the app is installed; nothing to switch on. Each phrase must name the app.
/// At most 10 shortcuts per app.
struct TKOlympShortcuts: AppShortcutsProvider {
    static let shortcutTileColor: ShortcutTileColor = .red

    static var appShortcuts: [AppShortcut] {
        AppShortcut(
            intent: TodayTrainingsIntent(),
            phrases: [
                "When is my training today in \(.applicationName)",
                "When do I have training today in \(.applicationName)",
                "What trainings do I have today in \(.applicationName)",
                "What's on today in \(.applicationName)",
                "\(.applicationName) today",
            ],
            shortTitle: "Today's Trainings",
            systemImageName: "figure.dance"
        )
        AppShortcut(
            intent: NextTrainingIntent(),
            phrases: [
                "When is my next training in \(.applicationName)",
                "What's my next training in \(.applicationName)",
                "Next training in \(.applicationName)",
            ],
            shortTitle: "Next Training",
            systemImageName: "clock"
        )
        AppShortcut(
            intent: NextCompetitionIntent(),
            phrases: [
                "When is the next competition in \(.applicationName)",
                "What's the next competition in \(.applicationName)",
                "Next competition in \(.applicationName)",
            ],
            shortTitle: "Next Competition",
            systemImageName: "trophy"
        )
        AppShortcut(
            intent: UpcomingBirthdaysIntent(),
            phrases: [
                "Who has a birthday soon in \(.applicationName)",
                "Upcoming birthdays in \(.applicationName)",
            ],
            shortTitle: "Birthdays",
            systemImageName: "gift"
        )
        AppShortcut(
            intent: SiriOpenCstsIdIntent(),
            phrases: [
                "Show my ID in \(.applicationName)",
                "Show my CSTS ID in \(.applicationName)",
                "Show my competitor ID in \(.applicationName)",
            ],
            shortTitle: "ČSTS ID",
            systemImageName: "barcode"
        )
        AppShortcut(
            intent: SiriOpenCalendarIntent(),
            phrases: [
                "Open my calendar in \(.applicationName)",
                "Show my calendar in \(.applicationName)",
            ],
            shortTitle: "Calendar",
            systemImageName: "calendar"
        )
        AppShortcut(
            intent: SiriOpenBoardIntent(),
            phrases: [
                "Open the board in \(.applicationName)",
                "Show announcements in \(.applicationName)",
            ],
            shortTitle: "Board",
            systemImageName: "megaphone"
        )
        AppShortcut(
            intent: SiriOpenPaymentsIntent(),
            phrases: [
                "Show my payments in \(.applicationName)",
                "Open payments in \(.applicationName)",
            ],
            shortTitle: "Payments",
            systemImageName: "creditcard"
        )
        AppShortcut(
            intent: SiriAddTrainingIntent(),
            phrases: [
                "Add a training in \(.applicationName)",
                "Log a training in \(.applicationName)",
            ],
            shortTitle: "New Training",
            systemImageName: "plus.circle"
        )
    }
}
