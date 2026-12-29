package com.tkolymp.tkolympapp

import androidx.lifecycle.ViewModelStore
import com.tkolymp.shared.attendance.AttendanceRow
import com.tkolymp.shared.attendance.AttendanceStatus
import com.tkolymp.shared.attendance.ITrainerAttendanceService
import com.tkolymp.shared.attendance.PendingAttendanceEvent
import com.tkolymp.shared.attendance.TrainerAttendanceParser
import com.tkolymp.shared.attendance.TrainerAttendanceService
import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.demo.DemoGraphQlClient
import com.tkolymp.shared.json.AppJson
import com.tkolymp.shared.management.IManagementService
import com.tkolymp.shared.management.ManagementService
import com.tkolymp.shared.management.UserPermissions
import com.tkolymp.shared.viewmodels.EventAttendanceViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class EventAttendanceViewModelTest {
    private val eventJson = AppJson.parseToJsonElement("""{"eventTrainersList":[{"id":"9","personId":"7"}]}""").jsonObject

    private class FakeAttendance(vararg rows: Pair<String, AttendanceStatus>) : ITrainerAttendanceService {
        val event = PendingAttendanceEvent(1, "E", "GROUP", null, null, null, rows.map { AttendanceRow(it.first, it.first, it.second, note = "n" + it.first) })
        val notes = mutableMapOf<String, String?>()
        val saved = mutableListOf<Pair<String, AttendanceStatus>>()
        var rejected = emptySet<String>()
        var saveGate: CompletableDeferred<Unit>? = null
        var loadGate: CompletableDeferred<Unit>? = null
        var loads = 0
        override suspend fun fetchPendingEvents(trainerPersonIds: Collection<String>, sinceIso: String, untilIso: String, now: Instant, forceRefresh: Boolean) =
            emptyList<PendingAttendanceEvent>()
        override suspend fun fetchEventAttendance(eventId: Long, now: Instant): PendingAttendanceEvent? {
            loads++; loadGate?.await(); return event
        }
        override suspend fun setAttendance(registrationId: String, status: AttendanceStatus, note: String?) {
            saveGate?.await()
            check(registrationId !in rejected)
            saved += registrationId to status
            notes[registrationId] = note
        }
    }

    private fun permissions(p: UserPermissions): IManagementService =
        object : IManagementService by ManagementService(DemoGraphQlClient(), CacheService()) {
            override suspend fun getPermissions(forceRefresh: Boolean) = p
        }

    private val ownTrainer = UserPermissions(personIds = setOf("7"), isTrainer = true)

    private fun TestScope.vm(service: ITrainerAttendanceService, p: UserPermissions = ownTrainer) =
        EventAttendanceViewModel(service, permissions(p), Clock.System, CoroutineScope(coroutineContext))

    @Test
    fun onlyOwnTrainerAndAdminMayFill() = runTest {
        suspend fun offered(p: UserPermissions): Boolean {
            val service = FakeAttendance("1" to AttendanceStatus.UNKNOWN)
            val vm = vm(service, p)
            vm.load(1, eventJson)
            assertEquals(if (vm.state.value.event != null) 1 else 0, service.loads)
            return vm.state.value.event != null
        }
        assertTrue(offered(ownTrainer))
        assertTrue(offered(UserPermissions(personIds = setOf("8"), isAdmin = true)))
        assertTrue(!offered(UserPermissions(personIds = setOf("8"), isTrainer = true)))
        assertTrue(!offered(UserPermissions(personIds = setOf("7"))))
    }

    @Test
    fun restAttendedKeepsPeopleAlreadyMarked() = runTest {
        val service = FakeAttendance("1" to AttendanceStatus.UNKNOWN, "2" to AttendanceStatus.NOT_EXCUSED, "3" to AttendanceStatus.UNKNOWN)
        val vm = vm(service)
        vm.load(1, eventJson)
        vm.markRestAttended()
        advanceUntilIdle()
        assertEquals(listOf("1" to AttendanceStatus.ATTENDED, "3" to AttendanceStatus.ATTENDED), service.saved)
        assertEquals(AttendanceStatus.NOT_EXCUSED, vm.state.value.rowsById["2"]?.status)
        assertTrue(vm.state.value.saving.isEmpty())
    }

    @Test
    fun noteAndStatusNeverOverwriteEachOther() = runTest {
        val service = FakeAttendance("1" to AttendanceStatus.ATTENDED, "2" to AttendanceStatus.UNKNOWN)
        val vm = vm(service)
        vm.load(1, eventJson)
        vm.setStatus("2", AttendanceStatus.ATTENDED)
        vm.setNote("1", "  přišel pozdě ")
        advanceUntilIdle()
        assertEquals("n2", service.notes["2"])
        assertEquals("přišel pozdě" to AttendanceStatus.ATTENDED, service.notes["1"] to service.saved.last().second)
        vm.setNote("1", " ")
        advanceUntilIdle()
        assertEquals(null, vm.state.value.rowsById["1"]?.note)
        service.rejected = setOf("2")
        vm.setNote("2", "x")
        advanceUntilIdle()
        assertEquals("n2", vm.state.value.rowsById["2"]?.note)
        assertTrue(vm.state.value.saveFailed)
    }

    @Test
    fun rejectedSaveRevertsOnlyThatPerson() = runTest {
        val service = FakeAttendance("1" to AttendanceStatus.UNKNOWN, "2" to AttendanceStatus.UNKNOWN).apply { rejected = setOf("1") }
        val vm = vm(service)
        vm.load(1, eventJson)
        vm.markRestAttended()
        advanceUntilIdle()
        assertTrue(vm.state.value.saveFailed)
        assertEquals(AttendanceStatus.UNKNOWN, vm.state.value.rowsById["1"]?.status)
        assertEquals(AttendanceStatus.ATTENDED, vm.state.value.rowsById["2"]?.status)
    }

    @Test
    fun bulkSaveFinishesAfterTheScreenIsClosed() = runTest {
        val service = FakeAttendance("1" to AttendanceStatus.UNKNOWN, "2" to AttendanceStatus.UNKNOWN).apply { saveGate = CompletableDeferred() }
        val vm = vm(service)
        val store = ViewModelStore().apply { put("vm", vm) }
        vm.load(1, eventJson)
        vm.markRestAttended()
        testScheduler.runCurrent()
        store.clear()
        service.saveGate?.complete(Unit)
        advanceUntilIdle()
        assertEquals(2, service.saved.size)
    }

    @Test
    fun reloadDoesNotOverwriteAStatusSetMeanwhile() = runTest {
        val service = FakeAttendance("1" to AttendanceStatus.UNKNOWN)
        val vm = vm(service)
        vm.load(1, eventJson)
        service.loadGate = CompletableDeferred()
        launch { vm.load(1, eventJson) }
        testScheduler.runCurrent()
        vm.setStatus("1", AttendanceStatus.ATTENDED)
        testScheduler.runCurrent()
        service.loadGate?.complete(Unit)
        advanceUntilIdle()
        assertEquals(AttendanceStatus.ATTENDED, vm.state.value.rowsById["1"]?.status)
    }

    @Test
    fun attendanceIsOfferedOnlyOnceTheEventStarted() {
        val e = AppJson.parseToJsonElement("""{"id":"1","since":"2026-12-05T10:00:00Z","isCancelled":false,"registrationsList":[]}""").jsonObject
        assertNull(TrainerAttendanceParser.parseStarted(e, Instant.parse("2026-12-05T09:59:00Z")))
        assertNotNull(TrainerAttendanceParser.parseStarted(e, Instant.parse("2026-12-05T10:00:00Z")))
    }

    @Test
    fun filledEventStaysEditable() = runTest {
        val now = Clock.System.now()
        val service = TrainerAttendanceService(DemoGraphQlClient(), CacheService())
        val event = service.fetchPendingEvents(listOf("1"), (now - 60.days).toString(), now.toString(), now).first()
        event.rows.forEach { service.setAttendance(it.registrationId, AttendanceStatus.ATTENDED, null) }
        val reloaded = assertNotNull(service.fetchEventAttendance(event.id, now))
        assertEquals(event.rows.size, reloaded.rows.count { it.status == AttendanceStatus.ATTENDED })
    }
}
