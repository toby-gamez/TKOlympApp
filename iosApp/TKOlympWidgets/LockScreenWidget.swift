import SwiftUI
import WidgetKit

// MARK: - Lock Screen: next training

/// Lock Screen (accessory) widget: my next training slot, e.g. "17:00 Latina · sál 2" under the clock.
/// Reads the same snapshot as the Home Screen widgets; `snapshotTimeline` already has an entry at every
/// slot start, so a training drops off as soon as it begins.
struct LockScreenNextTrainingWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "LockScreenNextTrainingWidget", provider: SnapshotProvider(relevance: .trainings)) { entry in
            LockScreenNextTrainingView(entry: entry)
                .containerBackground(.clear, for: .widget)
        }
        .configurationDisplayName("Next Training")
        .description("My next training on the Lock Screen.")
        .supportedFamilies([.accessoryInline, .accessoryRectangular, .accessoryCircular])
    }
}

/// One upcoming slot of one of my trainings.
struct NextSlot {
    let title: String
    let location: String?
    let start: Date
    let route: String
}

/// Earliest slot at or after [now] across all my trainings in the snapshot.
func nextSlot(in snapshot: WidgetSnapshot, now: Date) -> NextSlot? {
    let nowMs = Int64(now.timeIntervalSince1970 * 1000)
    var best: (WidgetSnapshot.Event, Int64)?
    for event in snapshot.events {
        guard let ms = event.slotsEpochMs.filter({ $0 >= nowMs }).min() else { continue }
        if best == nil || ms < best!.1 { best = (event, ms) }
    }
    guard let (event, ms) = best else { return nil }
    return NextSlot(title: event.title, location: event.location, start: Date(epochMs: ms), route: event.route)
}

/// "Dnes" / "Zítra" / "12.12", in the app's language for the first two.
func dayLabel(_ date: Date, now: Date, strings: WidgetSnapshot.Strings) -> String {
    switch daysFrom(now, to: date) {
    case 0: return strings.today
    case 1: return strings.tomorrow
    default:
        let f = DateFormatter()
        f.dateFormat = "dd.MM"
        return f.string(from: date)
    }
}

struct LockScreenNextTrainingView: View {
    let entry: SnapshotEntry
    @Environment(\.widgetFamily) private var family

    var body: some View {
        let s = entry.snapshot
        let slot = s.loggedIn ? nextSlot(in: s, now: entry.date) : nil
        content(s, slot)
            .widgetURL(deepLink(slot?.route ?? "calendar"))
    }

    /// Short text when there is nothing to show; the snapshot's "no events" string can be empty.
    private func emptyText(_ s: WidgetSnapshot) -> String {
        if !s.loggedIn { return s.strings.notLoggedIn }
        return s.strings.noUpcomingEvents.isEmpty ? "—" : s.strings.noUpcomingEvents
    }

    @ViewBuilder
    private func content(_ s: WidgetSnapshot, _ slot: NextSlot?) -> some View {
        switch family {
        case .accessoryInline:
            inline(s, slot)
        case .accessoryCircular:
            circular(s, slot)
        default:
            rectangular(s, slot)
        }
    }

    // "17:00 Latina · sál 2" today, "Zítra 17:00 Latina" later.
    @ViewBuilder
    private func inline(_ s: WidgetSnapshot, _ slot: NextSlot?) -> some View {
        if let slot {
            let days = daysFrom(entry.date, to: slot.start)
            let time = timeLabel(slot.start)
            let when = days == 0 ? time : "\(dayLabel(slot.start, now: entry.date, strings: s.strings)) \(time)"
            let place = days == 0 ? slot.location.map { " · \($0)" } ?? "" : ""
            Label("\(when) \(slot.title)\(place)", systemImage: "figure.dance")
        } else {
            Label(emptyText(s), systemImage: "figure.dance")
        }
    }

    private func rectangular(_ s: WidgetSnapshot, _ slot: NextSlot?) -> some View {
        VStack(alignment: .leading, spacing: 1) {
            if let slot {
                Text(verbatim: "\(dayLabel(slot.start, now: entry.date, strings: s.strings)) · \(timeLabel(slot.start))")
                    .font(.headline)
                    .widgetAccentable()
                    .lineLimit(1)
                Text(slot.title)
                    .font(.subheadline)
                    .lineLimit(slot.location == nil ? 2 : 1)
                if let location = slot.location {
                    Label(location, systemImage: "mappin.and.ellipse")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }
            } else {
                Text(s.strings.myNearestEvent)
                    .font(.headline)
                    .widgetAccentable()
                    .lineLimit(1)
                Text(emptyText(s))
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .lineLimit(2)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .combine)
    }

    private func circular(_ s: WidgetSnapshot, _ slot: NextSlot?) -> some View {
        ZStack {
            AccessoryWidgetBackground()
            if let slot {
                VStack(spacing: 0) {
                    Text(dayLabel(slot.start, now: entry.date, strings: s.strings))
                        .font(.system(size: 10, weight: .medium))
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                    Text(timeLabel(slot.start))
                        .font(.system(size: 15, weight: .semibold))
                        .widgetAccentable()
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                }
                .padding(.horizontal, 4)
            } else {
                Image("WidgetLogo")
                    .resizable()
                    .renderingMode(.template)
                    .scaledToFit()
                    .padding(12)
                    .accessibilityLabel(emptyText(s))
            }
        }
        .accessibilityElement(children: .combine)
    }
}

// MARK: - Previews

private extension WidgetSnapshot {
    static var lockScreenPreview: WidgetSnapshot {
        var s = WidgetSnapshot.placeholder
        s.loggedIn = true
        let start = Calendar.current.date(bySettingHour: 17, minute: 0, second: 0, of: Date().addingTimeInterval(3600 * 24))!
        s.events = [
            Event(title: "Latina", colorRgb: nil, location: "Sál 2",
                  slotsEpochMs: [Int64(start.timeIntervalSince1970 * 1000)], route: "calendar"),
        ]
        return s
    }
}

#Preview("Rectangular", as: .accessoryRectangular) {
    LockScreenNextTrainingWidget()
} timeline: {
    SnapshotEntry(date: Date(), snapshot: .lockScreenPreview)
    SnapshotEntry(date: Date(), snapshot: .placeholder)
}

#Preview("Inline", as: .accessoryInline) {
    LockScreenNextTrainingWidget()
} timeline: {
    SnapshotEntry(date: Date(), snapshot: .lockScreenPreview)
}

#Preview("Circular", as: .accessoryCircular) {
    LockScreenNextTrainingWidget()
} timeline: {
    SnapshotEntry(date: Date(), snapshot: .lockScreenPreview)
    SnapshotEntry(date: Date(), snapshot: .placeholder)
}
