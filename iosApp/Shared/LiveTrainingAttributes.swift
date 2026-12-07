import ActivityKit
import Foundation

// The live training status (Lock Screen + Dynamic Island). Compiled into the app, which starts and ends the
// activities (iosApp/LiveTrainingActivities.swift), and into the widget extension, which draws them
// (TKOlympWidgets/LiveTrainingActivity.swift).

struct LiveTrainingAttributes: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        var title: String
        var location: String?
        var trainer: String?
        /** Beginning of the countdown, 5 minutes before the start. */
        var showAt: Date
        var start: Date
        /** "Starts at 17:00" in the app's language. */
        var status: String
    }

    var instanceId: Int64
    var eventId: Int64
}
