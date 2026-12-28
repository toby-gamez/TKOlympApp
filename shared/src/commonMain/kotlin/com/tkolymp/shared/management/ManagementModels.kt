package com.tkolymp.shared.management

import kotlinx.serialization.Serializable

/**
 * What the logged-in user may manage. Trainers manage their own events and announcements,
 * administrators manage everything in the club. The server enforces the same rules through
 * row-level security, so this only decides which actions the UI offers.
 */
@Serializable
data class UserPermissions(
    val userId: String? = null,
    val personIds: Set<String> = emptySet(),
    val isTrainer: Boolean = false,
    val isAdmin: Boolean = false,
) {
    val canManage: Boolean get() = isTrainer || isAdmin

    /** An event is "own" when one of the user's persons trains or manages it. */
    fun canEditEvent(trainerPersonIds: Collection<String>, managerPersonIds: Collection<String>): Boolean {
        if (isAdmin) return true
        if (!isTrainer) return false
        return trainerPersonIds.any { it in personIds } || managerPersonIds.any { it in personIds }
    }

    fun canEditAnnouncement(authorId: String?): Boolean {
        if (isAdmin) return true
        if (!isTrainer) return false
        return authorId != null && authorId == userId
    }

    companion object {
        val NONE = UserPermissions()
    }
}

/** Mirrors the backend `EventType` enum. */
enum class ManagedEventType { LESSON, GROUP, CAMP, RESERVATION, HOLIDAY }

/** Mirrors the backend `AnnouncementStatus` enum; its SCHEDULED is a published announcement with a future start here. */
enum class ManagedAnnouncementStatus { PUBLISHED, DRAFT, ARCHIVED }

@Serializable
data class ManagementOption(val id: String, val name: String, val colorRgb: String? = null)

@Serializable
data class ManagementOptions(
    val trainers: List<ManagementOption> = emptyList(),
    val cohorts: List<ManagementOption> = emptyList(),
    val locations: List<ManagementOption> = emptyList(),
    /** Club setting: new events start with registration locked. */
    val lockEventsByDefault: Boolean = false,
)

/**
 * Editable fields of a single event instance. [sinceIso]/[untilIso] are ISO-8601 instants.
 */
data class EventDraft(
    val name: String = "",
    val type: ManagedEventType = ManagedEventType.LESSON,
    val sinceIso: String = "",
    val untilIso: String = "",
    val locationId: String? = null,
    val locationText: String = "",
    val capacity: Int? = null,
    val isVisible: Boolean = true,
    val isPublic: Boolean = false,
    val isLocked: Boolean = false,
    /** [isLocked] as loaded from the server; null for a new event. */
    val wasLocked: Boolean? = null,
    val enableNotes: Boolean = false,
    val isCancelled: Boolean = false,
    val description: String = "",
    val trainerPersonIds: List<String> = emptyList(),
    val cohortIds: List<String> = emptyList(),
    /** Raw `TrainingDiscipline` names (STANDARD, LATIN, CONDITIONING). */
    val disciplines: List<String> = emptyList(),
)

/** One event of a series. */
data class SeriesDate(val id: Long, val sinceIso: String, val isCancelled: Boolean = false)

/** What [IManagementService.createEvent] made; [withoutDescription] counts events whose description was not saved. */
data class CreatedEvents(val ids: List<Long>, val withoutDescription: Int = 0)

data class AnnouncementDraft(
    val title: String = "",
    val body: String = "",
    val isSticky: Boolean = false,
    val status: ManagedAnnouncementStatus = ManagedAnnouncementStatus.PUBLISHED,
    val cohortIds: List<String> = emptyList(),
    /** When it is (or was) published; null publishes right away. */
    val scheduledSinceIso: String? = null,
    /** When it moves to the archive by itself; null never. */
    val scheduledUntilIso: String? = null,
    val attachments: List<AnnouncementFile> = emptyList(),
    /** Everyone it is shown to as stored, roles included; sent back unchanged when editing. */
    val audiences: List<AnnouncementAudience> = emptyList(),
)

data class AnnouncementFile(val id: String, val name: String)

data class AnnouncementAudience(val id: String, val cohortId: String?, val role: String?)

data class ConflictEvent(val id: Long, val name: String?, val since: String?, val until: String?)

/** Two overlapping events of the same person. */
data class EventConflict(val personId: String, val personName: String?, val first: ConflictEvent, val second: ConflictEvent)
