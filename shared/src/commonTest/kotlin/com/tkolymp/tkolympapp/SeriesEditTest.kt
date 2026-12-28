package com.tkolymp.tkolympapp

import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.demo.DemoGraphQlClient
import com.tkolymp.shared.management.AnnouncementDraft
import com.tkolymp.shared.management.EventDraft
import com.tkolymp.shared.management.EventOccurrence
import com.tkolymp.shared.management.ManagedEventType
import com.tkolymp.shared.management.ManagementGraphQl
import com.tkolymp.shared.management.ManagementService
import com.tkolymp.shared.management.SeriesDate
import com.tkolymp.shared.network.IGraphQlClient
import com.tkolymp.shared.viewmodels.AnnouncementEditViewModel
import com.tkolymp.shared.viewmodels.ContentManagementEffect
import com.tkolymp.shared.viewmodels.ContentManagementViewModel
import com.tkolymp.shared.viewmodels.EventAction
import com.tkolymp.shared.viewmodels.EventEditViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class SeriesEditTest {
    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private class Client(val demo: DemoGraphQlClient = DemoGraphQlClient()) : IGraphQlClient by demo {
        val sent = mutableListOf<Pair<String, JsonObject?>>()
        var failFor = emptySet<Long>()
        override suspend fun post(query: String, variables: JsonObject?): JsonElement {
            sent += query to variables
            if (query == ManagementGraphQl.UPDATE_EVENT_INSTANCE_MUTATION && failFor.any { "\"$it\"" in variables.toString() }) error("no rights")
            return demo.post(query, variables)
        }
        fun patches() = sent.filter { it.first == ManagementGraphQl.UPDATE_EVENT_INSTANCE_MUTATION }.map { it.second!!["input"]!!.jsonObject["patch"]!!.jsonObject }
    }

    private val client = Client()
    private val service = ManagementService(client, CacheService(), client.demo)
    private val start = Instant.fromEpochSeconds(Clock.System.now().epochSeconds) + 1.days

    private suspend fun series(count: Int, draft: EventDraft = EventDraft(name = "S")): List<SeriesDate> {
        val dates = List(count) { start + (7 * it).days }
        val ids = service.createEvent(draft, dates.map { EventOccurrence(LocalDate(2027, 1, 1), it.toString(), (it + 1.hours).toString()) }).ids
        client.sent.clear()
        return ids.zip(dates) { id, d -> SeriesDate(id, d.toString()) }
    }

    private suspend fun form(id: Long) = EventEditViewModel(service).also { vm -> vm.load(id); vm.state.first { it.isLoaded } }
    private suspend fun draft(d: SeriesDate) = assertNotNull(service.loadEventDraft(d.id))

    @Test
    fun followingDatesGetOnlyWhatWasChanged() = runTest {
        val s = series(3)
        val own = draft(s[2])
        service.updateEvent(s[2].id, own.copy(description = "own", capacity = 3), own)
        val vm = form(s[1].id)
        vm.updateDraft { it.copy(name = "Nový") }
        client.sent.clear()
        vm.save("")
        assertEquals(listOf(s[2].id), vm.state.first { it.followingToAsk.isNotEmpty() }.followingToAsk.map { it.id })
        assertTrue(client.patches().isEmpty())
        vm.confirmSave(withFollowing = true)
        assertNull(vm.state.first { it.savedInstanceId != null }.notSavedDates)
        assertEquals(listOf(setOf("name"), setOf("name")), client.patches().map { it.keys })
        assertEquals(listOf("S", "Nový", "Nový"), s.map { draft(it).name })
        assertEquals("own" to 3, draft(s[2]).let { it.description to it.capacity })
    }

    @Test
    fun onlyThisDateAndDismissLeaveTheOthersAlone() = runTest {
        val s = series(2)
        val vm = form(s[0].id)
        vm.updateDraft { it.copy(name = "Nový") }
        vm.save("")
        vm.state.first { it.followingToAsk.isNotEmpty() }
        vm.dismissSave()
        assertEquals("S", draft(s[0]).name)
        vm.save("")
        vm.state.first { it.followingToAsk.isNotEmpty() }
        vm.confirmSave(withFollowing = false)
        vm.state.first { it.savedInstanceId != null }
        assertEquals(listOf("Nový", "S"), s.map { draft(it).name })
    }

    @Test
    fun savingWithoutAChangeSendsNothing() = runTest {
        val s = series(2)
        val vm = form(s[0].id)
        vm.save("")
        vm.state.first { it.savedInstanceId != null }
        assertTrue(client.patches().isEmpty())
    }

    @Test
    fun failedFollowingDateIsNamedAndTheRestIsSaved() = runTest {
        val s = series(3)
        client.failFor = setOf(s[1].id)
        val vm = form(s[0].id)
        vm.updateDraft { it.copy(name = "Nový") }
        vm.save("")
        vm.state.first { it.followingToAsk.isNotEmpty() }
        vm.confirmSave(withFollowing = true)
        assertNotNull(vm.state.first { it.savedInstanceId != null }.notSavedDates)
        assertEquals(listOf("Nový", "S", "Nový"), s.map { draft(it).name })
    }

    @Test
    fun movedTimeKeepsTheLocalHourAcrossDaylightSaving() {
        val prague = TimeZone.of("Europe/Prague")
        // Tuesday 16 March 17:00-18:00 becomes Wednesday 18:30-20:00; summer time starts on 28 March 2027.
        val before = EventDraft(sinceIso = "2027-03-16T16:00:00Z", untilIso = "2027-03-16T17:00:00Z")
        val after = before.copy(sinceIso = "2027-03-17T17:30:00Z", untilIso = "2027-03-17T19:00:00Z")
        fun moved(draft: EventDraft) = ManagementGraphQl.followingPatch(ManagementGraphQl.changedPatch(draft, before), draft, before, SeriesDate(1, "2027-03-30T15:00:00Z"), prague)
            .let { p -> p["since"]!!.jsonPrimitive.content to p["until"]!!.jsonPrimitive.content }
        assertEquals("2027-03-31T16:30:00Z" to "2027-03-31T18:00:00Z", moved(after))
        assertEquals("2027-03-30T15:00:00Z" to "2027-03-30T17:00:00Z", moved(before.copy(untilIso = "2027-03-16T18:00:00Z")))
    }

    @Test
    fun trainersAndGroupsChangeOnFollowingDatesToo() = runTest {
        val s = series(2, EventDraft(name = "G", type = ManagedEventType.GROUP, trainerPersonIds = listOf("1"), cohortIds = listOf("1")))
        val vm = form(s[0].id)
        vm.toggleTrainer("2")
        vm.toggleCohort("1")
        vm.toggleCohort("2")
        vm.save("")
        vm.state.first { it.followingToAsk.isNotEmpty() }
        vm.confirmSave(withFollowing = true)
        vm.state.first { it.savedInstanceId != null }
        s.forEach { assertEquals(listOf("1", "2") to listOf("2"), draft(it).let { d -> d.trainerPersonIds to d.cohortIds }) }
        assertTrue(client.patches().isEmpty())
    }

    @Test
    fun cancellingAsksFirstAndRestoringOffersOnlyCancelledDates() = runTest {
        val s = series(3)
        val vm = ContentManagementViewModel(service)
        vm.ask(EventAction.CANCEL, s[0])
        assertEquals(2, vm.state.first { it.question != null }.question!!.following.size)
        assertTrue(client.patches().isEmpty())
        vm.confirm(withFollowing = true)
        assertEquals(ContentManagementEffect.EventCancelledChanged(true), vm.effects.first())
        assertEquals(listOf(true, true, true), s.map { draft(it).isCancelled })
        service.setEventsCancelled(listOf(s[2]), false)
        vm.ask(EventAction.RESTORE, s[0])
        assertEquals(listOf(s[1].id), vm.state.first { it.question != null }.question!!.following.map { it.id })
        vm.confirm(withFollowing = false)
        assertEquals(ContentManagementEffect.EventCancelledChanged(false), vm.effects.first())
        // Nothing left to choose from: restoring the last one happens right away.
        vm.ask(EventAction.RESTORE, s[1])
        assertEquals(ContentManagementEffect.EventCancelledChanged(false), vm.effects.first())
        assertEquals(listOf(false, false, false), s.map { draft(it).isCancelled })
    }

    // ---- announcements ----

    private suspend fun announcement(id: Long?) = AnnouncementEditViewModel(service).also { vm -> vm.load(id); vm.state.first { it.isLoaded } }

    @Test
    fun announcementCanBeScheduledWithAFileAndPublishedEarlier() = runTest {
        val vm = announcement(null)
        vm.updateDraft { it.copy(title = "A") }
        vm.setPublishLater(true)
        vm.setArchiveLater(true)
        vm.addAttachment(byteArrayOf(1), "application/pdf", "rozpis.pdf")
        vm.state.first { it.draft.attachments.isNotEmpty() && it.uploading == 0 }
        vm.save("<p>x</p>")
        val id = assertNotNull(vm.state.first { it.savedAnnouncementId != null }.savedAnnouncementId)

        val edit = announcement(id)
        val loaded = edit.state.value.draft
        assertTrue(edit.isFuture(loaded.scheduledSinceIso) && edit.isFuture(loaded.scheduledUntilIso))
        assertEquals(listOf("rozpis.pdf"), loaded.attachments.map { it.name })
        edit.setPublishLater(false)
        edit.save("<p>x</p>")
        edit.state.first { it.savedAnnouncementId != null }
        val published = assertNotNull(service.loadAnnouncementDraft(id))
        assertTrue(!edit.isFuture(published.scheduledSinceIso))
        assertEquals(1, published.attachments.size)
    }

    @Test
    fun removingAFileKeepsWhoTheAnnouncementIsFor() = runTest {
        val file = service.uploadAttachment(byteArrayOf(1), "image/png", "a.png")
        val id = service.createAnnouncement(AnnouncementDraft(title = "A", cohortIds = listOf("1", "2"), attachments = listOf(file)))
        val before = assertNotNull(service.loadAnnouncementDraft(id))
        client.sent.clear()
        service.updateAnnouncement(id, before.copy(attachments = emptyList()), before)
        val input = client.sent.single().second!!["input"]!!.jsonObject
        assertEquals(listOf("1", "2"), input["audiences"]!!.jsonArray.map { it.jsonObject["cohortId"]!!.jsonPrimitive.content })
        assertTrue(input["audiences"]!!.jsonArray.all { "id" in it.jsonObject })
        assertTrue(assertNotNull(service.loadAnnouncementDraft(id)).attachments.isEmpty())
    }

    @Test
    fun archivingBeforePublishingIsRefused() = runTest {
        val vm = announcement(null)
        vm.updateDraft { it.copy(title = "A", scheduledSinceIso = (start + 2.days).toString(), scheduledUntilIso = (start + 1.days).toString()) }
        vm.save("")
        assertNotNull(vm.state.value.validationError)
        assertNull(vm.state.value.savedAnnouncementId)
    }
}
