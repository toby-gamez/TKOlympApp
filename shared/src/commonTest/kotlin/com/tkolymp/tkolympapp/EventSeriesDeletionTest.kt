package com.tkolymp.tkolympapp

import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.demo.DemoGraphQlClient
import com.tkolymp.shared.json.AppJson
import com.tkolymp.shared.management.EventDraft
import com.tkolymp.shared.management.EventOccurrence
import com.tkolymp.shared.management.ManagementGraphQl
import com.tkolymp.shared.management.ManagementService
import com.tkolymp.shared.management.SeriesDate
import com.tkolymp.shared.network.IGraphQlClient
import com.tkolymp.shared.viewmodels.ContentManagementEffect
import com.tkolymp.shared.viewmodels.ContentManagementViewModel
import com.tkolymp.shared.viewmodels.EventAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class EventSeriesDeletionTest {
    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    /** The demo server; deleting any of [undeletable] fails. */
    private class Client(private val demo: DemoGraphQlClient = DemoGraphQlClient()) : IGraphQlClient by demo {
        var undeletable = emptySet<Long>()
        override suspend fun post(query: String, variables: JsonObject?): JsonElement {
            if (query == ManagementGraphQl.DELETE_EVENT_INSTANCE_MUTATION && undeletable.any { "\"$it\"" in variables.toString() }) error("no rights")
            return demo.post(query, variables)
        }
    }

    private val client = Client()
    private val service = ManagementService(client, CacheService())
    private val start = Clock.System.now() + 1.days

    private suspend fun series(count: Int): List<SeriesDate> {
        val dates = List(count) { start + (7 * it).days }
        val ids = service.createEvent(EventDraft(name = "S"), dates.map { EventOccurrence(LocalDate(2027, 1, 1), it.toString(), (it + 1.days).toString()) }).ids
        return ids.zip(dates) { id, d -> SeriesDate(id, d.toString()) }
    }

    private suspend fun ContentManagementViewModel.ask(event: SeriesDate) = also { it.ask(EventAction.DELETE, event); state.first { s -> s.question != null } }
    private suspend fun exists(e: SeriesDate) = service.loadEventDraft(e.id) != null

    @Test
    fun followingLeavesOutEarlierStartedAndTheEventItself() {
        val event = AppJson.parseToJsonElement("""{"id":"2","since":"2027-01-08T10:00:00Z","series":{"id":"9","eventsList":[
            {"id":"1","since":"2027-01-01T10:00:00Z"},{"id":"2","since":"2027-01-08T10:00:00Z"},{"id":"4","since":"2027-01-22T10:00:00Z"},{"id":"3","since":"2027-01-15T10:00:00Z"}]}}""").jsonObject
        assertEquals(listOf(3L, 4L), ManagementGraphQl.parseFollowing(event, Instant.parse("2027-01-02T00:00:00Z")).map { it.id })
        assertEquals(listOf(4L), ManagementGraphQl.parseFollowing(event, Instant.parse("2027-01-16T00:00:00Z")).map { it.id })
        val alone = AppJson.parseToJsonElement("""{"id":"2","since":"2027-01-08T10:00:00Z","series":null}""").jsonObject
        assertTrue(ManagementGraphQl.parseFollowing(alone, Instant.parse("2027-01-02T00:00:00Z")).isEmpty())
    }

    @Test
    fun onlyThisDateKeepsTheRest() = runTest {
        val s = series(3)
        val vm = ContentManagementViewModel(service).ask(s[1])
        assertEquals(listOf(s[2].id), vm.state.value.question?.following?.map { it.id })
        vm.confirm(withFollowing = false)
        assertEquals(ContentManagementEffect.EventDeleted, vm.effects.first())
        assertEquals(listOf(true, false, true), s.map { exists(it) })
    }

    @Test
    fun followingDatesAreDeletedAndEarlierOnesStay() = runTest {
        val s = series(4)
        val vm = ContentManagementViewModel(service).ask(s[1])
        vm.confirm(withFollowing = true)
        assertEquals(ContentManagementEffect.EventDeleted, vm.effects.first())
        assertEquals(listOf(true, false, false, false), s.map { exists(it) })
    }

    @Test
    fun partialFailureNamesTheDateAndClosesTheScreenOnlyAfterwards() = runTest {
        val s = series(3)
        client.undeletable = setOf(s[2].id)
        val vm = ContentManagementViewModel(service).ask(s[0])
        vm.confirm(withFollowing = true)
        assertNotNull(vm.state.first { it.error != null }.error)
        assertEquals(listOf(false, false, true), s.map { exists(it) })
        vm.clearError()
        assertEquals(ContentManagementEffect.EventDeleted, vm.effects.first())
    }

    @Test
    fun whenNothingCouldBeDeletedTheServerErrorIsShown() = runTest {
        val s = series(2)
        client.undeletable = s.map { it.id }.toSet()
        assertEquals("no rights", assertFailsWith<IllegalStateException> { service.deleteEvents(s) }.message)
    }

    @Test
    fun plainEventHasNoFollowingDates() = runTest {
        val s = series(1)
        val vm = ContentManagementViewModel(service).ask(s[0])
        assertTrue(vm.state.value.question!!.following.isEmpty())
        vm.dismissQuestion()
        assertNull(vm.state.value.question)
        assertTrue(exists(s[0]))
    }
}
