package com.tkolymp.tkolympapp

import com.tkolymp.shared.attendance.AttendanceStatus
import com.tkolymp.shared.attendance.TrainerAttendanceService
import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.demo.DemoGraphQlClient
import com.tkolymp.shared.management.AnnouncementDraft
import com.tkolymp.shared.management.EventDraft
import com.tkolymp.shared.management.ManagementService
import com.tkolymp.shared.management.ManagedEventType
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

class DemoGraphQlClientTest {
    private val client = DemoGraphQlClient()
    private val cache = CacheService()
    private val management = ManagementService(client, cache)
    private val attendance = TrainerAttendanceService(client, cache)
    private val now = Clock.System.now()

    @Test
    fun loggedInUserIsTrainerNotAdmin() = runTest {
        val p = management.getPermissions()
        assertTrue(p.isTrainer)
        assertTrue(!p.isAdmin)
        assertTrue(p.canEditEvent(listOf("1"), emptyList()))
    }

    @Test
    fun attendanceWaitsAndCanBeFilled() = runTest {
        suspend fun pending() = attendance.fetchPendingEvents(listOf("1"), (now - 60.days).toString(), now.toString(), now, forceRefresh = true)
        val before = pending()
        val event = before.first()
        event.rows.filter { it.status == AttendanceStatus.UNKNOWN }.forEach { attendance.setAttendance(it.registrationId, AttendanceStatus.ATTENDED, null) }
        assertEquals(before.size - 1, pending().size)
        assertTrue(assertNotNull(attendance.fetchSeasonSummary(listOf("1"), (now - 60.days).toString(), now.toString())).lessonCount > 0)
    }

    @Test
    fun eventCanBeCreatedEditedAndDeleted() = runTest {
        val since = now + 2.days
        val id = management.createEvent(EventDraft(name = "Zkouška", type = ManagedEventType.GROUP, sinceIso = since.toString(), untilIso = (since + 1.hours).toString(),
            locationId = "1", description = "Popis", trainerPersonIds = listOf("1"), cohortIds = listOf("2"))).ids.single()
        val draft = assertNotNull(management.loadEventDraft(id))
        assertEquals("Popis", draft.description)
        assertEquals(listOf("2"), draft.cohortIds)
        management.updateEvent(id, draft.copy(name = "Nový název", isLocked = true), draft)
        assertEquals("Nový název" to true, management.loadEventDraft(id)?.let { it.name to it.isLocked })
        management.deleteEvent(id)
        assertNull(management.loadEventDraft(id))
    }

    @Test
    fun announcementCanBeCreatedEditedAndDeleted() = runTest {
        val id = management.createAnnouncement(AnnouncementDraft(title = "Ahoj", body = "<p>Text</p>", cohortIds = listOf("1")))
        val draft = assertNotNull(management.loadAnnouncementDraft(id))
        management.updateAnnouncement(id, draft.copy(title = "Nový"), draft)
        assertEquals("Nový", management.loadAnnouncementDraft(id)?.title)
        management.deleteAnnouncement(id)
        assertNull(management.loadAnnouncementDraft(id))
    }

    @Test
    fun conflictsAreFound() = runTest {
        assertTrue(management.getEventConflicts(now.toString(), (now + 21.days).toString()).any { it.personId == "101" })
    }
}
