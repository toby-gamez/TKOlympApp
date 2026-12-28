package com.tkolymp.tkolympapp

import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.event.Event
import com.tkolymp.shared.event.EventInstance
import com.tkolymp.shared.user.UserService
import com.tkolymp.shared.viewmodels.AppError
import com.tkolymp.shared.viewmodels.CalendarViewViewModel
import com.tkolymp.tkolympapp.fakes.FakeEventService
import com.tkolymp.tkolympapp.fakes.FakeGraphQlClient
import com.tkolymp.tkolympapp.fakes.FakeUserStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock

private fun todayEventInstance(id: Long, type: String = "group"): EventInstance {
    val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
    return EventInstance(
        id = id,
        isCancelled = false,
        since = "${today}T10:00:00Z",
        until = "${today}T11:00:00Z",
        updatedAt = null,
        event = Event(
            id = id,
            name = "Test Event $id",
            description = null,
            type = type,
            locationText = null,
            isRegistrationOpen = true,
            isVisible = true,
            isPublic = false,
            eventTrainersList = if (type == "lesson") listOf("Trainer A") else emptyList(),
            eventTargetCohortsList = emptyList(),
            eventRegistrationsList = emptyList(),
            location = null
        )
    )
}

private fun makeCalVm(
    eventService: com.tkolymp.shared.event.IEventService = FakeEventService()
) = CalendarViewViewModel(
    eventService = eventService,
    userService = UserService(FakeGraphQlClient(), FakeUserStorage()),
    cache = CacheService()
)

class CalendarViewModelTest {

    @Test
    fun `initial state is clean`() = runTest {
        val vm = makeCalVm()
        assertNull(vm.state.value.error)
        assertFalse(vm.state.value.isLoading)
        assertTrue(vm.state.value.events.isEmpty())
    }

    @Test
    fun `loadEvents network failure sets AppError`() = runTest {
        val vm = makeCalVm(eventService = FakeEventService(throwOnGroupedFetch = true))
        vm.loadEvents()
        assertFalse(vm.state.value.isLoading)
        assertIs<AppError>(vm.state.value.error)
    }

    @Test
    fun `clearError after failure resets to null`() = runTest {
        val vm = makeCalVm(eventService = FakeEventService(throwOnGroupedFetch = true))
        vm.loadEvents()
        assertIs<AppError>(vm.state.value.error)
        vm.clearError()
        assertNull(vm.state.value.error)
    }

    @Test
    fun `loadEvents with today events populates timeline`() = runTest {
        val today = Clock.System.todayIn(TimeZone.currentSystemDefault()).toString()
        val inst = todayEventInstance(1L)
        val vm = makeCalVm(
            eventService = FakeEventService(groupedByDay = mapOf(today to listOf(inst)))
        )
        vm.loadEvents()
        assertFalse(vm.state.value.isLoading)
        assertNull(vm.state.value.error)
        assertTrue(vm.state.value.events.isNotEmpty())
    }

    @Test
    fun `loadEvents empty service result keeps events empty`() = runTest {
        val vm = makeCalVm(eventService = FakeEventService(groupedByDay = emptyMap()))
        vm.loadEvents()
        assertFalse(vm.state.value.isLoading)
        assertNull(vm.state.value.error)
        assertTrue(vm.state.value.events.isEmpty())
    }
}

/** Answers each request from [byDay], records the requested ranges, and can hold an answer back. */
private class RangeEventService(private val byDay: Map<String, List<EventInstance>>) : com.tkolymp.shared.event.IEventService by FakeEventService() {
    val requests = mutableListOf<Pair<String, String>>()
    var gate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    override suspend fun fetchEventsGroupedByDay(
        startRangeIso: String, endRangeIso: String, onlyMine: Boolean,
        first: Int, offset: Int, onlyType: String?, cacheNamespace: String?
    ): Map<String, List<EventInstance>> {
        requests += startRangeIso to endRangeIso
        gate?.await()
        return byDay
    }
}

class CalendarRangeChangeTest {
    private val monday = LocalDate(2026, 12, 7)
    private fun eventOn(id: Long, date: LocalDate) =
        todayEventInstance(id).copy(since = "${date}T10:00:00Z", until = "${date}T11:00:00Z")
    private val twoDays = mapOf(
        "2026-12-07" to listOf(eventOn(1, monday)),
        "2026-12-08" to listOf(eventOn(2, LocalDate(2026, 12, 8)))
    )

    @Test
    fun `timeline never shows the previous day under a new date`() = runTest {
        val service = RangeEventService(twoDays)
        val vm = makeCalVm(service)
        vm.setSelectedDate(monday)
        assertEquals(setOf(1L), vm.state.value.layoutData.keys)

        service.gate = kotlinx.coroutines.CompletableDeferred()
        val change = launch { vm.navigateNext() }
        testScheduler.runCurrent()
        assertEquals(LocalDate(2026, 12, 8), vm.state.value.selectedDate)
        assertTrue(vm.state.value.layoutData.isEmpty())
        assertTrue(vm.state.value.isLoading)

        service.gate!!.complete(Unit)
        change.join()
        assertEquals(setOf(2L), vm.state.value.layoutData.keys)
        assertFalse(vm.state.value.isLoading)
    }

    @Test
    fun `timeline shows an already loaded day at once`() = runTest {
        val service = RangeEventService(twoDays)
        val vm = makeCalVm(service)
        vm.setSelectedDate(monday)
        vm.navigateNext()

        service.gate = kotlinx.coroutines.CompletableDeferred()
        val back = launch { vm.navigatePrevious() }
        testScheduler.runCurrent()
        assertEquals(setOf(1L), vm.state.value.layoutData.keys)
        service.gate!!.complete(Unit)
        back.join()
    }

    @Test
    fun `days of one week are requested as the same range`() = runTest {
        val service = RangeEventService(twoDays)
        val vm = makeCalVm(service)
        vm.setSelectedDate(monday)
        vm.navigateNext()
        assertEquals(2, service.requests.size)
        assertEquals(service.requests[0], service.requests[1])
    }

    @Test
    fun `only an explicit refresh drops the cached weeks`() = runTest {
        val cache = CacheService()
        val vm = CalendarViewViewModel(RangeEventService(twoDays), UserService(FakeGraphQlClient(), FakeUserStorage()), cache)
        cache.put("calendar_x", 1)
        vm.setSelectedDate(monday)
        assertEquals(1, cache.get<Int>("calendar_x"))
        vm.loadEvents(forceRefresh = true)
        assertNull(cache.get<Int>("calendar_x"))
    }
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class CalendarWeekChangeTest {
    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val weekA = LocalDate(2026, 12, 7)
    private val weekB = LocalDate(2026, 12, 14)

    private fun makeVm(service: com.tkolymp.shared.event.IEventService) = com.tkolymp.shared.viewmodels.CalendarViewModel(
        eventService = service,
        userService = UserService(FakeGraphQlClient(), FakeUserStorage()),
        cache = CacheService(),
        offlineDataStorage = com.tkolymp.tkolympapp.fakes.FakeOfflineDataStorage(),
        competitionService = com.tkolymp.tkolympapp.fakes.FakeCompetitionService(),
        peopleService = com.tkolymp.shared.people.PeopleService(FakeGraphQlClient(), CacheService())
    )

    @Test
    fun `returning to a loaded week shows it while it is refreshed`() = runTest {
        val service = RangeEventService(mapOf("2026-12-07" to listOf(todayEventInstance(1).copy(since = "2026-12-07T10:00:00Z", until = "2026-12-07T11:00:00Z"))))
        val vm = makeVm(service)
        vm.load(0, false, weekStartOverride = weekA)
        vm.load(0, false, weekStartOverride = weekB)

        service.gate = kotlinx.coroutines.CompletableDeferred()
        val back = launch { vm.load(0, false, weekStartOverride = weekA) }
        testScheduler.runCurrent()
        assertEquals("2026-12-07", vm.state.value.visibleDates.first())
        assertEquals(1, vm.state.value.eventsByDay["2026-12-07"]?.size)
        assertFalse(vm.state.value.isLoading)
        service.gate!!.complete(Unit)
        back.join()
    }

    @Test
    fun `a week change cancelled halfway does not leave the old week empty`() = runTest {
        val service = RangeEventService(mapOf("2026-12-07" to listOf(todayEventInstance(1).copy(since = "2026-12-07T10:00:00Z", until = "2026-12-07T11:00:00Z"))))
        val vm = makeVm(service)
        vm.load(0, false, weekStartOverride = weekA)
        service.gate = kotlinx.coroutines.CompletableDeferred()
        val forward = launch { vm.load(0, false, weekStartOverride = weekB) }
        testScheduler.runCurrent()
        assertTrue(vm.state.value.eventsByDay.isEmpty())
        forward.cancel(); forward.join()
        service.gate = null
        vm.load(0, false, weekStartOverride = weekA, skipIfFresh = true)
        assertEquals(1, vm.state.value.eventsByDay["2026-12-07"]?.size)
    }
}
