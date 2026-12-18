package com.tkolymp.shared.notification

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.tkolymp.shared.json.AppJson
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Instant
import com.tkolymp.shared.utils.systemTimeZone

class NotificationSchedulerAndroid(private val platformContext: Any) : INotificationScheduler {
    private val context = platformContext as Context
    private val alarmManager get() = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    // Weekly alarms re-arm themselves, so their ids are tracked to be able to stop all of them.
    private val weeklyIds get() = context.getSharedPreferences("weekly_alarms", Context.MODE_PRIVATE)

    // Ids of planned live trainings; the value says whether the user swiped the notification away.
    private val liveIds get() = context.getSharedPreferences("live_trainings", Context.MODE_PRIVATE)

    private fun liveAlarmId(instanceId: Long) = "live_$instanceId"

    private fun liveIntent(instanceId: Long) = Intent(ACTION_LIVE_TRAINING).apply {
        `package` = context.packageName
        putExtra(EXTRA_LIVE_ID, instanceId)
    }

    private fun liveIntent(training: LiveTraining) = liveIntent(training.instanceId)
        .putExtra(EXTRA_LIVE_TRAINING, AppJson.encodeToString(LiveTraining.serializer(), training))

    override suspend fun syncLiveTrainings(trainings: List<LiveTraining>) {
        val wanted = trainings.map { it.instanceId.toString() }.toSet()
        liveIds.all.keys.filter { it !in wanted }.forEach { removeLiveTraining(it.toLong()) }

        val now = System.currentTimeMillis()
        trainings.forEach { training ->
            val key = training.instanceId.toString()
            val dismissed = liveIds.getBoolean(key, false)
            liveIds.edit().putBoolean(key, dismissed).apply()
            when {
                now < training.showAtEpochMs -> {
                    // A training moved to a later time may still be on screen with the old one.
                    cancelLiveNotification(training.instanceId)
                    liveIds.edit().putBoolean(key, false).apply()
                    setAlarm(training.showAtEpochMs, liveIntent(training), liveAlarmId(training.instanceId))
                }
                // Already due: redraw right away with the fresh data; the receiver arms the next update.
                !dismissed && now < training.startEpochMs -> context.sendBroadcast(liveIntent(training))
            }
        }
    }

    private fun removeLiveTraining(instanceId: Long) {
        liveIds.edit().remove(instanceId.toString()).apply()
        val pi = PendingIntent.getBroadcast(context, liveAlarmId(instanceId).hashCode(), liveIntent(instanceId), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        if (pi != null) alarmManager.cancel(pi)
        cancelLiveNotification(instanceId)
    }

    private fun cancelLiveNotification(instanceId: Long) {
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .cancel(LIVE_NOTIFICATION_TAG, instanceId.hashCode())
    }

    /** The training to draw for this alarm, or null when it was cancelled, dismissed or has started. */
    fun liveTrainingToShow(intent: Intent): LiveTraining? {
        val json = intent.getStringExtra(EXTRA_LIVE_TRAINING) ?: return null
        val training = runCatching { AppJson.decodeFromString(LiveTraining.serializer(), json) }.getOrNull() ?: return null
        val key = training.instanceId.toString()
        if (!liveIds.contains(key) || liveIds.getBoolean(key, false)) return null
        return training.takeIf { System.currentTimeMillis() < it.hideAtEpochMs }
    }

    fun scheduleNextLiveUpdate(training: LiveTraining) {
        val now = System.currentTimeMillis()
        val next = training.nextUpdateEpochMs(now) ?: return
        val alarmId = liveAlarmId(training.instanceId)
        if (next <= training.showAtEpochMs) {
            setAlarm(next, liveIntent(training), alarmId)
        } else {
            // A progress redraw is not worth waking the device for.
            val pi = PendingIntent.getBroadcast(context, alarmId.hashCode(), liveIntent(training), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            // Exact where allowed, otherwise the system may postpone it by many steps.
            if (alarmManager.canScheduleExactAlarms()) alarmManager.setExact(AlarmManager.RTC, next, pi)
            else alarmManager.set(AlarmManager.RTC, next, pi)
        }
    }

    /** Sent by the system when the user swipes the notification away, so refreshes don't bring it back. */
    fun liveDismissIntent(instanceId: Long): PendingIntent = PendingIntent.getBroadcast(
        context, liveAlarmId(instanceId).hashCode(),
        liveIntent(instanceId).setAction(ACTION_LIVE_TRAINING_DISMISSED),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    fun onLiveTrainingDismissed(intent: Intent) {
        val key = intent.getLongExtra(EXTRA_LIVE_ID, 0L).toString()
        if (liveIds.contains(key)) liveIds.edit().putBoolean(key, true).apply()
    }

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
        liveIds.all.keys.toList().forEach { removeLiveTraining(it.toLong()) }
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
        val next = recurrence.upcoming(minutesBefore, Clock.System.now(), systemTimeZone()).firstOrNull()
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

    companion object {
        const val ACTION_LIVE_TRAINING = "com.tkolymp.tkolympapp.LIVE_TRAINING"
        const val ACTION_LIVE_TRAINING_DISMISSED = "com.tkolymp.tkolympapp.LIVE_TRAINING_DISMISSED"
        const val LIVE_NOTIFICATION_TAG = "live_training"
        private const val EXTRA_LIVE_ID = "liveId"
        private const val EXTRA_LIVE_TRAINING = "liveTraining"

        private const val EXTRA_DAY = "weeklyDay"
        private const val EXTRA_TIME = "weeklyTime"
        private const val EXTRA_START = "weeklyStart"
        private const val EXTRA_END = "weeklyEnd"
        private const val EXTRA_MINUTES_BEFORE = "weeklyMinutesBefore"
    }
}
