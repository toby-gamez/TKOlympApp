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

struct BoardControl: ControlWidget {
    var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: "com.tkolymp.control.board") {
            ControlWidgetButton(action: OpenBoardIntent()) {
                Label("Board", systemImage: "megaphone")
            }
        }
        .displayName("Board")
        .description("Opens the board.")
    }
}

struct PaymentsControl: ControlWidget {
    var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: "com.tkolymp.control.payments") {
            ControlWidgetButton(action: OpenPaymentsIntent()) {
                Label("Payments", systemImage: "creditcard")
            }
        }
        .displayName("Payments")
        .description("Opens payments.")
    }
}

struct CstsIdControl: ControlWidget {
    var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: "com.tkolymp.control.cstsId") {
            ControlWidgetButton(action: OpenCstsIdIntent()) {
                Label("ČSTS ID", systemImage: "barcode")
            }
        }
        .displayName("ČSTS ID")
        .description("Shows my ČSTS ID barcode.")
    }
}
