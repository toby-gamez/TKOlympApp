import ActivityKit
import Foundation
import WidgetKit

/// Mirror of `LiveActivityBridge.Plan` in shared/src/iosMain. Keep the field names in sync.
struct LiveTrainingPlan: Decodable {
    struct Training: Decodable {
        let instanceId: Int64
        let eventId: Int64
        let title: String
        let location: String?
        let trainer: String?
        let showAtEpochMs: Int64
        let startEpochMs: Int64
        let status: String

        var showAt: Date { Date(timeIntervalSince1970: TimeInterval(showAtEpochMs) / 1000) }
        var start: Date { Date(timeIntervalSince1970: TimeInterval(startEpochMs) / 1000) }
        var state: LiveTrainingAttributes.ContentState {
            .init(title: title, location: location, trainer: trainer, showAt: showAt, start: start, status: status)
        }
        /** Identifies one planned appearance: a training moved to another time counts as a new one. */
        var key: String { "\(instanceId)@\(startEpochMs)" }
    }

    let trainings: [Training]
}

/// Makes the Live Activities match the plan the shared code sends (LiveActivities.sync).
///
/// Same behaviour as the Android notification: visible from 5 minutes before the start as a countdown, gone
/// at the start. iOS 26+ schedules the appearance ahead (Activity.request(start:)); older systems can only
/// start one while the app is open inside those 5 minutes. Without the app running nothing can end an
/// activity, so it goes stale at the start (drawn as finished) and is ended the next time the app is active.
///
/// The My Next Training widget can also start one by hand, hours ahead and even when the automatic status is
/// switched off. Those are tracked in `CountdownState.started` and follow the widget snapshot, not the plan.
@MainActor
enum LiveTrainingActivities {
    /// Scheduled (pending) activities kept ahead. The system caps how many an app may hold.
    private static let maxAhead = 3
    /// Appearances already requested. One the user swiped away is not brought back, as on Android.
    private static let requestedKey = "liveTraining.requested"
    private static var latest: [LiveTrainingPlan.Training]?
    private static var running = false

    static func sync(json: String) {
        guard let data = json.data(using: .utf8),
              let plan = try? JSONDecoder().decode(LiveTrainingPlan.self, from: data) else { return }
        latest = plan.trainings
        guard !running else { return }
        running = true
        Task {
            // Collapses calls that arrive while one is applied; the last plan wins.
            while let next = latest {
                latest = nil
                await apply(next)
            }
            running = false
        }
    }

    private static func key(of activity: Activity<LiveTrainingAttributes>) -> String {
        "\(activity.attributes.instanceId)@\(Int64((activity.content.state.start.timeIntervalSince1970 * 1000).rounded()))"
    }

    /// On screen now, as opposed to scheduled for later, ended or swiped away.
    private static func isShown(_ activity: Activity<LiveTrainingAttributes>) -> Bool {
        activity.activityState == .active || activity.activityState == .stale
    }

    // MARK: Started from the widget

    /// The widget's button (SetTrainingCountdownIntent).
    static func setManual(key: String, on: Bool) async {
        let existing = Activity<LiveTrainingAttributes>.activities.filter { Self.key(of: $0) == key }
        var requested = Set(UserDefaults.standard.stringArray(forKey: requestedKey) ?? [])
        if on {
            CountdownState.disabled = !ActivityAuthorizationInfo().areActivitiesEnabled
            if let training = TrainingCountdown.load().first(where: { $0.key == key }), training.canStart(at: Date()) {
                do {
                    if !existing.contains(where: isShown) {
                        let state = LiveTrainingAttributes.ContentState(
                            title: training.title, location: training.location, trainer: training.trainer,
                            showAt: Date(), start: training.start, status: training.status
                        )
                        _ = try Activity.request(
                            attributes: LiveTrainingAttributes(instanceId: training.instanceId, eventId: training.eventId),
                            content: ActivityContent(state: state, staleDate: training.start)
                        )
                        // The one scheduled for 5 minutes before the start would be a second copy.
                        for activity in existing { await activity.end(nil, dismissalPolicy: .immediate) }
                    }
                    CountdownState.started.insert(key)
                    requested.insert(key)
                } catch {
                    print("LiveTrainingActivities: manual request failed: \(error)")
                }
            }
        } else {
            for activity in existing { await activity.end(nil, dismissalPolicy: .immediate) }
            CountdownState.started.remove(key)
            // Stopped early: the automatic status may still appear 5 minutes before the start.
            if let start = existing.first?.content.state.start, start.timeIntervalSinceNow > 5 * 60 {
                requested.remove(key)
            }
        }
        UserDefaults.standard.set(Array(requested), forKey: requestedKey)
        WidgetCenter.shared.reloadTimelines(ofKind: "MyNearestEventWidget")
    }

    /// Ends hand-started countdowns whose training is over, cancelled, moved or belongs to a logged-out account,
    /// and forgets those the user swiped away. Runs when the app becomes active and after a new widget snapshot.
    static func reconcileManual() async {
        let now = Date()
        let disabled = !ActivityAuthorizationInfo().areActivitiesEnabled
        let before = CountdownState.started
        var kept = Set<String>()
        if !before.isEmpty {
            let valid = Set(TrainingCountdown.load().filter { $0.start > now }.map(\.key))
            for activity in Activity<LiveTrainingAttributes>.activities {
                let key = key(of: activity)
                guard before.contains(key) else { continue }
                if valid.contains(key), isShown(activity) {
                    kept.insert(key)
                } else {
                    await activity.end(nil, dismissalPolicy: .immediate)
                }
            }
        }
        guard kept != before || disabled != CountdownState.disabled else { return }
        // Only what was checked: the button may have started another one meanwhile.
        CountdownState.started.subtract(before.subtracting(kept))
        CountdownState.disabled = disabled
        WidgetCenter.shared.reloadTimelines(ofKind: "MyNearestEventWidget")
    }

    // MARK: Planned by the shared code

    private static func apply(_ trainings: [LiveTrainingPlan.Training]) async {
        let now = Date()
        let wanted = Dictionary(trainings.filter { $0.start > now }.map { ($0.key, $0) }, uniquingKeysWith: { a, _ in a })

        var present = Set<String>()
        for activity in Activity<LiveTrainingAttributes>.activities {
            let key = key(of: activity)
            if activity.content.state.start > now, CountdownState.started.contains(key), isShown(activity),
               !present.contains(key) {
                present.insert(key)
                continue
            }
            guard let training = wanted[key], !present.contains(key) else {
                await activity.end(nil, dismissalPolicy: .immediate)
                continue
            }
            present.insert(key)
            if activity.activityState != .ended, activity.activityState != .dismissed,
               activity.content.state != training.state {
                await activity.update(ActivityContent(state: training.state, staleDate: training.start))
            }
        }

        let defaults = UserDefaults.standard
        var requested = Set(defaults.stringArray(forKey: requestedKey) ?? []).intersection(wanted.keys)
        defer { defaults.set(Array(requested), forKey: requestedKey) }

        guard ActivityAuthorizationInfo().areActivitiesEnabled else { return }
        var ahead = present.count
        for training in wanted.values.sorted(by: { $0.start < $1.start }) {
            guard !present.contains(training.key), !requested.contains(training.key) else { continue }
            let attributes = LiveTrainingAttributes(instanceId: training.instanceId, eventId: training.eventId)
            let content = ActivityContent(state: training.state, staleDate: training.start)
            do {
                if training.showAt <= now {
                    _ = try Activity.request(attributes: attributes, content: content)
                } else if #available(iOS 26.0, *), ahead < maxAhead {
                    let alert = AlertConfiguration(
                        title: LocalizedStringResource(stringLiteral: training.title),
                        body: LocalizedStringResource(stringLiteral: training.status),
                        // Silent, as on Android: the ordinary reminders already make the sound. ActivityKit has
                        // no silent option, so the alert plays half a second of silence bundled with the app.
                        sound: .named("LiveTrainingSilence.caf")
                    )
                    _ = try Activity.request(
                        attributes: attributes, content: content, style: .standard,
                        alertConfiguration: alert, start: training.showAt
                    )
                    ahead += 1
                } else {
                    continue
                }
                requested.insert(training.key)
            } catch {
                print("LiveTrainingActivities: request failed: \(error)")
            }
        }
    }
}
