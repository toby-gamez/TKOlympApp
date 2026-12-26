package com.tkolymp.shared.notification

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.toLocalDateTime
import platform.Foundation.NSDateComponents
import platform.UserNotifications.UNCalendarNotificationTrigger
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import platform.posix.time
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusEphemeral
import platform.UserNotifications.UNAuthorizationStatusNotDetermined
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationInterruptionLevel
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import kotlin.coroutines.resume
import com.tkolymp.shared.utils.systemTimeZone

@OptIn(ExperimentalForeignApi::class)
class NotificationSchedulerIos : INotificationScheduler {

    private val center get() = UNUserNotificationCenter.currentNotificationCenter()

    override suspend fun scheduleNotificationAt(
        notificationId: String,
        title: String?,
        text: String?,
        isoDateTime: String,
        minutesBefore: Int,
        eventId: Long?,
        tab: Int
    ): Long? {
        val instant = try {
            Instant.parse(isoDateTime)
        } catch (_: Exception) { return null }

        val triggerEpochMillis = instant.toEpochMilliseconds() - minutesBefore * 60_000L
        val nowMillis = time(null).toLong() * 1000L
        if (triggerEpochMillis <= nowMillis) return null

        // Ask in context: the first reminder the user sets triggers the system prompt.
        if (!ensureAuthorized()) return null

        val content = content(title, text, eventId, tab, startsSoon = minutesBefore > 0)

        // Measured after the permission prompt, which can stay open for a while.
        val delaySeconds = (triggerEpochMillis - time(null).toLong() * 1000L).toDouble() / 1000.0
        if (delaySeconds <= 0) return null

        val trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(
            timeInterval = delaySeconds,
            repeats = false
        )

        val request = UNNotificationRequest.requestWithIdentifier(
            identifier = notificationId,
            content = content,
            trigger = trigger
        )

        return if (add(request)) triggerEpochMillis else null
    }

    /**
     * [startsSoon]: a "starts in N minutes" reminder (training, event, camp block, own training). Those are
     * time-sensitive, so they break through Focus and stay on the Lock Screen for an hour; birthday greetings
     * (minutesBefore = 0) stay ordinary. iOSApp.swift's notification delegate opens the event on a tap.
     */
    private fun content(title: String?, text: String?, eventId: Long?, tab: Int, startsSoon: Boolean) = UNMutableNotificationContent().apply {
        if (title != null) setTitle(title)
        if (text != null) setBody(text)
        setSound(platform.UserNotifications.UNNotificationSound.defaultSound())
        if (eventId != null) setUserInfo(mapOf("eventId" to eventId.toString(), "tab" to tab.toString()))
        if (startsSoon) {
            setInterruptionLevel(UNNotificationInterruptionLevel.UNNotificationInterruptionLevelTimeSensitive)
            setRelevanceScore(1.0)
        }
    }

    private suspend fun add(request: UNNotificationRequest): Boolean = suspendCancellableCoroutine { cont ->
        center.addNotificationRequest(request) { error -> cont.resume(error == null) }
    }

    /**
     * iOS keeps at most 64 pending notifications, so a running series takes a single repeating
     * calendar trigger. See [planWeekly] for the start and end of a series.
     */
    override suspend fun scheduleWeeklyNotification(
        notificationId: String,
        title: String?,
        text: String?,
        recurrence: WeeklyRecurrence,
        minutesBefore: Int
    ): Long? {
        val timeZone = systemTimeZone()
        return when (val plan = planWeekly(recurrence, minutesBefore, Clock.System.now(), timeZone)) {
            is WeeklyPlan.Repeating -> {
                if (!ensureAuthorized()) return null
                val triggerAt = plan.firstOccurrence - minutesBefore.minutes
                // Taken from the trigger, not the training: the offset can move it to the previous day.
                val local = triggerAt.toLocalDateTime(timeZone)
                val components = NSDateComponents().apply {
                    weekday = (local.dayOfWeek.isoDayNumber % 7 + 1).toLong() // Gregorian: 1 = Sunday
                    hour = local.hour.toLong()
                    minute = local.minute.toLong()
                    second = local.second.toLong()
                }
                val request = UNNotificationRequest.requestWithIdentifier(
                    identifier = notificationId,
                    content = content(title, text, null, 0, startsSoon = minutesBefore > 0),
                    trigger = UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(components, repeats = true)
                )
                if (add(request)) triggerAt.toEpochMilliseconds() else null
            }
            is WeeklyPlan.OneShots -> plan.occurrences.mapIndexedNotNull { index, occurrence ->
                scheduleNotificationAt(oneShotId(notificationId, index), title, text, occurrence.toString(), minutesBefore, null, 0)
            }.firstOrNull()
        }
    }

    private fun oneShotId(notificationId: String, index: Int) = "$notificationId#$index"

    override suspend fun cancelNotification(notificationId: String) {
        val ids = listOf(notificationId) + List(WEEKLY_ONE_SHOT_LIMIT) { oneShotId(notificationId, it) }
        center.removePendingNotificationRequestsWithIdentifiers(ids)
        center.removeDeliveredNotificationsWithIdentifiers(ids)
    }

    override suspend fun cancelAllNotifications() {
        center.removeAllPendingNotificationRequests()
        center.removeAllDeliveredNotifications()
        LiveActivityBridge.send(emptyList())
    }

    /** Live Activities: started, scheduled and ended in Swift, see [LiveActivityBridge]. */
    override suspend fun syncLiveTrainings(trainings: List<LiveTraining>) = LiveActivityBridge.send(trainings)

    /** Authorized (or provisional) → true; not asked yet → asks now; denied → false. */
    private suspend fun ensureAuthorized(): Boolean {
        val status = suspendCancellableCoroutine { cont ->
            center.getNotificationSettingsWithCompletionHandler { settings ->
                cont.resume(settings?.authorizationStatus ?: UNAuthorizationStatusNotDetermined)
            }
        }
        return when (status) {
            UNAuthorizationStatusAuthorized, UNAuthorizationStatusProvisional, UNAuthorizationStatusEphemeral -> true
            UNAuthorizationStatusNotDetermined -> requestPermissions()
            else -> false
        }
    }

    override suspend fun requestPermissions(): Boolean {
        return suspendCancellableCoroutine { cont ->
            center.requestAuthorizationWithOptions(
                options = UNAuthorizationOptionAlert or UNAuthorizationOptionBadge or UNAuthorizationOptionSound
            ) { granted, _ ->
                cont.resume(granted)
            }
        }
    }
}
