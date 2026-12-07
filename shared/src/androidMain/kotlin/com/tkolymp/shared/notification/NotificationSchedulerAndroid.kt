package com.tkolymp.shared.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Instant

class NotificationSchedulerAndroid(private val platformContext: Any) : INotificationScheduler {
    private val context = platformContext as Context
    private val alarmManager get() = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    // Weekly alarms re-arm themselves, so their ids are tracked to be able to stop all of them.
    private val weeklyIds get() = context.getSharedPreferences("weekly_alarms", Context.MODE_PRIVATE)

    private fun makeIntent(notificationId: String, title: String?, text: String?, eventId: Long?, tab: Int): Intent {
        return Intent("com.tkolymp.tkolympapp.SHOW_NOTIFICATION").apply {
            `package` = context.packageName
            putExtra("notificationId", notificationId)
            putExtra("title", title)
            putExtra("text", text)
            if (eventId != null) {
                putExtra("eventId", eventId)
                putExtra("tab", tab)
            }
        }
    }

    override suspend fun cancelNotification(notificationId: String) = cancel(notificationId)

    private fun cancel(notificationId: String) {
        weeklyIds.edit().remove(notificationId).apply()
        val intent = makeIntent(notificationId, null, null, null, 0)
        val pi = PendingIntent.getBroadcast(context, notificationId.hashCode(), intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        if (pi != null) alarmManager.cancel(pi)
    }

    override suspend fun cancelAllNotifications() {
        // One-shot alarms can't be enumerated (their ids live in storage); weekly ones must not survive.
        weeklyIds.all.keys.toList().forEach { cancel(it) }
    }

    override suspend fun requestPermissions(): Boolean {
        // Runtime POST_NOTIFICATIONS permission must be requested from an Activity; return true for now.
        return true
    }

    /** Exact when the user allows "Alarms & reminders", otherwise inexact but still delivered in Doze. */
    private fun setAlarm(triggerAt: Long, intent: Intent, notificationId: String) {
        val pi = PendingIntent.getBroadcast(context, notificationId.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (alarmManager.canScheduleExactAlarms()) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                return
            } catch (_: SecurityException) {
                // Permission revoked between the check and the call.
            }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
    }

    override suspend fun scheduleWeeklyNotification(notificationId: String, title: String?, text: String?, recurrence: WeeklyRecurrence, minutesBefore: Int): Long? =
        scheduleNextWeekly(notificationId, title, text, recurrence, minutesBefore)

    /** AlarmManager has no exact repeating alarm: arm the next date only, [onAlarmFired] arms the following one. */
    private fun scheduleNextWeekly(notificationId: String, title: String?, text: String?, recurrence: WeeklyRecurrence, minutesBefore: Int): Long? {
        val next = recurrence.upcoming(minutesBefore, Clock.System.now(), TimeZone.currentSystemDefault()).firstOrNull()
        if (next == null) {
            weeklyIds.edit().remove(notificationId).apply()
            return null
        }
        val triggerAt = next.toEpochMilliseconds() - minutesBefore * 60_000L
        val intent = makeIntent(notificationId, title, text, null, 0).apply {
            putExtra(EXTRA_DAY, recurrence.isoDayOfWeek)
            putExtra(EXTRA_TIME, recurrence.time.toSecondOfDay())
            recurrence.start?.let { putExtra(EXTRA_START, it.toEpochMilliseconds()) }
            recurrence.end?.let { putExtra(EXTRA_END, it.toEpochMilliseconds()) }
            putExtra(EXTRA_MINUTES_BEFORE, minutesBefore)
        }
        weeklyIds.edit().putBoolean(notificationId, true).apply()
        setAlarm(triggerAt, intent, notificationId)
        return triggerAt
    }

    /** Call from the alarm receiver; does nothing for one-shot alarms and cancelled series. */
    fun onAlarmFired(intent: Intent) {
        val notificationId = intent.getStringExtra("notificationId") ?: return
        if (!intent.hasExtra(EXTRA_DAY) || !weeklyIds.contains(notificationId)) return
        fun instant(key: String) = if (intent.hasExtra(key)) Instant.fromEpochMilliseconds(intent.getLongExtra(key, 0L)) else null
        val recurrence = WeeklyRecurrence(
            isoDayOfWeek = intent.getIntExtra(EXTRA_DAY, 0),
            time = LocalTime.fromSecondOfDay(intent.getIntExtra(EXTRA_TIME, 0)),
            start = instant(EXTRA_START),
            end = instant(EXTRA_END)
        )
        scheduleNextWeekly(notificationId, intent.getStringExtra("title"), intent.getStringExtra("text"), recurrence, intent.getIntExtra(EXTRA_MINUTES_BEFORE, 0))
    }

    override suspend fun scheduleNotificationAt(notificationId: String, title: String?, text: String?, isoDateTime: String, minutesBefore: Int, eventId: Long?, tab: Int): Long? {
        val instant = try {
            java.time.OffsetDateTime.parse(isoDateTime).toInstant()
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            try {
                java.time.Instant.parse(isoDateTime)
            } catch (e: CancellationException) { throw e } catch (ex2: Exception) {
                return null
            }
        }

        val triggerAt = instant.toEpochMilli() - minutesBefore * 60_000L
        val now = System.currentTimeMillis()
        if (triggerAt <= now) return null

        setAlarm(triggerAt, makeIntent(notificationId, title, text, eventId, tab), notificationId)
        return triggerAt
    }

    private companion object {
        const val EXTRA_DAY = "weeklyDay"
        const val EXTRA_TIME = "weeklyTime"
        const val EXTRA_START = "weeklyStart"
        const val EXTRA_END = "weeklyEnd"
        const val EXTRA_MINUTES_BEFORE = "weeklyMinutesBefore"
    }
}
