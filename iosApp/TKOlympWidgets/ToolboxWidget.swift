import AppIntents
import SwiftUI
import WidgetKit

/// Shortcuts into the app; the same items, defaults and limits as Android `ToolboxWidgetConfig`.
enum ToolboxItem: String, AppEnum, CaseIterable {
    case overview = "OVERVIEW"
    case calendar = "CALENDAR"
    case board = "BOARD"
    case events = "EVENTS"
    case competitions = "COMPETITIONS"
    case profile = "PROFILE"

    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Shortcut"
    static let caseDisplayRepresentations: [ToolboxItem: DisplayRepresentation] = [
        .overview: "Overview",
        .calendar: "Calendar",
        .board: "Board",
        .events: "Events",
        .competitions: "Competitions",
        .profile: "Profile",
    ]

    static let defaults: [ToolboxItem] = [.calendar, .board, .events, .competitions]
    static let maxItems = 5

    var symbol: String {
        switch self {
        case .overview: "house"
        case .calendar: "calendar"
        case .board: "megaphone"
        case .events: "list.bullet.rectangle"
        case .competitions: "trophy"
        case .profile: "person.crop.circle"
        }
    }

    /// Fallback when the snapshot (written by the app) doesn't have the item.
    var route: String {
        switch self {
        case .overview: "overview"
        case .calendar: "calendar"
        case .board: "board"
        case .events: "events"
        case .competitions: "organization/csts"
        case .profile: "other"
        }
    }
}

struct ToolboxConfigIntent: WidgetConfigurationIntent {
    static let title: LocalizedStringResource = "Configure Toolbox"
    static let description = IntentDescription("Choose up to 5 shortcuts.")

    @Parameter(title: "Shortcuts")
    var items: [ToolboxItem]?

    @Parameter(title: "Show labels", default: true)
    var showLabels: Bool

    init() {}
}

struct ToolboxEntry: TimelineEntry {
    let date: Date
    let snapshot: WidgetSnapshot
    let config: ToolboxConfigIntent
}

struct ToolboxProvider: AppIntentTimelineProvider {
    func placeholder(in context: Context) -> ToolboxEntry {
        ToolboxEntry(date: Date(), snapshot: .placeholder, config: ToolboxConfigIntent())
    }
    func snapshot(for configuration: ToolboxConfigIntent, in context: Context) async -> ToolboxEntry {
        ToolboxEntry(date: Date(), snapshot: WidgetSnapshot.load() ?? .placeholder, config: configuration)
    }
    func timeline(for configuration: ToolboxConfigIntent, in context: Context) async -> Timeline<ToolboxEntry> {
        // Static shortcuts: only labels change, and those change when the app writes a snapshot (reload).
        Timeline(entries: [ToolboxEntry(date: Date(), snapshot: WidgetSnapshot.load() ?? .placeholder, config: configuration)], policy: .never)
    }
}

struct ToolboxWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(kind: "ToolboxWidget", intent: ToolboxConfigIntent.self, provider: ToolboxProvider()) { entry in
            ToolboxView(entry: entry).containerBackground(Color(.systemBackground), for: .widget)
        }
        .configurationDisplayName("Toolbox")
        .description("Shortcuts to parts of the app.")
        .supportedFamilies([.systemMedium])
    }
}

struct ToolboxView: View {
    let entry: ToolboxEntry

    var body: some View {
        var seen = Set<ToolboxItem>()
        let chosen = (entry.config.items ?? []).filter { seen.insert($0).inserted }.prefix(ToolboxItem.maxItems)
        let items = chosen.isEmpty ? ToolboxItem.defaults : Array(chosen)
        let byId = Dictionary(entry.snapshot.toolbox.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })
        HStack(spacing: 0) {
            ForEach(items, id: \.self) { item in
                let info = byId[item.rawValue]
                let label = info?.label ?? String(localized: ToolboxItem.caseDisplayRepresentations[item]!.title)
                Link(destination: deepLink(info?.route ?? item.route)) {
                    VStack(spacing: 4) {
                        Image(systemName: item.symbol)
                            .font(.system(size: 24))
                            .foregroundStyle(.primary)
                            .widgetAccentable()
                        if entry.config.showLabels {
                            Text(label)
                                .font(.system(size: 10, weight: .medium))
                                .foregroundStyle(.secondary)
                                .lineLimit(1)
                                .minimumScaleFactor(0.8)
                        }
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .contentShape(Rectangle())
                }
                .accessibilityLabel(label)
            }
        }
    }
}
