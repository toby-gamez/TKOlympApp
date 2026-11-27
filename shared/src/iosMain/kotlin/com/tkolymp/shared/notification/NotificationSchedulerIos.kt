package com.tkolymp.shared.notification

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.datetime.Instant
import platform.posix.time
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusEphemeral
import platform.UserNotifications.UNAuthorizationStatusNotDetermined
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import kotlin.coroutines.resume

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

        val delaySeconds = (triggerEpochMillis - nowMillis).toDouble() / 1000.0

        // Ask in context: the first reminder the user sets triggers the system prompt.
        if (!ensureAuthorized()) return null

        val content = UNMutableNotificationContent().apply {
            if (title != null) setTitle(title)
            if (text != null) setBody(text)
            setSound(platform.UserNotifications.UNNotificationSound.defaultSound())
            if (eventId != null) setUserInfo(mapOf("eventId" to eventId.toString(), "tab" to tab.toString()))
        }

        val trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(
            timeInterval = delaySeconds,
            repeats = false
        )

        val request = UNNotificationRequest.requestWithIdentifier(
            identifier = notificationId,
            content = content,
            trigger = trigger
        )

        return suspendCancellableCoroutine { cont ->
            center.addNotificationRequest(request) { error ->
                if (error != null) {
                    cont.resume(null)
                } else {
                    cont.resume(triggerEpochMillis)
                }
            }
        }
    }

    override suspend fun cancelNotification(notificationId: String) {
        center.removePendingNotificationRequestsWithIdentifiers(listOf(notificationId))
        center.removeDeliveredNotificationsWithIdentifiers(listOf(notificationId))
    }

    override suspend fun cancelAllNotifications() {
        center.removeAllPendingNotificationRequests()
        center.removeAllDeliveredNotifications()
    }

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
