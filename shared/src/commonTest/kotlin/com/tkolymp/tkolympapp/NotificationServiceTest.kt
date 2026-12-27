package com.tkolymp.tkolympapp

import com.tkolymp.shared.notification.EventReminder
import com.tkolymp.shared.notification.NotificationService
import com.tkolymp.tkolympapp.fakes.FakeEventService
import com.tkolymp.tkolympapp.fakes.FakeNotificationScheduler
import com.tkolymp.tkolympapp.fakes.FakeNotificationStorage
import com.tkolymp.tkolympapp.fakes.minimalEventJson
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationServiceTest {

    private fun makeService(storage: FakeNotificationStorage) = NotificationService(
        storage = storage,
        scheduler = FakeNotificationScheduler(),
        eventService = FakeEventService(minimalEventJson())
    )

    @Test
    fun `getReminders drops reminders whose notification already fired`() = runTest {
        val now = Clock.System.now()
        val storage = FakeNotificationStorage()
        storage.saveEventReminders(
            listOf(
                // Event already started an hour ago, reminder was for 30 min before -> long fired.
                EventReminder(
                    id = "reminder_evt_1",
                    eventId = 1L,
                    eventName = "Past event",
                    eventStartIso = (now - 1.hours).toString(),
                    minutesBefore = 30
                ),
                // Event starts in an hour, reminder fires 30 min before -> still upcoming.
                EventReminder(
                    id = "reminder_evt_2",
                    eventId = 2L,
                    eventName = "Future event",
                    eventStartIso = (now + 1.hours).toString(),
                    minutesBefore = 30
                )
            )
        )

        val service = makeService(storage)
        val reminders = service.getReminders()

        assertEquals(listOf(2L), reminders.map { it.eventId })
        // Pruning must also persist back to storage, not just filter the return value.
        assertEquals(listOf(2L), storage.getEventReminders().map { it.eventId })
    }

    @Test
    fun `getReminders keeps a reminder that has not fired yet even if it is close`() = runTest {
        val now = Clock.System.now()
        val storage = FakeNotificationStorage()
        storage.saveEventReminders(
            listOf(
                EventReminder(
                    id = "reminder_evt_3",
                    eventId = 3L,
                    eventName = "Soon event",
                    // Trigger time (start - minutesBefore) is 1 minute in the future: not fired yet.
                    eventStartIso = (now + 31.minutes).toString(),
                    minutesBefore = 30
                )
            )
        )

        val reminders = makeService(storage).getReminders()

        assertTrue(reminders.any { it.eventId == 3L })
    }

    @Test
    fun `getReminderForEvent does not return an already-fired reminder`() = runTest {
        val now = Clock.System.now()
        val storage = FakeNotificationStorage()
        storage.saveEventReminders(
            listOf(
                EventReminder(
                    id = "reminder_evt_4",
                    eventId = 4L,
                    eventName = "Past event",
                    eventStartIso = (now - 5.hours).toString(),
                    minutesBefore = 30
                )
            )
        )

        val result = makeService(storage).getReminderForEvent(4L)

        assertEquals(null, result)
    }

    /** Returns the real trigger time and records cancellations. */
    private class RecordingScheduler : com.tkolymp.shared.notification.INotificationScheduler by FakeNotificationScheduler() {
        val cancelled = mutableListOf<String>()
        override suspend fun scheduleNotificationAt(notificationId: String, title: String?, text: String?, isoDateTime: String, minutesBefore: Int, eventId: Long?, tab: Int): Long? =
            kotlin.time.Instant.parse(isoDateTime).toEpochMilliseconds() - minutesBefore * 60_000L
        override suspend fun cancelNotification(notificationId: String) { cancelled += notificationId }
    }

    private fun training(id: Long, start: kotlin.time.Instant) = com.tkolymp.shared.event.EventInstance(
        id = id, isCancelled = false, since = start.toString(), until = (start + 1.hours).toString(),
        event = com.tkolymp.shared.event.Event(id = id, name = "Training $id"),
    )

    private suspend fun storageWithDefaultRule() = FakeNotificationStorage().apply {
        saveSettings(com.tkolymp.shared.notification.NotificationSettings(
            globalEnabled = true,
            rules = listOf(com.tkolymp.shared.notification.NotificationRule(
                id = "r", name = "r", enabled = true,
                filterType = com.tkolymp.shared.notification.FilterType.ALL, timesBeforeMinutes = listOf(15),
            )),
        ))
    }

    @Test
    fun `processEvents for one week keeps the reminders of other weeks`() = runTest {
        val storage = storageWithDefaultRule()
        val scheduler = RecordingScheduler()
        val service = NotificationService(storage, scheduler, FakeEventService(minimalEventJson()))
        val weekA = Clock.System.now() + 24.hours
        val weekB = weekA + (7 * 24).hours

        service.processEvents(listOf(training(1, weekA + 2.hours)), weekA, weekA + (7 * 24 - 1).hours)
        service.processEvents(listOf(training(2, weekB + 2.hours)), weekB, weekB + (7 * 24 - 1).hours)

        assertEquals(setOf(1L, 2L), storage.getScheduledNotifications().mapNotNull { it.eventId }.toSet())
        assertTrue(scheduler.cancelled.isEmpty(), "week B's fetch must not cancel week A's reminder: ${scheduler.cancelled}")
    }

    @Test
    fun `processEvents cancels a reminder whose event disappeared from the fetched range`() = runTest {
        val storage = storageWithDefaultRule()
        val scheduler = RecordingScheduler()
        val service = NotificationService(storage, scheduler, FakeEventService(minimalEventJson()))
        val weekA = Clock.System.now() + 24.hours
        val weekB = weekA + (7 * 24).hours
        service.processEvents(listOf(training(1, weekA + 2.hours)), weekA, weekA + (7 * 24 - 1).hours)
        service.processEvents(listOf(training(2, weekB + 2.hours)), weekB, weekB + (7 * 24 - 1).hours)

        // Week A fetched again: the user's registration was removed.
        service.processEvents(emptyList(), weekA, weekA + (7 * 24 - 1).hours)

        assertEquals(listOf(2L), storage.getScheduledNotifications().mapNotNull { it.eventId })
        assertEquals(listOf("evt_1_inst_1_15"), scheduler.cancelled)
    }

    @Test
    fun `processEvents without a range replaces every reminder`() = runTest {
        val storage = storageWithDefaultRule()
        val scheduler = RecordingScheduler()
        val service = NotificationService(storage, scheduler, FakeEventService(minimalEventJson()))
        val start = Clock.System.now() + 24.hours
        service.processEvents(listOf(training(1, start)), start, start + 1.hours)

        service.processEvents(listOf(training(2, start + 48.hours)))

        assertEquals(listOf(2L), storage.getScheduledNotifications().mapNotNull { it.eventId })
        assertEquals(listOf("evt_1_inst_1_15"), scheduler.cancelled)
    }

    @Test
    fun `concurrent week fetches keep both weeks`() = runTest {
        val storage = storageWithDefaultRule()
        val service = NotificationService(storage, RecordingScheduler(), FakeEventService(minimalEventJson()))
        val weekA = Clock.System.now() + 24.hours
        val weekB = weekA + (7 * 24).hours

        kotlinx.coroutines.coroutineScope {
            launch { service.processEvents(listOf(training(1, weekA + 2.hours)), weekA, weekA + (7 * 24 - 1).hours) }
            launch { service.processEvents(listOf(training(2, weekB + 2.hours)), weekB, weekB + (7 * 24 - 1).hours) }
        }

        assertEquals(setOf(1L, 2L), storage.getScheduledNotifications().mapNotNull { it.eventId }.toSet())
    }

    @Test
    fun `changed reminder rules re-plan reminders outside the fetched range too`() = runTest {
        val storage = storageWithDefaultRule()
        val scheduler = RecordingScheduler()
        val service = NotificationService(storage, scheduler, FakeEventService(minimalEventJson()))
        val weekA = Clock.System.now() + 24.hours
        val weekB = weekA + (7 * 24).hours
        service.processEvents(listOf(training(1, weekA + 2.hours)), weekA, weekA + (7 * 24 - 1).hours)

        // The user switches the rule to 30 minutes before; then only week B is fetched.
        val rule = storage.getSettings()!!.rules.single().copy(timesBeforeMinutes = listOf(30))
        storage.saveSettings(storage.getSettings()!!.copy(rules = listOf(rule)))
        service.processEvents(listOf(training(2, weekB + 2.hours)), weekB, weekB + (7 * 24 - 1).hours)

        assertEquals(listOf("evt_2_inst_2_30"), storage.getScheduledNotifications().map { it.notificationId })
        assertEquals(listOf("evt_1_inst_1_15"), scheduler.cancelled, "week A's old 15-minute reminder must not survive the rule change")
    }
}
