package com.tkolymp.tkolympapp

import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.demo.DemoGraphQlClient
import com.tkolymp.shared.management.EventDraft
import com.tkolymp.shared.management.EventOccurrence
import com.tkolymp.shared.management.EventRecurrence
import com.tkolymp.shared.management.EventRepeat
import com.tkolymp.shared.management.ManagementGraphQl
import com.tkolymp.shared.management.ManagementService
import com.tkolymp.shared.network.IGraphQlClient
import com.tkolymp.shared.viewmodels.EventEditViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class EventRepeatTest {
    private val prague = TimeZone.of("Europe/Prague")

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun dates(repeat: EventRepeat, until: LocalDate) = EventRecurrence.occurrences(
        LocalDateTime(2027, 3, 16, 17, 0), LocalDateTime(2027, 3, 16, 18, 30), repeat, until, prague
    )

    @Test
    fun weeklyKeepsTheLocalTimeAcrossDaylightSaving() {
        val list = dates(EventRepeat.WEEKLY, LocalDate(2027, 3, 30))
        assertEquals(listOf(16, 23, 30), list.map { it.date.day })
        // Summer time starts on 28 March 2027: 17:00 in Prague moves from 16:00 to 15:00 UTC.
        assertEquals(listOf("2027-03-16T16:00:00Z", "2027-03-23T16:00:00Z", "2027-03-30T15:00:00Z"), list.map { it.sinceIso })
        assertEquals("2027-03-30T16:30:00Z", list.last().untilIso)
    }

    @Test
    fun biweeklySkipsEveryOtherWeekAndNoneIsEmpty() {
        assertEquals(listOf(16, 30), dates(EventRepeat.BIWEEKLY, LocalDate(2027, 4, 5)).map { it.date.day })
        assertTrue(dates(EventRepeat.NONE, LocalDate(2027, 4, 5)).isEmpty())
    }

    @Test
    fun repetitionIsLimitedToAYearAndOvernightEventsEndTheNextDay() {
        assertEquals(53, dates(EventRepeat.WEEKLY, LocalDate(2040, 1, 1)).size)
        val night = EventRecurrence.occurrences(LocalDateTime(2027, 1, 5, 22, 0), LocalDateTime(2027, 1, 6, 1, 0), EventRepeat.WEEKLY, LocalDate(2027, 1, 12), prague)
        assertEquals("2027-01-13T00:00:00Z", night.last().untilIso)
    }

    private fun occurrence(day: Int) = EventOccurrence(LocalDate(2027, 1, day), "2027-01-0${day}T10:00:00Z", "2027-01-0${day}T11:00:00Z")

    @Test
    fun onlyTwoOrMoreDatesMakeASeries() {
        val draft = EventDraft(name = " Latina ", sinceIso = "a", untilIso = "b")
        fun input(vararg days: Int) = ManagementGraphQl.saveEventsVariables(draft, days.map(::occurrence))["input"]!!.jsonObject
        assertEquals("a", input()["events"]!!.jsonArray.single().jsonObject["since"]!!.jsonPrimitive.content)
        assertNull(input()["series"])
        assertNull(input(1)["series"])
        assertEquals("2027-01-01T10:00:00Z", input(1)["events"]!!.jsonArray.single().jsonObject["since"]!!.jsonPrimitive.content)
        assertEquals(2, input(1, 8)["events"]!!.jsonArray.size)
        assertEquals("Latina", input(1, 8)["series"]!!.jsonObject["name"]!!.jsonPrimitive.content)
    }

    @Test
    fun failedDescriptionIsCountedInsteadOfThrown() = runTest {
        val demo = DemoGraphQlClient()
        var updates = 0
        val client = object : IGraphQlClient by demo {
            override suspend fun post(query: String, variables: JsonObject?): JsonElement {
                if (query == ManagementGraphQl.UPDATE_EVENT_INSTANCE_MUTATION && ++updates == 2) error("offline")
                return demo.post(query, variables)
            }
        }
        val created = ManagementService(client, CacheService())
            .createEvent(EventDraft(name = "x", description = "<p>Popis</p>"), listOf(occurrence(1), occurrence(8), occurrence(9)))
        assertEquals(3, created.ids.size)
        assertEquals(3, updates)
        assertEquals(1, created.withoutDescription)
    }

    private val service = ManagementService(DemoGraphQlClient(), CacheService())

    // The demo client answers on its own dispatcher, so waiting for the test scheduler alone is not enough.
    private suspend fun form(instanceId: Long? = null) = EventEditViewModel(service, prague).also { vm ->
        vm.load(instanceId)
        vm.state.first { it.isLoaded }
    }

    private suspend fun EventEditViewModel.saveAndWait() {
        save("")
        state.first { !it.isSaving }
    }

    @Test
    fun formCreatesTheChosenDatesOnly() = runTest {
        val vm = form()
        vm.updateDraft { it.copy(name = "Opakovaná") }
        vm.setStartDate(LocalDate(2027, 3, 16))
        vm.setRepeat(EventRepeat.WEEKLY)
        vm.setRepeatUntil(LocalDate(2027, 4, 6))
        assertEquals(4, vm.state.value.occurrences.size)
        vm.toggleOccurrence(LocalDate(2027, 3, 23))
        vm.setStartTime(9, 0)
        assertEquals(listOf(16, 30, 6), vm.state.value.chosenOccurrences.map { it.date.day })
        vm.saveAndWait()
        assertNotNull(vm.state.value.savedInstanceId)
        assertEquals("2027-03-16T08:00:00Z", service.loadEventDraft(vm.state.value.savedInstanceId!!)?.sinceIso)
    }

    @Test
    fun newEventLastsOneLessonAndAChangedLengthIsKept() = runTest {
        val vm = form()
        vm.setStartDate(LocalDate(2027, 3, 16))
        vm.setStartTime(17, 0)
        assertEquals(LocalTime(17, 45), Instant.parse(vm.state.value.draft.untilIso).toLocalDateTime(prague).time)
        vm.setEndTime(18, 30)
        vm.setStartTime(18, 0)
        assertEquals(LocalTime(19, 30), Instant.parse(vm.state.value.draft.untilIso).toLocalDateTime(prague).time)
    }

    @Test
    fun formRefusesARepetitionWithoutDates() = runTest {
        val vm = form()
        vm.updateDraft { it.copy(name = "x") }
        vm.setRepeat(EventRepeat.WEEKLY)
        vm.state.value.occurrences.forEach { vm.toggleOccurrence(it.date) }
        vm.saveAndWait()
        assertNotNull(vm.state.value.validationError)
        assertNull(vm.state.value.savedInstanceId)
    }

    @Test
    fun movingTheStartPastTheEndOfTheRepetitionKeepsOneDate() = runTest {
        val vm = form()
        vm.setRepeat(EventRepeat.WEEKLY)
        val far = vm.state.value.repeatUntil!!.plus(10, DateTimeUnit.DAY)
        vm.setStartDate(far)
        assertEquals(listOf(far), vm.state.value.occurrences.map { it.date })
    }

    @Test
    fun placeIsEitherPickedOrTyped() = runTest {
        val vm = form()
        vm.selectOtherLocation()
        vm.setLocationText("Hotel")
        assertTrue(vm.state.value.isOtherLocation)
        vm.selectLocation("2")
        assertEquals("2" to "", vm.state.value.draft.let { it.locationId to it.locationText })
        assertFalse(vm.state.value.isOtherLocation)
        vm.selectOtherLocation()
        vm.setLocationText("Hotel")
        assertEquals(null to "Hotel", vm.state.value.draft.let { it.locationId to it.locationText })
    }

    @Test
    fun olderEventWithBothPlacesKeepsThemUntilOneIsChanged() = runTest {
        val id = service.createEvent(EventDraft(name = "x", sinceIso = "2027-01-01T10:00:00Z", untilIso = "2027-01-01T11:00:00Z", locationId = "1", locationText = "Vchod B")).ids.single()
        val vm = form(id)
        assertTrue(vm.state.value.isOtherLocation)
        assertEquals("1" to "Vchod B", vm.state.value.draft.let { it.locationId to it.locationText })
        vm.setLocationText("Hotel")
        assertNull(vm.state.value.draft.locationId)
    }
}
