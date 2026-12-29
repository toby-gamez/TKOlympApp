package com.tkolymp.shared.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import com.tkolymp.shared.Logger
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.attendance.AttendanceStatus
import com.tkolymp.shared.attendance.ITrainerAttendanceService
import com.tkolymp.shared.attendance.PendingAttendanceEvent
import com.tkolymp.shared.attendance.TrainerSeasonSummary
import com.tkolymp.shared.management.IManagementService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant
import com.tkolymp.shared.utils.systemTimeZone

/** The events of one day that still need attendance, newest day first. */
@Immutable
data class AttendanceDay(val date: LocalDate, val events: List<PendingAttendanceEvent>) {
    val pendingCount: Int get() = events.sumOf { it.pendingCount }
    /** Unfilled attendance in this day's lessons: what "everyone attended" for the day would set. */
    val pendingLessonCount: Int get() = events.filter { it.isLesson }.sumOf { it.pendingCount }
}

@Immutable
data class TrainerAttendanceState(
    val isTrainer: Boolean = false,
    val events: List<PendingAttendanceEvent> = emptyList(),
    val days: List<AttendanceDay> = emptyList(),
    /** Registration IDs whose save is in flight. */
    val saving: Set<String> = emptySet(),
    val saveFailed: Boolean = false,
    /** Season totals for the trainer; null while unknown or when the server does not answer. */
    val summary: TrainerSeasonSummary? = null,
    /** Unfilled people per event id when the screen loaded; decides which rows a big event folds away. */
    val initialPending: Map<Long, Int> = emptyMap(),
    /** When [events] were loaded; the overview banner judges "ended" by it. */
    val loadedAt: Instant? = null,
    override val isLoading: Boolean = false,
    override val error: AppError? = null,
) : ViewModelState {
    /**
     * Events that ended with attendance still unfilled; this drives the overview banner. Trainings in progress are
     * already on the attendance screen, but they don't nag on the overview until they end.
     */
    private val overdueEvents: List<PendingAttendanceEvent>
        get() = loadedAt?.let { at -> events.filter { it.pendingCount > 0 && it.hasEnded(at) } }.orEmpty()
    val pendingEventCount: Int get() = overdueEvents.size
    val pendingPeopleCount: Int get() = overdueEvents.sumOf { it.pendingCount }
}

/**
 * Scope for attendance saves. Deliberately not the view model's: a bulk save sends one request per person and has to
 * finish even when the trainer leaves the screen in the middle of it.
 */
internal fun attendanceSaveScope() = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

/** Saves [ids] one by one, reporting each finished one to [onDone]; returns the ones the server did not accept. */
internal suspend fun ITrainerAttendanceService.setAttendances(
    ids: List<String>,
    status: AttendanceStatus,
    notes: Map<String, String?>,
    onDone: (String) -> Unit,
): List<String> = ids.filter { id ->
    val failed = try {
        setAttendance(id, status, notes[id])
        false
    } catch (e: CancellationException) {
        throw e
    } catch (ex: Exception) {
        Logger.d("TrainerAttendance", "setAttendance $id failed: ${ex.message}")
        true
    }
    onDone(id)
    failed
}

object TrainerAttendanceLogic {
    fun dayOf(event: PendingAttendanceEvent, tz: TimeZone): LocalDate? =
        event.since?.let { runCatching { Instant.parse(it) }.getOrNull() }?.toLocalDateTime(tz)?.date

    fun groupByDay(events: List<PendingAttendanceEvent>, tz: TimeZone): List<AttendanceDay> =
        events.groupBy { dayOf(it, tz) }
            .mapNotNull { (d, evs) -> d?.let { AttendanceDay(it, evs.sortedBy { e -> e.since }) } }
            .sortedByDescending { it.date }

    fun withStatus(events: List<PendingAttendanceEvent>, changes: Map<String, AttendanceStatus>): List<PendingAttendanceEvent> =
        if (changes.isEmpty()) events
        else events.map { e ->
            if (e.rows.none { it.registrationId in changes }) e
            else e.copy(rows = e.rows.map { r -> changes[r.registrationId]?.let { r.copy(status = it) } ?: r })
        }

    /**
     * Unfilled people first, each part in server order. Applied once per load only: a row the trainer just filled
     * stays where it is instead of jumping away under their finger.
     */
    fun pendingFirst(events: List<PendingAttendanceEvent>): List<PendingAttendanceEvent> =
        events.map { e ->
            if (e.rows.zipWithNext().none { (a, b) -> a.status != AttendanceStatus.UNKNOWN && b.status == AttendanceStatus.UNKNOWN }) e
            else e.copy(rows = e.rows.sortedBy { it.status != AttendanceStatus.UNKNOWN })
        }

    /** Events with more people than this can fold. */
    const val FOLD_MIN_ROWS = 12
    /** Folding is only worth a "show all" row when it hides at least this many people. */
    const val FOLD_MIN_HIDDEN = 5

    /**
     * How many leading rows a big event shows while folded, or null when it is shown whole. Rows are ordered
     * [pendingFirst] at load, so the visible ones are the people who were unfilled then; the rest were already filled
     * in. Based on the load, not the live status, so a row the trainer just filled does not vanish.
     */
    fun foldedRowCount(event: PendingAttendanceEvent, initiallyPending: Int?): Int? {
        val shown = initiallyPending ?: return null
        return shown.takeIf { event.rows.size > FOLD_MIN_ROWS && event.rows.size - shown >= FOLD_MIN_HIDDEN }
    }

    /** Unfilled registration IDs of [events]. */
    fun pendingIds(events: List<PendingAttendanceEvent>): List<String> =
        events.flatMap { e -> e.rows.filter { it.status == AttendanceStatus.UNKNOWN }.map { it.registrationId } }
}

class TrainerAttendanceViewModel(
    private val attendanceService: ITrainerAttendanceService = ServiceLocator.trainerAttendanceService,
    private val managementService: IManagementService = ServiceLocator.managementService,
    private val clock: Clock = Clock.System,
    private val timeZone: TimeZone = systemTimeZone(),
    private val saveScope: CoroutineScope = attendanceSaveScope(),
) : ViewModel() {
    private val _state = MutableStateFlow(TrainerAttendanceState())
    val state: StateFlow<TrainerAttendanceState> = _state.asStateFlow()

    private var loadRevision = 0

    suspend fun load(forceRefresh: Boolean = false) {
        val revision = ++loadRevision
        _state.update { it.copy(isLoading = true, error = null) }
        try {
            val permissions = managementService.getPermissions(forceRefresh)
            if (!permissions.isTrainer || permissions.personIds.isEmpty()) {
                if (revision == loadRevision) _state.value = TrainerAttendanceState(isTrainer = false)
                return
            }
            val now = clock.now()
            val today = now.toLocalDateTime(timeZone).date
            val since = SeasonSelection.current(today).start.atStartOfDayIn(timeZone)
            val events = TrainerAttendanceLogic.pendingFirst(
                attendanceService.fetchPendingEvents(permissions.personIds, since.toString(), now.toString(), now, forceRefresh)
            )
            val summary = try {
                attendanceService.fetchSeasonSummary(permissions.personIds, since.toString(), now.toString())
            } catch (e: CancellationException) { throw e } catch (ex: Exception) {
                Logger.d("TrainerAttendanceViewModel", "season summary failed: ${ex.message}")
                null
            }
            if (revision != loadRevision) return
            _state.update {
                it.copy(
                    summary = summary,
                    isTrainer = true,
                    events = events,
                    days = TrainerAttendanceLogic.groupByDay(events, timeZone),
                    initialPending = events.associate { e -> e.id to e.pendingCount },
                    loadedAt = now,
                    isLoading = false,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (ex: Exception) {
            Logger.d("TrainerAttendanceViewModel", "load failed: ${ex.message}")
            if (revision != loadRevision) return
            _state.update { it.copy(isLoading = false, error = AppError.network(ex.message, ex)) }
        }
    }

    fun setStatus(registrationId: String, status: AttendanceStatus) = save(listOf(registrationId), status)

    /**
     * Sets everyone still unfilled in one event to attended. Any event type: in a big group the trainer marks the
     * absent few and then the rest (the screen confirms this for non-lessons first).
     */
    fun markEventAttended(eventId: Long) =
        save(TrainerAttendanceLogic.pendingIds(_state.value.events.filter { it.id == eventId }), AttendanceStatus.ATTENDED)

    /** Marks every unfilled attendance in the lessons of [date]; other event types on that day are left alone. */
    fun markDayAttended(date: LocalDate) =
        save(
            TrainerAttendanceLogic.pendingIds(_state.value.days.firstOrNull { it.date == date }?.events.orEmpty().filter { it.isLesson }),
            AttendanceStatus.ATTENDED
        )

    fun dismissSaveError() = _state.update { it.copy(saveFailed = false) }

    /** Optimistically applies [status] to [ids], saves them one by one and reverts the ones the server rejects. */
    private fun save(ids: List<String>, status: AttendanceStatus) {
        val todo = ids.filterNot { it in _state.value.saving }.distinct()
        if (todo.isEmpty()) return
        val previous = _state.value.events.flatMap { it.rows }.filter { it.registrationId in todo }.associate { it.registrationId to it.status }
        val notes = _state.value.events.flatMap { it.rows }.associate { it.registrationId to it.note }
        applyChanges(todo.associateWith { status }, savingAdd = todo.toSet())
        saveScope.launch {
            val failed = attendanceService.setAttendances(todo, status, notes) { id -> _state.update { it.copy(saving = it.saving - id) } }
                .mapNotNull { id -> previous[id]?.let { id to it } }.toMap()
            if (failed.isNotEmpty()) {
                applyChanges(failed, savingAdd = emptySet())
                _state.update { it.copy(saveFailed = true) }
            }
        }
    }

    private fun applyChanges(changes: Map<String, AttendanceStatus>, savingAdd: Set<String>) {
        _state.update {
            val events = TrainerAttendanceLogic.withStatus(it.events, changes)
            it.copy(events = events, days = TrainerAttendanceLogic.groupByDay(events, timeZone), saving = it.saving + savingAdd)
        }
    }
}
