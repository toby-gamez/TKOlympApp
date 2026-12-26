import SwiftUI

// The card Siri and Shortcuts show under a spoken answer (SiriShortcuts.swift). English like the answers.

/// What a snippet shows: a header and a few rows, or a one-line message when there is nothing to list.
struct SiriCard {
    struct Row: Identifiable {
        let id = UUID()
        /// Big left column: a time ("17:00") or a short date ("10 Jan").
        var leading: String
        /// Small line under [leading]: "Mon", "in 15 days".
        var leadingDetail: String? = nil
        var title: String
        var subtitle: String? = nil
    }

    var title: String
    var symbol: String
    var rows: [Row] = []
    /// Shown instead of rows when there are none.
    var message: String? = nil
}

enum SiriCards {
    private static let maxRows = 5

    static func today(_ snapshot: SiriSnapshot?, now: Date = Date()) -> SiriCard {
        var card = SiriCard(title: "Today", symbol: "figure.dance")
        guard let s = available(snapshot, into: &card) else { return card }
        let today = s.slots.filter { Calendar.current.isDate($0.date, inSameDayAs: now) && $0.date >= now }
        card.rows = today.prefix(maxRows).map { SiriCard.Row(leading: Speech.time($0.date), title: $0.title, subtitle: $0.location) }
        if card.rows.isEmpty { card.message = "No more trainings today" }
        return card
    }

    static func next(_ snapshot: SiriSnapshot?, now: Date = Date()) -> SiriCard {
        var card = SiriCard(title: "Next training", symbol: "clock")
        guard let s = available(snapshot, into: &card) else { return card }
        if let n = s.slots.first(where: { $0.date >= now }) {
            card.rows = [SiriCard.Row(leading: Speech.time(n.date), leadingDetail: shortDay(n.date, now: now), title: n.title, subtitle: n.location)]
        } else if let n = s.nearest, let ms = n.firstSlotEpochMs, Date(timeIntervalSince1970: TimeInterval(ms) / 1000) >= now {
            let date = Date(timeIntervalSince1970: TimeInterval(ms) / 1000)
            card.rows = [SiriCard.Row(leading: Speech.time(date), leadingDetail: shortDay(date, now: now), title: n.title, subtitle: n.location)]
        } else {
            card.message = "No upcoming trainings"
        }
        return card
    }

    static func competition(_ snapshot: SiriSnapshot?, now: Date = Date()) -> SiriCard {
        var card = SiriCard(title: "Nearest competition", symbol: "trophy")
        guard let s = available(snapshot, into: &card) else { return card }
        guard let c = s.competition, let date = Speech.parseDay(c.date), Speech.days(from: now, to: date) >= 0 else {
            card.message = "No upcoming competition"
            return card
        }
        card.rows = [SiriCard.Row(leading: shortDate(date), leadingDetail: inDays(date, now: now), title: c.name, subtitle: c.meta)]
        return card
    }

    static func birthdays(_ snapshot: SiriSnapshot?, now: Date = Date()) -> SiriCard {
        var card = SiriCard(title: "Birthdays", symbol: "gift")
        guard let s = available(snapshot, into: &card) else { return card }
        let upcoming = s.birthdays.compactMap { b -> (SiriSnapshot.Birthday, Date)? in
            guard let d = Speech.parseDay(b.nextBirthday), Speech.days(from: now, to: d) >= 0 else { return nil }
            return (b, d)
        }.sorted { $0.1 < $1.1 }
        card.rows = upcoming.prefix(maxRows).map { b, d in
            SiriCard.Row(leading: shortDate(d), leadingDetail: inDays(d, now: now), title: b.name, subtitle: "Turns \(b.age)")
        }
        if card.rows.isEmpty { card.message = "No birthdays in the next month" }
        return card
    }

    /// The snapshot when it can be shown; otherwise fills in the card's message and returns nil.
    private static func available(_ snapshot: SiriSnapshot?, into card: inout SiriCard) -> SiriSnapshot? {
        guard let snapshot else { card.message = "Open TK Olymp to load your schedule"; return nil }
        guard snapshot.loggedIn else { card.message = "Log in to TK Olymp"; return nil }
        return snapshot
    }

    private static func shortDate(_ date: Date) -> String {
        date.formatted(Date.FormatStyle().day().month(.abbreviated).locale(Speech.locale))
    }

    /// "Today", "Tomorrow" or "Mon".
    private static func shortDay(_ date: Date, now: Date) -> String {
        switch Speech.days(from: now, to: date) {
        case 0: return "Today"
        case 1: return "Tomorrow"
        case 2..<7: return date.formatted(Date.FormatStyle().weekday(.abbreviated).locale(Speech.locale))
        default: return shortDate(date)
        }
    }

    private static func inDays(_ date: Date, now: Date) -> String {
        switch Speech.days(from: now, to: date) {
        case 0: return "Today"
        case 1: return "Tomorrow"
        case let n: return "in \(n) days"
        }
    }
}

/// The SwiftUI card. Siri draws its own platter behind it, so it uses system colours and no background.
struct SiriSnippetView: View {
    let card: SiriCard

    private let accent = Color.red

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Label(card.title.uppercased(), systemImage: card.symbol)
                .font(.caption.weight(.semibold))
                .foregroundStyle(accent)
            if let message = card.message {
                Text(message)
                    .font(.body)
                    .foregroundStyle(.secondary)
            }
            ForEach(Array(card.rows.enumerated()), id: \.element.id) { index, row in
                if index > 0 { Divider() }
                HStack(alignment: .firstTextBaseline, spacing: 12) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(row.leading)
                            .font(.title3.weight(.semibold).monospacedDigit())
                        if let detail = row.leadingDetail {
                            Text(detail).font(.caption).foregroundStyle(.secondary)
                        }
                    }
                    .frame(minWidth: 64, alignment: .leading)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(row.title).font(.body.weight(.medium)).lineLimit(2)
                        if let subtitle = row.subtitle, !subtitle.isEmpty {
                            Text(subtitle).font(.subheadline).foregroundStyle(.secondary).lineLimit(1)
                        }
                    }
                    Spacer(minLength: 0)
                }
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}
