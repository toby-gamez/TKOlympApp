package com.tkolymp.tkolympapp

import com.tkolymp.shared.management.AnnouncementDraft
import com.tkolymp.shared.management.EventConflict
import com.tkolymp.shared.management.EventDraft
import com.tkolymp.shared.management.IManagementService
import com.tkolymp.shared.management.ManagementOptions
import com.tkolymp.shared.management.UserPermissions
import com.tkolymp.shared.viewmodels.EventConflictsViewModel
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class FakeConflictsManagement(private val permissions: UserPermissions) : IManagementService {
    var conflictCalls = 0
    override suspend fun getPermissions(forceRefresh: Boolean) = permissions
    override suspend fun getEventConflicts(startIso: String, endIso: String): List<EventConflict> {
        conflictCalls++
        return emptyList()
    }
    override suspend fun getOptions(forceRefresh: Boolean): ManagementOptions = error("unused")
    override suspend fun loadEventDraft(instanceId: Long): EventDraft? = error("unused")
    override suspend fun createEvent(draft: EventDraft, occurrences: List<com.tkolymp.shared.management.EventOccurrence>): com.tkolymp.shared.management.CreatedEvents = error("unused")
    override suspend fun updateEvent(instanceId: Long, draft: EventDraft, original: EventDraft, following: List<com.tkolymp.shared.management.SeriesDate>) = error("unused")
    override suspend fun setEventsCancelled(events: List<com.tkolymp.shared.management.SeriesDate>, cancelled: Boolean) = error("unused")
    override suspend fun deleteEvent(instanceId: Long) = error("unused")
    override suspend fun loadAnnouncementDraft(id: Long): AnnouncementDraft? = error("unused")
    override suspend fun createAnnouncement(draft: AnnouncementDraft): Long = error("unused")
    override suspend fun updateAnnouncement(id: Long, draft: AnnouncementDraft, original: AnnouncementDraft) = error("unused")
    override suspend fun uploadAttachment(bytes: ByteArray, contentType: String, fileName: String) = error("unused")
    override suspend fun deleteAnnouncement(id: Long) = error("unused")
}

class EventConflictsViewModelTest {
    // The entry is offered to trainers and admins (UserPermissions.canManage); the screen must load for both.
    @Test fun trainerWithoutAdminRightsLoadsConflicts() = runTest {
        val service = FakeConflictsManagement(UserPermissions(isTrainer = true))
        val vm = EventConflictsViewModel(service).also { it.load() }
        assertNull(vm.state.value.error)
        assertTrue(vm.state.value.isLoaded)
        assertEquals(1, service.conflictCalls)
    }

    @Test fun adminWithoutTrainerRoleLoadsConflicts() = runTest {
        val vm = EventConflictsViewModel(FakeConflictsManagement(UserPermissions(isAdmin = true))).also { it.load() }
        assertNull(vm.state.value.error)
        assertTrue(vm.state.value.isLoaded)
    }

    @Test fun memberGetsAnErrorWithoutQuerying() = runTest {
        val service = FakeConflictsManagement(UserPermissions())
        val vm = EventConflictsViewModel(service).also { it.load() }
        assertNotNull(vm.state.value.error)
        assertEquals(0, service.conflictCalls)
    }
}
