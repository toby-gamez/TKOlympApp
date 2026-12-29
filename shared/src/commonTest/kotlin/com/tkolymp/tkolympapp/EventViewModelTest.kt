package com.tkolymp.tkolympapp

import com.tkolymp.shared.notification.NotificationService
import com.tkolymp.shared.user.UserService
import com.tkolymp.shared.viewmodels.AppError
import com.tkolymp.shared.viewmodels.EventSideEffect
import com.tkolymp.shared.viewmodels.EventViewModel
import com.tkolymp.tkolympapp.fakes.FakeCalendarPreferenceStorage
import com.tkolymp.tkolympapp.fakes.FakeEventService
import com.tkolymp.tkolympapp.fakes.FakeGraphQlClient
import com.tkolymp.tkolympapp.fakes.FakeNotificationScheduler
import com.tkolymp.tkolympapp.fakes.FakeNotificationStorage
import com.tkolymp.tkolympapp.fakes.FakeSystemCalendarService
import com.tkolymp.tkolympapp.fakes.FakeUserStorage
import com.tkolymp.tkolympapp.fakes.minimalEventJson
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun makeVm(
    eventService: com.tkolymp.shared.event.IEventService = FakeEventService(minimalEventJson()),
    calResult: Boolean? = false,
    reminderTrigger: Long? = null
) = EventViewModel(
    eventService = eventService,
    userService = UserService(FakeGraphQlClient(), FakeUserStorage()),
    calendarStorage = FakeCalendarPreferenceStorage(),
    systemCalendarService = FakeSystemCalendarService(calResult),
    notificationService = NotificationService(
        storage = FakeNotificationStorage(),
        scheduler = FakeNotificationScheduler(reminderTrigger),
        eventService = eventService
    )
)

@OptIn(ExperimentalCoroutinesApi::class)
class EventViewModelTest {

    @Test
    fun `initial state is clean`() = runTest {
        val vm = makeVm()
        assertNull(vm.state.value.error)
        assertFalse(vm.state.value.isLoading)
    }

    @Test
    fun `loadEvent success sets eventName and clears loading`() = runTest {
        val vm = makeVm()
        vm.loadEvent(1L)
        assertFalse(vm.state.value.isLoading)
        assertNull(vm.state.value.error)
        assertEquals("Test Event", vm.state.value.eventName)
    }

    @Test
    fun `loadEvent network failure sets AppError`() = runTest {
        val vm = makeVm(eventService = FakeEventService(throwOnFetch = true))
        vm.loadEvent(99L)
        assertFalse(vm.state.value.isLoading)
        assertIs<AppError>(vm.state.value.error)
    }

    @Test
    fun `loadEvent null result sets NotFound error`() = runTest {
        val vm = makeVm(eventService = FakeEventService(eventById = null))
        vm.loadEvent(404L)
        assertIs<AppError.NotFound>(vm.state.value.error)
    }

    @Test
    fun `addToCalendar emits CalendarResult side effect`() = runTest {
        val vm = makeVm(calResult = true)
        vm.loadEvent(1L)
        val effects = mutableListOf<EventSideEffect>()
        val job = launch { vm.sideEffect.collect { effects.add(it) } }
        vm.addToCalendar(1L)
        advanceUntilIdle()
        job.cancel()
        val calEffect = effects.filterIsInstance<EventSideEffect.CalendarResult>()
        assertTrue(calEffect.isNotEmpty())
        assertTrue(calEffect.first().success)
    }

    @Test
    fun `addToCalendar false emits failure side effect`() = runTest {
        val vm = makeVm(calResult = false)
        vm.loadEvent(1L)
        val effects = mutableListOf<EventSideEffect>()
        val job = launch { vm.sideEffect.collect { effects.add(it) } }
        vm.addToCalendar(1L)
        advanceUntilIdle()
        job.cancel()
        val calEffect = effects.filterIsInstance<EventSideEffect.CalendarResult>()
        assertTrue(calEffect.isNotEmpty())
        assertFalse(calEffect.first().success)
    }

    @Test
    fun `addToCalendar cancelled emits nothing and keeps state`() = runTest {
        val vm = makeVm(calResult = null)
        vm.loadEvent(1L)
        val effects = mutableListOf<EventSideEffect>()
        val job = launch { vm.sideEffect.collect { effects.add(it) } }
        vm.addToCalendar(1L)
        advanceUntilIdle()
        job.cancel()
        assertTrue(effects.filterIsInstance<EventSideEffect.CalendarResult>().isEmpty())
        assertFalse(vm.state.value.isAddedToCalendar)
    }

    private fun futureEvent() = JsonObject(
        minimalEventJson() + ("eventInstancesList" to buildJsonArray {
            add(buildJsonObject {
                put("id", JsonPrimitive("1"))
                put("since", JsonPrimitive("2099-01-01T10:00:00Z"))
                put("until", JsonPrimitive("2099-01-01T11:00:00Z"))
            })
        })
    )

    @Test
    fun `reminder that could not be scheduled fails and is not kept`() = runTest {
        val vm = makeVm(eventService = FakeEventService(futureEvent()), reminderTrigger = null)
        vm.loadEvent(1L)
        val effects = mutableListOf<EventSideEffect>()
        val job = launch { vm.sideEffect.collect { effects.add(it) } }
        vm.setReminder(1L, 30)
        advanceUntilIdle()
        job.cancel()
        assertEquals(listOf<EventSideEffect>(EventSideEffect.ReminderFailed), effects.toList())
        assertNull(vm.state.value.reminderId)
        assertNull(vm.state.value.reminderMinutesBefore)
    }

    @Test
    fun `scheduled reminder is kept and announced`() = runTest {
        val vm = makeVm(eventService = FakeEventService(futureEvent()), reminderTrigger = 1L)
        vm.loadEvent(1L)
        val effects = mutableListOf<EventSideEffect>()
        val job = launch { vm.sideEffect.collect { effects.add(it) } }
        vm.setReminder(1L, 30)
        advanceUntilIdle()
        job.cancel()
        assertEquals(listOf<EventSideEffect>(EventSideEffect.ReminderResult(set = true)), effects.toList())
        assertEquals(30, vm.state.value.reminderMinutesBefore)
    }

    @Test
    fun `isAddedToCalendar set to true after successful addToCalendar`() = runTest {
        val vm = makeVm(calResult = true)
        vm.loadEvent(1L)
        vm.addToCalendar(1L)
        assertTrue(vm.state.value.isAddedToCalendar)
    }

    private fun eventWithInstances(vararg slots: Pair<String, String>) = JsonObject(
        minimalEventJson() + ("eventInstancesList" to buildJsonArray {
            slots.forEachIndexed { i, (since, until) ->
                add(buildJsonObject {
                    put("id", JsonPrimitive("${i + 1}"))
                    put("since", JsonPrimitive(since))
                    put("until", JsonPrimitive(until))
                })
            }
        })
    )

    private val runningAndFuture = arrayOf(
        "2000-01-01T10:00:00Z" to "2099-01-01T11:00:00Z",
        "2099-02-01T10:00:00Z" to "2099-02-01T11:00:00Z"
    )

    @Test
    fun `register button is hidden while the selected instance is running`() = runTest {
        val vm = makeVm(eventService = FakeEventService(eventWithInstances(*runningAndFuture)))
        vm.loadEvent(1L, instanceId = 1L)
        assertFalse(vm.state.value.registerButtonVisible)
    }

    @Test
    fun `register button is shown for a selected instance that has not started`() = runTest {
        val vm = makeVm(eventService = FakeEventService(eventWithInstances(*runningAndFuture)))
        vm.loadEvent(1L, instanceId = 2L)
        assertTrue(vm.state.value.registerButtonVisible)
    }

    @Test
    fun `register button is hidden without a selection while any instance is running`() = runTest {
        val vm = makeVm(eventService = FakeEventService(eventWithInstances(*runningAndFuture)))
        vm.loadEvent(1L)
        assertFalse(vm.state.value.registerButtonVisible)
    }
}
