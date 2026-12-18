package com.tkolymp.shared.personalevents

import com.tkolymp.shared.json.AppJsonWithDefaults
import com.tkolymp.shared.notification.FilterType
import com.tkolymp.shared.notification.INotificationScheduler
import com.tkolymp.shared.notification.INotificationStorage
import com.tkolymp.shared.notification.NotificationSettings
import com.tkolymp.shared.language.AppStrings
import kotlinx.datetime.TimeZone
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import com.tkolymp.shared.storage.OfflineDataStorage
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import com.tkolymp.shared.Logger
import com.tkolymp.shared.utils.systemTimeZone

class PersonalEventService(
    private val offlineDataStorage: OfflineDataStorage,
    private val scheduler: INotificationScheduler,
    private val notificationStorage: INotificationStorage? = null
) {
    private val mutex = kotlinx.coroutines.sync.Mutex()
    private val storageKey = "personal_events_v1"
    private val json = AppJsonWithDefaults
    private val scheduledIdsSerializer = MapSerializer(String.serializer(), ListSerializer(String.serializer()))
    private companion object {
        private const val TAG = "PersonalEventService"
    }

    suspend fun getAll(): List<PersonalEvent> {
        val raw = try { offlineDataStorage.load(storageKey) } catch (e: Exception) { if (e is CancellationException) throw e; Logger.w(TAG, "load failed: ${e.message}"); null }
        if (raw.isNullOrBlank()) return emptyList()
        return try { json.decodeFromString(ListSerializer(PersonalEvent.serializer()), raw) } catch (e: Exception) { if (e is CancellationException) throw e; Logger.w(TAG, "decode failed: ${e.message}"); emptyList() }
    }

    suspend fun getInRange(startIso: String, endIso: String): List<PersonalEvent> {
        val start = try { Instant.parse(startIso) } catch (e: Exception) { if (e is CancellationException) throw e; Logger.w(TAG, "parse startIso failed: ${e.message}"); return emptyList() }
        val end = try { Instant.parse(endIso) } catch (e: Exception) { if (e is CancellationException) throw e; Logger.w(TAG, "parse endIso failed: ${e.message}"); return emptyList() }

        return getAll().filter { ev ->
            try {
                val evStart = Instant.parse(ev.startIso)
                evStart >= start && evStart < end
            } catch (e: Exception) { if (e is CancellationException) throw e; false }
        }
    }

    private val scheduledIdsKey = "personal_event_notification_ids_v1"

    private fun notificationIdFor(eventId: String, minutesBefore: Int) = "personal_${eventId}_$minutesBefore"
    private fun ruleNotificationIdFor(ruleId: String, eventId: String, minutesBefore: Int) = "personal_rule_${ruleId}_${eventId}_$minutesBefore"

    private suspend fun loadScheduledIds(): Map<String, List<String>> = try {
        offlineDataStorage.load(scheduledIdsKey)?.let { json.decodeFromString(scheduledIdsSerializer, it) } ?: emptyMap()
    } catch (e: Exception) { if (e is CancellationException) throw e; Logger.w(TAG, "load ids failed: ${e.message}"); emptyMap() }

    private suspend fun saveScheduledIds(ids: Map<String, List<String>>) {
        try { offlineDataStorage.save(scheduledIdsKey, json.encodeToString(scheduledIdsSerializer, ids)) } catch (e: Exception) { if (e is CancellationException) throw e; Logger.w(TAG, "save ids failed: ${e.message}") }
    }

    private suspend fun loadSettings(): NotificationSettings? = try { notificationStorage?.getSettings() } catch (e: Exception) { if (e is CancellationException) throw e; Logger.w(TAG, "getSettings failed: ${e.message}"); null }

    private suspend fun cancel(notificationId: String) {
        try { scheduler.cancelNotification(notificationId) } catch (e: Exception) { if (e is CancellationException) throw e; Logger.w(TAG, "cancelNotification failed: ${e.message}") }
    }

    /**
     * Cancels everything scheduled for [event]. The persisted ids cover rules that were since edited
     * or deleted; the derived ones cover notifications scheduled before the ids were persisted.
     */
    private suspend fun cancelNotifications(event: PersonalEvent) {
        val ids = loadScheduledIds()
        val rules = loadSettings()?.rules.orEmpty()
        val derived = event.reminderMinutesBefore.map { notificationIdFor(event.id, it) } +
            rules.flatMap { rule -> rule.timesBeforeMinutes.map { ruleNotificationIdFor(rule.id, event.id, it) } }
        (ids[event.id].orEmpty() + derived).distinct().forEach { cancel(it) }
        if (event.id in ids) saveScheduledIds(ids - event.id)
    }

    /** One notification per distinct offset, however many rules ask for it. */
    private suspend fun scheduleNotifications(event: PersonalEvent) {
        val settings = loadSettings()
        val fromRules = if (settings?.globalEnabled == true) {
            settings.rules.filter { rule ->
                rule.enabled && when (rule.filterType) {
                    FilterType.ALL -> true
                    FilterType.BY_TYPE -> rule.types.contains("PERSONAL_TRAINING")
                    else -> false
                }
            }.flatMap { it.timesBeforeMinutes }
        } else emptyList()
        val offsets = (event.reminderMinutesBefore + fromRules).distinct()
        if (offsets.isEmpty()) return

        val recurrence = event.weeklyRecurrence(systemTimeZone())
        val scheduled = mutableListOf<String>()
        offsets.forEach { m ->
            val nid = notificationIdFor(event.id, m)
            val text = event.description ?: AppStrings.current.notifications.notificationEventStartsIn.replace("{0}", m.toString())
            try {
                val trigger = if (recurrence != null) {
                    scheduler.scheduleWeeklyNotification(nid, event.title, text, recurrence, m)
                } else {
                    scheduler.scheduleNotificationAt(nid, event.title, text, event.startIso, m)
                }
                if (trigger != null) scheduled += nid
            } catch (e: Exception) { if (e is CancellationException) throw e; Logger.w(TAG, "schedule failed: ${e.message}") }
        }
        if (scheduled.isNotEmpty()) saveScheduledIds(loadScheduledIds() + (event.id to scheduled))
    }

    /** Re-plans every personal training. Call after rule changes and when the app comes to the foreground. */
    suspend fun rescheduleAllPersonalEvents() {
        mutex.withLock {
            getAll().forEach { event ->
                cancelNotifications(event)
                scheduleNotifications(event)
            }
        }
    }

    suspend fun save(event: PersonalEvent) {
        mutex.withLock {
            val list = getAll().toMutableList()
        val existing = list.indexOfFirst { it.id == event.id }
        if (existing >= 0) {
            cancelNotifications(list[existing])
            list[existing] = event
        } else {
            list += event
        }

        try { offlineDataStorage.save(storageKey, json.encodeToString(ListSerializer(PersonalEvent.serializer()), list)) } catch (e: Exception) { if (e is CancellationException) throw e; Logger.w(TAG, "save failed: ${e.message}") }

        scheduleNotifications(event)
        }
    }

    suspend fun delete(id: String) {
        mutex.withLock {
            val list = getAll().toMutableList()
            val idx = list.indexOfFirst { it.id == id }
            if (idx >= 0) {
                val ev = list.removeAt(idx)
                cancelNotifications(ev)
                try { offlineDataStorage.save(storageKey, json.encodeToString(ListSerializer(PersonalEvent.serializer()), list)) } catch (e: Exception) { if (e is CancellationException) throw e; Logger.w(TAG, "save failed: ${e.message}") }
            }
        }
    }
}
