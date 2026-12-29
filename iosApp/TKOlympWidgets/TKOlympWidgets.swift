import AppIntents
import SwiftUI
import WidgetKit

@main
struct TKOlympWidgetBundle: WidgetBundle {
    var body: some Widget {
        MyEventsWidget()
        NearestEventWidget()
        BirthdaysWidget()
        NextCompetitionWidget()
        ToolboxWidget()
        LockScreenNextTrainingWidget()
        CalendarControl()
        AddSelfTrainingControl()
        BoardControl()
        PaymentsControl()
        CstsIdControl()
        LiveTrainingActivityWidget()
    }
}

private extension View {
    func tkBackground() -> some View { containerBackground(Color(.systemBackground), for: .widget) }
}

// MARK: - My trainings

struct MyEventsWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "MyEventsWidget", provider: SnapshotProvider(relevance: .trainings, paged: true)) { entry in
            MyEventsView(entry: entry).tkBackground()
        }
        .configurationDisplayName("My Trainings")
        .description("My upcoming trainings for the next 14 days.")
        .supportedFamilies([.systemMedium, .systemLarge])
    }
}

struct MyEventsView: View {
    let entry: SnapshotEntry
    @Environment(\.widgetFamily) private var family
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let s = entry.snapshot
        let accent = Accent(snapshot: s, scheme: scheme)
        let nowMs = Int64(entry.date.timeIntervalSince1970 * 1000)
        let events = s.events
            .map { e -> WidgetSnapshot.Event in var c = e; c.slotsEpochMs = e.slotsEpochMs.filter { $0 >= nowMs }; return c }
            .filter { !$0.slotsEpochMs.isEmpty }
            .sorted { $0.slotsEpochMs[0] < $1.slotsEpochMs[0] }
        let pageSize = family == .systemLarge ? 5 : 2
        // Trainings can have dropped off since the user paged, so stay on an existing page.
        let page = min(entry.firstRow, max(0, events.count - 1)) / pageSize
        VStack(alignment: .leading, spacing: 8) {
            WidgetHeader(title: s.strings.myTrainings) {
                if s.loggedIn && events.count > pageSize {
                    Pager(page: page, pageCount: (events.count + pageSize - 1) / pageSize, pageSize: pageSize,
                          family: family.rawValue, strings: s.strings)
                }
            }
            if !s.loggedIn {
                EmptyMessage(text: s.strings.notLoggedIn)
            } else if events.isEmpty {
                EmptyMessage(text: s.strings.noUpcomingEvents)
            } else {
                VStack(alignment: .leading, spacing: 6) {
                    ForEach(events.dropFirst(page * pageSize).prefix(pageSize), id: \.self) { event in
                        EventRow(event: event, barColor: event.colorRgb == nil ? neutralBar : accent.event(event.colorRgb),
                                 maxSlots: family == .systemLarge ? 3 : 2)
                    }
                }
                Spacer(minLength: 0)
            }
        }
        .widgetURL(deepLink("calendar"))
    }
}

/// "‹ 1/3 ›" in the header of My Trainings.
private struct Pager: View {
    let page: Int
    let pageCount: Int
    let pageSize: Int
    let family: Int
    let strings: WidgetSnapshot.Strings

    var body: some View {
        HStack(spacing: 0) {
            arrow("chevron.left", to: page - 1, label: strings.previousTrainings ?? "")
            Text(verbatim: "\(page + 1)/\(pageCount)")
                .font(.caption2.weight(.medium).monospacedDigit())
                .foregroundStyle(.secondary)
            arrow("chevron.right", to: page + 1, label: strings.nextTrainings ?? "")
        }
    }

    private func arrow(_ symbol: String, to target: Int, label: String) -> some View {
        let enabled = (0..<pageCount).contains(target)
        return Button(intent: PageTrainingsIntent(start: target * pageSize, family: family)) {
            Image(systemName: symbol)
                .font(.system(size: 12, weight: .semibold))
                .foregroundStyle(enabled ? Color.primary : Color.secondary.opacity(0.4))
                .frame(width: 44, height: 30)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
        .accessibilityLabel(label)
    }
}

private struct EventRow: View {
    let event: WidgetSnapshot.Event
    let barColor: Color
    let maxSlots: Int

    var body: some View {
        HStack(alignment: .top, spacing: 10) {
            AccentBar(color: barColor)
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 6) {
                    Text(event.title).font(.footnote.weight(.medium)).lineLimit(1).layoutPriority(1)
                    if let location = event.location {
                        Pill(text: location, systemImage: "mappin.and.ellipse")
                    }
                }
                HStack(spacing: 4) {
                    ForEach(event.slotsEpochMs.prefix(maxSlots), id: \.self) { ms in
                        Pill(text: slotLabel(Date(epochMs: ms)), systemImage: "clock")
                    }
                    if event.slotsEpochMs.count > maxSlots {
                        Pill(text: "+\(event.slotsEpochMs.count - maxSlots)")
                    }
                }
            }
        }
        .fixedSize(horizontal: false, vertical: true)
    }
}

// MARK: - Nearest event

struct NearestEventWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "MyNearestEventWidget", provider: SnapshotProvider(relevance: .trainings)) { entry in
            NearestEventView(entry: entry).tkBackground()
        }
        .configurationDisplayName("My Next Training")
        .description("The next day with my trainings, with a countdown.")
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}

struct NearestEventView: View {
    let entry: SnapshotEntry
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let s = entry.snapshot
        let accent = Accent(snapshot: s, scheme: scheme)
        let nearest = s.nearest.flatMap { n -> WidgetSnapshot.Nearest? in
            // A snapshot from an earlier day can point at a day that is already over.
            guard let day = parseDate(n.date) else { return nil }
            return Calendar.current.startOfDay(for: day) >= Calendar.current.startOfDay(for: entry.date) ? n : nil
        }
        HStack(spacing: 12) {
            AccentBar(color: nearest.map { $0.colorRgb == nil ? neutralBar : accent.event($0.colorRgb) } ?? neutralBar)
            VStack(alignment: .leading, spacing: 4) {
                WidgetHeader(title: s.strings.myNearestEvent)
                if !s.loggedIn {
                    EmptyMessage(text: s.strings.notLoggedIn)
                } else if let n = nearest, let day = parseDate(n.date) {
                    Text(n.title).font(.subheadline.weight(.medium)).lineLimit(2).minimumScaleFactor(0.85).fixedSize(horizontal: false, vertical: true)
                    HStack(spacing: 4) {
                        DayCounter(days: daysFrom(entry.date, to: day), strings: s.strings, accent: accent.color)
                        if !CountdownState.disabled,
                           let training = (s.countdowns ?? []).first(where: { $0.start > entry.date }),
                           training.canStart(at: entry.date) {
                            Spacer(minLength: 0)
                            CountdownButton(training: training, strings: s.strings, accent: accent.color)
                        }
                    }
                    let meta = [n.firstSlotEpochMs.map { timeLabel(Date(epochMs: $0)) }, n.location].compactMap { $0 }.joined(separator: " · ")
                    if !meta.isEmpty { Pill(text: meta) }
                    Spacer(minLength: 0)
                } else {
                    EmptyMessage(text: s.strings.noNearestEvent)
                }
            }
        }
        .widgetURL(deepLink(nearest?.route ?? "calendar"))
    }
}

/// Starts or ends the live countdown to [training]: icon only in the small widget, with the time in the medium one.
private struct CountdownButton: View {
    let training: TrainingCountdown
    let strings: WidgetSnapshot.Strings
    let accent: Color
    @Environment(\.widgetFamily) private var family

    var body: some View {
        let running = CountdownState.started.contains(training.key)
        let label = (running ? strings.stopCountdown : strings.startCountdown) ?? ""
        let time = timeLabel(training.start)
        Button(intent: SetTrainingCountdownIntent(key: training.key, on: !running)) {
            HStack(spacing: 4) {
                Image(systemName: running ? "stop.fill" : "timer").font(.system(size: 14, weight: .semibold))
                if family != .systemSmall {
                    Text(verbatim: running ? label : "\(label) \(time)").font(.caption.weight(.semibold)).lineLimit(1)
                }
            }
            .foregroundStyle(accent)
            .padding(.horizontal, family == .systemSmall ? 0 : 12)
            .frame(minWidth: 36, minHeight: 32)
            .background(accent.opacity(0.15), in: Capsule())
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel("\(label), \(training.title), \(time)")
    }
}

// MARK: - Birthdays

struct BirthdaysWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "BirthdaysWidget", provider: SnapshotProvider(relevance: .birthdays)) { entry in
            BirthdaysView(entry: entry).tkBackground()
        }
        .configurationDisplayName("Birthdays")
        .description("Club members' birthdays in the next 30 days.")
        .supportedFamilies([.systemMedium, .systemLarge])
    }
}

struct BirthdaysView: View {
    let entry: SnapshotEntry
    @Environment(\.widgetFamily) private var family
    @Environment(\.colorScheme) private var scheme

    private func label(_ days: Int, _ age: Int, _ s: WidgetSnapshot.Strings) -> String {
        let prefix: String
        switch days {
        case 0: prefix = s.today
        case 1: prefix = s.tomorrow
        default: prefix = s.inXDays.replacingOccurrences(of: "%d", with: "\(days)")
        }
        return "\(prefix) · \(s.turns) \(age)"
    }

    var body: some View {
        let s = entry.snapshot
        let accent = Accent(snapshot: s, scheme: scheme)
        let today = Calendar.current.startOfDay(for: entry.date)
        let upcoming = s.birthdays.compactMap { b -> (WidgetSnapshot.Birthday, Int)? in
            guard let d = parseDate(b.nextBirthday), Calendar.current.startOfDay(for: d) >= today else { return nil }
            return (b, daysFrom(entry.date, to: d))
        }
        VStack(alignment: .leading, spacing: 8) {
            WidgetHeader(title: s.strings.birthdays)
            if !s.loggedIn {
                EmptyMessage(text: s.strings.notLoggedIn)
            } else if upcoming.isEmpty {
                EmptyMessage(text: s.strings.noUpcomingBirthdays)
            } else {
                VStack(alignment: .leading, spacing: 6) {
                    ForEach(upcoming.prefix(family == .systemLarge ? 7 : 3), id: \.0) { b, days in
                        HStack(alignment: .top, spacing: 10) {
                            AccentBar(color: accent.event(b.colorRgb))
                            VStack(alignment: .leading, spacing: 4) {
                                Text(b.name)
                                    .font(.footnote.weight(.medium))
                                    .foregroundStyle(days == 0 ? accent.color : .primary)
                                    .lineLimit(1)
                                Pill(text: label(days, b.age, s.strings))
                            }
                        }
                        .fixedSize(horizontal: false, vertical: true)
                    }
                }
                Spacer(minLength: 0)
            }
        }
        .widgetURL(deepLink("people"))
    }
}

// MARK: - Next competition

struct NextCompetitionWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "NextCompetitionWidget", provider: SnapshotProvider(relevance: .competition)) { entry in
            NextCompetitionView(entry: entry).tkBackground()
        }
        .configurationDisplayName("Nearest Competition")
        .description("The club's nearest competition, with a countdown.")
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}

struct NextCompetitionView: View {
    let entry: SnapshotEntry
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let s = entry.snapshot
        let accent = Accent(snapshot: s, scheme: scheme)
        let competition = s.competition.flatMap { c -> (WidgetSnapshot.Competition, Date)? in
            guard let d = parseDate(c.date), Calendar.current.startOfDay(for: d) >= Calendar.current.startOfDay(for: entry.date) else { return nil }
            return (c, d)
        }
        HStack(spacing: 12) {
            AccentBar(color: accent.color)
            VStack(alignment: .leading, spacing: 4) {
                WidgetHeader(title: s.strings.nearestCompetition)
                if !s.loggedIn {
                    EmptyMessage(text: s.strings.notLoggedIn)
                } else if let (c, date) = competition {
                    Text(c.name).font(.subheadline.weight(.medium)).lineLimit(2).minimumScaleFactor(0.85).fixedSize(horizontal: false, vertical: true)
                    DayCounter(days: daysFrom(entry.date, to: date), strings: s.strings, accent: accent.color)
                    if let meta = c.meta { Pill(text: meta) }
                    Spacer(minLength: 0)
                } else {
                    EmptyMessage(text: s.strings.noUpcomingCompetition)
                }
            }
        }
        .widgetURL(deepLink("organization/csts"))
    }
}
