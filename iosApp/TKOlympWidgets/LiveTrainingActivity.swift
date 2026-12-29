import ActivityKit
import SwiftUI
import WidgetKit

/// The live training status: a countdown to the start of the user's next training, from 5 minutes before it or
/// from when the user started it in the My Next Training widget.
/// The app starts and ends it (iosApp/LiveTrainingActivities.swift); this only draws it.
struct LiveTrainingActivityWidget: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: LiveTrainingAttributes.self) { context in
            LiveTrainingLockScreenView(state: context.state, isStale: context.isStale)
                .widgetURL(eventLink(context.attributes))
        } dynamicIsland: { context in
            let state = context.state
            let accent = liveAccent()
            return DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    Image("WidgetLogo")
                        .resizable()
                        .renderingMode(.template)
                        .scaledToFit()
                        .frame(width: 24, height: 24)
                        .foregroundStyle(accent)
                        .accessibilityHidden(true)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    Countdown(state: state, isStale: context.isStale)
                        .font(.title3.weight(.semibold))
                        .foregroundStyle(accent)
                }
                DynamicIslandExpandedRegion(.center) {
                    Text(state.title).font(.headline).lineLimit(1)
                }
                DynamicIslandExpandedRegion(.bottom) {
                    VStack(alignment: .leading, spacing: 6) {
                        Details(state: state)
                        CountdownBar(state: state, isStale: context.isStale, tint: accent)
                    }
                }
            } compactLeading: {
                Image(systemName: "figure.dance").foregroundStyle(accent)
            } compactTrailing: {
                Countdown(state: state, isStale: context.isStale)
                    // Started by hand it can count hours (h:mm:ss).
                    .frame(maxWidth: state.start.timeIntervalSince(state.showAt) >= 60 * 60 ? 62 : 44)
                    .foregroundStyle(accent)
            } minimal: {
                ProgressView(timerInterval: state.showAt...state.start, countsDown: false) {
                    EmptyView()
                } currentValueLabel: {
                    Image(systemName: "figure.dance")
                }
                .progressViewStyle(.circular)
                .tint(accent)
            }
            .widgetURL(eventLink(context.attributes))
            .keylineTint(accent)
        }
    }
}

private func eventLink(_ attributes: LiveTrainingAttributes) -> URL { deepLink("event/\(attributes.eventId)?tab=0") }

/// Club accent from the widget snapshot the app writes; the TK Olymp red without one.
private func liveAccent(_ scheme: ColorScheme = .dark) -> Color {
    Accent(snapshot: WidgetSnapshot.load() ?? .placeholder, scheme: scheme).color
}

private struct LiveTrainingLockScreenView: View {
    let state: LiveTrainingAttributes.ContentState
    let isStale: Bool
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let accent = liveAccent(scheme)
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .top, spacing: 10) {
                AccentBar(color: accent)
                VStack(alignment: .leading, spacing: 4) {
                    Text(state.title).font(.headline).lineLimit(1)
                    Details(state: state)
                }
                Spacer(minLength: 8)
                Countdown(state: state, isStale: isStale)
                    .font(.title2.weight(.semibold))
                    .foregroundStyle(accent)
                    // A timer text takes all the width it is offered and would cut off the details.
                    .frame(maxWidth: 104, alignment: .trailing)
            }
            .fixedSize(horizontal: false, vertical: true)
            CountdownBar(state: state, isStale: isStale, tint: accent)
        }
        .padding(16)
    }
}

/// "Starts at 17:00", hall and trainer, as on Android.
private struct Details: View {
    let state: LiveTrainingAttributes.ContentState
    var body: some View {
        HStack(spacing: 4) {
            Pill(text: state.status, systemImage: "clock")
            if let location = state.location { Pill(text: location, systemImage: "mappin.and.ellipse") }
            if let trainer = state.trainer { Pill(text: trainer, systemImage: "person") }
        }
    }
}

/// Minutes and seconds to the start; drawn by the system, so it runs without the app.
private struct Countdown: View {
    let state: LiveTrainingAttributes.ContentState
    let isStale: Bool
    var body: some View {
        if isStale || state.start <= Date() {
            Text("0:00").monospacedDigit()
        } else {
            Text(timerInterval: Date()...state.start, countsDown: true)
                .monospacedDigit()
                .multilineTextAlignment(.trailing)
        }
    }
}

/// Fills up from the moment it appeared; full exactly at the start.
private struct CountdownBar: View {
    let state: LiveTrainingAttributes.ContentState
    let isStale: Bool
    let tint: Color
    var body: some View {
        Group {
            if isStale || state.start <= Date() {
                ProgressView(value: 1)
            } else {
                ProgressView(timerInterval: state.showAt...state.start, countsDown: false) {
                    EmptyView()
                } currentValueLabel: {
                    EmptyView()
                }
            }
        }
        .progressViewStyle(.linear)
        .tint(tint)
        .labelsHidden()
    }
}
