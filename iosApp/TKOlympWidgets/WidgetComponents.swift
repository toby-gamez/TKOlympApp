import SwiftUI
import WidgetKit

/// Same building blocks as the Android Glance widgets: caption header with the club mark, a 6pt accent
/// bar, small rounded "pills" for time/place, and a centred empty message.

struct Accent {
    let snapshot: WidgetSnapshot
    let scheme: ColorScheme

    /// Club accent (primary) for the current appearance; falls back to the built-in TK Olymp red.
    var color: Color {
        if scheme == .dark { return Color(hex: snapshot.accentDark) ?? Color(hex: "#FFB3BA")! }
        return Color(hex: snapshot.accentLight) ?? Color(hex: "#EE1733")!
    }

    /// Cohort/event colour, else the club accent.
    func event(_ hex: String?) -> Color { Color(hex: hex) ?? color }
}

let neutralBar = Color.secondary.opacity(0.25)
let pillFill = Color.primary.opacity(0.07)

/// [trailing] sits between the title and the club mark.
struct WidgetHeader<Trailing: View>: View {
    let title: String
    @ViewBuilder var trailing: Trailing
    var body: some View {
        HStack(alignment: .center, spacing: 6) {
            Text(title)
                .font(.caption2.weight(.medium))
                .foregroundStyle(.secondary)
                .lineLimit(1)
                .minimumScaleFactor(0.8)
            Spacer(minLength: 0)
            trailing
            Image("WidgetLogo")
                .resizable()
                .renderingMode(.template)
                .scaledToFit()
                .frame(width: 18, height: 18)
                .foregroundStyle(.secondary)
                .accessibilityHidden(true)
        }
    }
}

extension WidgetHeader where Trailing == EmptyView {
    init(title: String) { self.init(title: title) { EmptyView() } }
}

struct AccentBar: View {
    let color: Color
    var body: some View {
        RoundedRectangle(cornerRadius: 3, style: .continuous)
            .fill(color)
            .frame(width: 6)
            .widgetAccentable()
    }
}

struct Pill: View {
    let text: String
    var systemImage: String? = nil
    var body: some View {
        HStack(spacing: 3) {
            if let systemImage {
                Image(systemName: systemImage).font(.system(size: 9)).foregroundStyle(.secondary)
            }
            Text(text).font(.caption2).lineLimit(1)
        }
        .padding(.horizontal, 6)
        .padding(.vertical, 3)
        .background(pillFill, in: RoundedRectangle(cornerRadius: 8, style: .continuous))
    }
}

struct EmptyMessage: View {
    let text: String
    var body: some View {
        Text(text)
            .font(.caption)
            .foregroundStyle(.secondary)
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

/// Big day counter used by the nearest-event and competition widgets ("3 days away" / "Today").
struct DayCounter: View {
    let days: Int
    let strings: WidgetSnapshot.Strings
    let accent: Color
    var body: some View {
        if days == 0 {
            Text(strings.today)
                .font(.title2.weight(.bold))
                .foregroundStyle(accent)
                .widgetAccentable()
        } else {
            HStack(alignment: .lastTextBaseline, spacing: 4) {
                Text("\(days)")
                    .font(.title.weight(.bold))
                    .foregroundStyle(accent)
                    .widgetAccentable()
                Text(days == 1 ? strings.dayAway : strings.daysAway)
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }
        }
    }
}

extension Date {
    init(epochMs: Int64) { self.init(timeIntervalSince1970: TimeInterval(epochMs) / 1000) }
}

/// "dd.MM HH:mm", same as Android `formatWidgetTime`.
func slotLabel(_ date: Date) -> String {
    let f = DateFormatter()
    f.dateFormat = "dd.MM HH:mm"
    return f.string(from: date)
}

func timeLabel(_ date: Date) -> String {
    let f = DateFormatter()
    f.dateFormat = "HH:mm"
    return f.string(from: date)
}
