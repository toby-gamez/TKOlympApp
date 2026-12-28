package com.tkolymp.shared.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import com.tkolymp.shared.Logger
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.attendance.AttendanceRow
import com.tkolymp.shared.attendance.AttendanceStatus
import com.tkolymp.shared.attendance.ITrainerAttendanceService
import com.tkolymp.shared.attendance.PendingAttendanceEvent
import com.tkolymp.shared.management.IManagementService
import com.tkolymp.shared.utils.asJsonArrayOrNull
import com.tkolymp.shared.utils.asJsonObjectOrNull
import com.tkolymp.shared.utils.str
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlin.time.Clock

@Immutable
data class EventAttendanceState(
    /** Null when the user may not fill attendance here, the event has not started, or it could not be loaded. */
    val event: PendingAttendanceEvent? = null,
    /** Registration IDs whose save is in flight. */
    val saving: Set<String> = emptySet(),
    val saveFailed: Boolean = false,
) {
    val rowsById: Map<String, AttendanceRow> = event?.rows.orEmpty().associateBy { it.registrationId }
}

/**
 * Attendance of the one event shown on its detail screen, already filled values included. Offered to the event's own
 * trainers and, on every event, to administrators.
 */
class EventAttendanceViewModel(
    private val attendanceService: ITrainerAttendanceService = ServiceLocator.trainerAttendanceService,
    private val managementService: IManagementService = ServiceLocator.managementService,
    private val clock: Clock = Clock.System,
    private val saveScope: CoroutineScope = attendanceSaveScope(),
) : ViewModel() {
    private val _state = MutableStateFlow(EventAttendanceState())
    val state: StateFlow<EventAttendanceState> = _state.asStateFlow()

    private var loadRevision = 0
    /** Statuses set since the running load was sent; its response may predate them. */
    private var localChanges = emptyMap<String, AttendanceStatus>()
    private var localNotes = emptyMap<String, String?>()

    suspend fun load(eventId: Long, eventJson: JsonObject?) {
        val revision = ++loadRevision
        localChanges = localChanges.filterKeys { it in _state.value.saving }
        localNotes = localNotes.filterKeys { it in _state.value.saving }
        try {
            val trainerIds = eventJson?.get("eventTrainersList").asJsonArrayOrNull().orEmpty()
                .mapNotNull { t -> t.asJsonObjectOrNull()?.let { it.str("personId") ?: it["person"].asJsonObjectOrNull()?.str("id") } }
            val allowed = eventJson != null && managementService.getPermissions().canEditEvent(trainerIds, emptyList())
            val event = if (allowed) attendanceService.fetchEventAttendance(eventId, clock.now()) else null
            if (revision != loadRevision) return
            _state.update { s ->
                s.copy(event = event?.let { withNotes(TrainerAttendanceLogic.withStatus(listOf(it), localChanges).first(), localNotes) })
            }
        } catch (e: CancellationException) {
            throw e
        } catch (ex: Exception) {
            // The registrations stay readable without attendance; what was already loaded is kept.
            Logger.d("EventAttendanceViewModel", "load $eventId failed: ${ex.message}")
        }
    }

    fun setStatus(registrationId: String, status: AttendanceStatus) = save(listOf(registrationId), status)

    /** Saves the trainer's note on one person's attendance; blank removes it. The status stays. */
    fun setNote(registrationId: String, text: String) {
        val row = _state.value.rowsById[registrationId] ?: return
        val note = text.trim().ifEmpty { null }
        if (note == row.note || registrationId in _state.value.saving) return
        applyNote(registrationId, note) { it.copy(saving = it.saving + registrationId) }
        saveScope.launch {
            val failed = attendanceService.setAttendances(listOf(registrationId), row.status, mapOf(registrationId to note)) { id -> _state.update { it.copy(saving = it.saving - id) } }
            if (failed.isNotEmpty()) applyNote(registrationId, row.note) { it.copy(saveFailed = true) }
        }
    }

    private fun applyNote(id: String, note: String?, also: (EventAttendanceState) -> EventAttendanceState) {
        localNotes = localNotes + (id to note)
        _state.update { s -> also(s.copy(event = s.event?.let { withNotes(it, mapOf(id to note)) })) }
    }

    private fun withNotes(event: PendingAttendanceEvent, notes: Map<String, String?>): PendingAttendanceEvent =
        if (notes.isEmpty()) event
        else event.copy(rows = event.rows.map { if (it.registrationId in notes) it.copy(note = notes[it.registrationId]) else it })

    /** Sets everyone still unfilled to attended; people already marked keep their value. */
    fun markRestAttended() =
        save(TrainerAttendanceLogic.pendingIds(listOfNotNull(_state.value.event)), AttendanceStatus.ATTENDED)

    fun dismissSaveError() = _state.update { it.copy(saveFailed = false) }

    private fun save(ids: List<String>, status: AttendanceStatus) {
        val before = _state.value
        val todo = ids.distinct().filter { it !in before.saving && it in before.rowsById }
        if (todo.isEmpty()) return
        apply(todo.associateWith { status }) { it.copy(saving = it.saving + todo) }
        saveScope.launch {
            val failed = attendanceService.setAttendances(todo, status, todo.associateWith { before.rowsById.getValue(it).note }) { id -> _state.update { it.copy(saving = it.saving - id) } }
            if (failed.isNotEmpty()) {
                apply(failed.associateWith { before.rowsById.getValue(it).status }) { it.copy(saveFailed = true) }
            }
        }
    }

    private fun apply(changes: Map<String, AttendanceStatus>, also: (EventAttendanceState) -> EventAttendanceState) {
        localChanges = localChanges + changes
        _state.update { s -> also(s.copy(event = s.event?.let { TrainerAttendanceLogic.withStatus(listOf(it), changes).first() })) }
    }
}
