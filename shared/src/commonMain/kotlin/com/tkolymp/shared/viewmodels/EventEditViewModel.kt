package com.tkolymp.shared.viewmodels

import com.tkolymp.shared.management.SeriesDate
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.management.EventDraft
import com.tkolymp.shared.management.EventOccurrence
import com.tkolymp.shared.management.EventRecurrence
import com.tkolymp.shared.management.EventRepeat
import com.tkolymp.shared.management.IManagementService
import com.tkolymp.shared.management.ManagementOptions
import com.tkolymp.shared.management.UserPermissions
import com.tkolymp.shared.utils.parseToLocal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import com.tkolymp.shared.utils.systemTimeZone

@Immutable
data class EventEditState(
    val instanceId: Long? = null,
    /** [EventDraft.description] holds the stored HTML used to seed the rich-text editor. */
    val draft: EventDraft = EventDraft(),
    val capacityText: String = "",
    /** The place is typed in instead of picked from the club's halls. */
    val isOtherLocation: Boolean = false,
    /** Repetition; offered only when creating. */
    val repeat: EventRepeat = EventRepeat.NONE,
    val repeatUntil: LocalDate? = null,
    /** Every date of the repetition, left-out ones included; empty without repetition. */
    val occurrences: List<EventOccurrence> = emptyList(),
    val skippedDates: Set<LocalDate> = emptySet(),
    val options: ManagementOptions = ManagementOptions(),
    val permissions: UserPermissions = UserPermissions.NONE,
    val isSaving: Boolean = false,
    val validationError: String? = null,
    /** True once the form data (and the stored HTML for the editor) has been loaded. */
    val isLoaded: Boolean = false,
    /** Set once a save succeeded; the screen navigates away. */
    val savedInstanceId: Long? = null,
    /** Events that were created but whose description could not be saved. */
    val withoutDescription: Int = 0,
    /** Later dates of the edited series while the user is asked whether to change them too. */
    val followingToAsk: List<SeriesDate> = emptyList(),
    /** Dates of the series that kept their old values although the event itself was saved. */
    val notSavedDates: String? = null,
    override val isLoading: Boolean = false,
    override val error: AppError? = null,
) : ViewModelState {
    val isEditing: Boolean get() = instanceId != null
    val chosenOccurrences: List<EventOccurrence> get() = occurrences.filter { it.date !in skippedDates }
    val start: LocalDateTime? get() = parseToLocal(draft.sinceIso)
    val end: LocalDateTime? get() = parseToLocal(draft.untilIso)
}

class EventEditViewModel(
    private val service: IManagementService = ServiceLocator.managementService,
    private val timeZone: TimeZone = systemTimeZone(),
    private val clock: Clock = Clock.System,
) : ViewModel() {
    private val _state = MutableStateFlow(EventEditState())
    val state: StateFlow<EventEditState> = _state.asStateFlow()

    private var loadedFor: Long? = null
    private var loaded = false
    private var original: EventDraft? = null
    private var toSave: EventDraft? = null

    /** Loads the form; [instanceId] null means creating a new event. Repeated calls are no-ops. */
    fun load(instanceId: Long?) {
        if (loaded && loadedFor == instanceId) return
        loaded = true
        loadedFor = instanceId
        _state.value = EventEditState(instanceId = instanceId, isLoading = true)
        viewModelScope.launch {
            try {
                val permissions = service.getPermissions()
                val options = try { service.getOptions() } catch (e: CancellationException) { throw e } catch (_: Exception) { ManagementOptions() }
                val draft = if (instanceId != null) {
                    service.loadEventDraft(instanceId)
                        ?: throw IllegalStateException(AppStrings.current.errorMessages.errorLoadingEvent)
                } else {
                    newDraft(permissions, options)
                }
                original = draft
                _state.value = _state.value.copy(
                    draft = draft,
                    capacityText = draft.capacity?.toString().orEmpty(),
                    isOtherLocation = draft.locationText.isNotBlank(),
                    options = options,
                    isLoaded = true,
                    permissions = permissions,
                    isLoading = false,
                )
            } catch (e: CancellationException) { throw e } catch (ex: Exception) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    error = AppError.generic(ex.message ?: AppStrings.current.errorMessages.errorLoading, ex),
                )
            }
        }
    }

    fun updateDraft(transform: (EventDraft) -> EventDraft) {
        _state.value = withOccurrences(_state.value.copy(draft = transform(_state.value.draft), validationError = null))
    }

    fun selectLocation(id: String) {
        updateDraft { it.copy(locationId = id, locationText = "") }
        _state.value = _state.value.copy(isOtherLocation = false)
    }

    fun selectOtherLocation() {
        updateDraft { it.copy(locationId = null) }
        _state.value = _state.value.copy(isOtherLocation = true)
    }

    /** A typed place replaces the picked hall: older events may hold both until one of them is changed. */
    fun setLocationText(text: String) = updateDraft {
        it.copy(locationText = text, locationId = if (text.isBlank()) it.locationId else null)
    }

    fun setRepeat(repeat: EventRepeat) {
        val s = _state.value
        if (s.isEditing) return
        _state.value = withOccurrences(s.copy(repeat = repeat, validationError = null))
    }

    fun setRepeatUntil(date: LocalDate) {
        _state.value = withOccurrences(_state.value.copy(repeatUntil = date, validationError = null))
    }

    fun toggleOccurrence(date: LocalDate) {
        val s = _state.value
        _state.value = s.copy(skippedDates = if (date in s.skippedDates) s.skippedDates - date else s.skippedDates + date, validationError = null)
    }

    private fun withOccurrences(s: EventEditState): EventEditState {
        val start = instantOf(s.draft.sinceIso)?.toLocalDateTime(timeZone)
        val end = instantOf(s.draft.untilIso)?.toLocalDateTime(timeZone)
        if (s.repeat == EventRepeat.NONE || start == null || end == null) return s.copy(occurrences = emptyList(), skippedDates = emptySet())
        val until = (s.repeatUntil ?: EventRecurrence.defaultUntil(start.date)).coerceIn(start.date, EventRecurrence.latestUntil(start.date))
        val occurrences = EventRecurrence.occurrences(start, end, s.repeat, until, timeZone)
        val dates = occurrences.map { it.date }.toSet()
        return s.copy(repeatUntil = until, occurrences = occurrences, skippedDates = s.skippedDates.filter { it in dates }.toSet())
    }

    fun setCapacityText(text: String) {
        _state.value = _state.value.copy(capacityText = text.filter { it.isDigit() }.take(5), validationError = null)
    }

    fun toggleTrainer(personId: String) = updateDraft { d ->
        d.copy(trainerPersonIds = if (personId in d.trainerPersonIds) d.trainerPersonIds - personId else d.trainerPersonIds + personId)
    }

    fun toggleCohort(cohortId: String) = updateDraft { d ->
        d.copy(cohortIds = if (cohortId in d.cohortIds) d.cohortIds - cohortId else d.cohortIds + cohortId)
    }

    /** Moves the start to [date], keeping its time and the event's duration. */
    fun setStartDate(date: LocalDate) {
        val s = _state.value
        val start = s.start ?: return
        setStart(LocalDateTime(date, start.time))
    }

    fun setStartTime(hour: Int, minute: Int) {
        val start = _state.value.start ?: return
        setStart(LocalDateTime(start.date, LocalTime(hour, minute)))
    }

    fun setEndDate(date: LocalDate) {
        val end = _state.value.end ?: return
        setEnd(LocalDateTime(date, end.time))
    }

    fun setEndTime(hour: Int, minute: Int) {
        val end = _state.value.end ?: return
        setEnd(LocalDateTime(end.date, LocalTime(hour, minute)))
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    /** [descriptionHtml] is the current content of the rich-text description editor. */
    fun save(descriptionHtml: String) {
        val s = _state.value
        if (s.isSaving || s.isLoading || !s.isLoaded || s.savedInstanceId != null) return
        val strings = AppStrings.current.management
        val capacity = s.capacityText.takeIf { it.isNotBlank() }?.toIntOrNull()
        val validation = when {
            s.draft.name.isBlank() -> strings.nameRequired
            !isEndAfterStart(s.draft.sinceIso, s.draft.untilIso) -> strings.endBeforeStart
            s.capacityText.isNotBlank() && (capacity == null || capacity <= 0) -> strings.invalidCapacity
            s.repeat != EventRepeat.NONE && s.chosenOccurrences.isEmpty() -> strings.repeatNothingSelected
            else -> null
        }
        if (validation != null) {
            _state.value = s.copy(validationError = validation)
            return
        }
        val draft = s.draft.copy(
            capacity = capacity,
            description = descriptionHtml,
        )
        _state.value = s.copy(isSaving = true, validationError = null, error = null)
        viewModelScope.launch {
            try {
                if (s.instanceId != null) {
                    toSave = draft
                    val following = if (draft == original) emptyList() else {
                        try { service.getFollowingInSeries(s.instanceId, clock.now()) } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
                    }
                    if (following.isEmpty()) saveChanges(emptyList())
                    else _state.value = _state.value.copy(isSaving = false, followingToAsk = following)
                } else {
                    // Finishes even when the form is closed meanwhile: a series sets its description event by event.
                    val created = withContext(NonCancellable) { service.createEvent(draft, s.chosenOccurrences) }
                    _state.value = _state.value.copy(isSaving = false, savedInstanceId = created.ids.first(), withoutDescription = created.withoutDescription)
                }
            } catch (e: CancellationException) { throw e } catch (ex: Exception) {
                _state.value = _state.value.copy(
                    isSaving = false,
                    error = AppError.generic(ex.message ?: AppStrings.current.errorMessages.errorUpdating, ex),
                )
            }
        }
    }

    /** Answers [EventEditState.followingToAsk]. */
    fun confirmSave(withFollowing: Boolean) {
        val s = _state.value
        if (s.isSaving || s.followingToAsk.isEmpty()) return
        _state.value = s.copy(isSaving = true, followingToAsk = emptyList())
        viewModelScope.launch {
            try {
                saveChanges(if (withFollowing) s.followingToAsk else emptyList())
            } catch (e: CancellationException) { throw e } catch (ex: Exception) {
                _state.value = _state.value.copy(
                    isSaving = false,
                    error = AppError.generic(ex.message ?: AppStrings.current.errorMessages.errorUpdating, ex),
                )
            }
        }
    }

    fun dismissSave() {
        _state.value = _state.value.copy(followingToAsk = emptyList())
    }

    private suspend fun saveChanges(following: List<SeriesDate>) {
        val id = _state.value.instanceId ?: return
        val draft = toSave ?: return
        // Leaving the form must not stop half way through a series.
        val failed = withContext(NonCancellable) { service.updateEvent(id, draft, original ?: draft, following) }
        _state.value = _state.value.copy(isSaving = false, savedInstanceId = id, notSavedDates = failed.takeIf { it.isNotEmpty() }?.dateList())
    }

    private fun setStart(newStart: LocalDateTime) {
        val s = _state.value
        val oldStart = instantOf(s.draft.sinceIso)
        val oldEnd = instantOf(s.draft.untilIso)
        val duration = if (oldStart != null && oldEnd != null && oldEnd > oldStart) oldEnd - oldStart else DEFAULT_DURATION
        val startInstant = newStart.toInstant(timeZone)
        updateDraft { it.copy(sinceIso = startInstant.toString(), untilIso = (startInstant + duration).toString()) }
    }

    private fun setEnd(newEnd: LocalDateTime) {
        updateDraft { it.copy(untilIso = newEnd.toInstant(timeZone).toString()) }
    }

    private fun newDraft(permissions: UserPermissions, options: ManagementOptions): EventDraft {
        // Next full hour, one lesson long.
        val now = clock.now().toLocalDateTime(timeZone)
        val startLocal = LocalDateTime(now.date, LocalTime(now.hour, 0))
        val start = startLocal.toInstant(timeZone) + 1.hours
        val myTrainerIds = options.trainers.map { it.id }.filter { it in permissions.personIds }
        return EventDraft(
            sinceIso = start.toString(),
            untilIso = (start + DEFAULT_DURATION).toString(),
            trainerPersonIds = myTrainerIds,
            isLocked = options.lockEventsByDefault,
        )
    }

    private fun instantOf(iso: String): Instant? = try { Instant.parse(iso) } catch (_: Exception) { null }

    private fun isEndAfterStart(sinceIso: String, untilIso: String): Boolean {
        val start = instantOf(sinceIso) ?: return false
        val end = instantOf(untilIso) ?: return false
        return end > start
    }

    private companion object {
        /** A lesson. */
        val DEFAULT_DURATION: Duration = 45.minutes
    }
}
