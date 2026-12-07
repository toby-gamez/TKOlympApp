import AppIntents
import SwiftUI
import WidgetKit

// Control Center, Lock Screen and Action button controls (iOS 18+).
// The intents live in iosApp/Shared/OpenRouteIntents.swift (built into the app and this extension).

struct CalendarControl: ControlWidget {
    var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: "com.tkolymp.control.calendar") {
            ControlWidgetButton(action: OpenCalendarIntent()) {
                Label("Calendar", systemImage: "calendar")
            }
        }
        .displayName("Calendar")
        .description("Opens the calendar.")
    }
}

struct AddSelfTrainingControl: ControlWidget {
    var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: "com.tkolymp.control.newTraining") {
            ControlWidgetButton(action: AddSelfTrainingIntent()) {
                Label("New Training", systemImage: "figure.dance")
            }
        }
        .displayName("New Training")
        .description("Adds a self-training.")
    }
}
