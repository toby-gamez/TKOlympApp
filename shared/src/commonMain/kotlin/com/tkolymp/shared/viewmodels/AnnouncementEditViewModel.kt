package com.tkolymp.shared.viewmodels

import kotlin.time.Instant
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.days
import kotlin.time.Clock
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.LocalTime
import kotlinx.datetime.LocalDateTime
import kotlinx.coroutines.flow.update
import com.tkolymp.shared.utils.systemTimeZone
import com.tkolymp.shared.utils.parseToLocal
import com.tkolymp.shared.management.ManagedAnnouncementStatus
import com.tkolymp.shared.Logger
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.management.AnnouncementDraft
import com.tkolymp.shared.management.IManagementService
import com.tkolymp.shared.management.ManagementOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@Immutable
data class AnnouncementEditState(
    val announcementId: Long? = null,
    /** [AnnouncementDraft.body] holds the stored HTML used to seed the rich-text editor. */
    val draft: AnnouncementDraft = AnnouncementDraft(),
    val options: ManagementOptions = ManagementOptions(),
    val isSaving: Boolean = false,
    val validationError: String? = null,
    /** Files being stored on the club site. */
    val uploading: Int = 0,
    /** True once the form data (and the stored HTML for the editor) has been loaded. */
    val isLoaded: Boolean = false,
    /** "Publish later" is on. Kept apart from the date, so the fields do not vanish when a past date is picked. */
    val publishesLater: Boolean = false,
    /** Set once a save succeeded; the screen navigates away. */
    val savedAnnouncementId: Long? = null,
    override val isLoading: Boolean = false,
    override val error: AppError? = null,
) : ViewModelState {
    val isEditing: Boolean get() = announcementId != null
    val scheduledSince: LocalDateTime? get() = draft.scheduledSinceIso?.let(::parseToLocal)
    val scheduledUntil: LocalDateTime? get() = draft.scheduledUntilIso?.let(::parseToLocal)
}

class AnnouncementEditViewModel(
    private val service: IManagementService = ServiceLocator.managementService,
    private val timeZone: TimeZone = systemTimeZone(),
    private val clock: Clock = Clock.System,
) : ViewModel() {
    private val _state = MutableStateFlow(AnnouncementEditState())
    val state: StateFlow<AnnouncementEditState> = _state.asStateFlow()

    private var loadedFor: Long? = null
    private var loaded = false
    private var original = AnnouncementDraft()

    /** Loads the form; [announcementId] null means creating a new announcement. */
    fun load(announcementId: Long?, sticky: Boolean = false) {
        if (loaded && loadedFor == announcementId) return
        loaded = true
        loadedFor = announcementId
        _state.value = AnnouncementEditState(announcementId = announcementId, isLoading = true)
        viewModelScope.launch {
            try {
                val options = try { service.getOptions() } catch (e: CancellationException) { throw e } catch (_: Exception) { ManagementOptions() }
                val draft = if (announcementId != null) {
                    service.loadAnnouncementDraft(announcementId)
                        ?: throw IllegalStateException(AppStrings.current.announcements.noAnnouncementToShow)
                } else {
                    AnnouncementDraft(isSticky = sticky)
                }
                original = draft
                _state.value = _state.value.copy(
                    draft = draft,
                    options = options,
                    publishesLater = isFuture(draft.scheduledSinceIso),
                    isLoaded = true,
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

    fun updateDraft(transform: (AnnouncementDraft) -> AnnouncementDraft) {
        _state.value = _state.value.copy(draft = transform(_state.value.draft), validationError = null)
    }

    fun toggleCohort(cohortId: String) = updateDraft { d ->
        d.copy(cohortIds = if (cohortId in d.cohortIds) d.cohortIds - cohortId else d.cohortIds + cohortId)
    }

    /** Whether the announcement appears later than right now; the default is the next full hour. */
    fun setPublishLater(on: Boolean) {
        updateDraft { it.copy(scheduledSinceIso = if (on) nextHour().toString() else original.scheduledSinceIso?.takeIf { iso -> !isFuture(iso) }) }
        _state.update { it.copy(publishesLater = on) }
    }

    /** Whether it moves to the archive by itself; the default is a week after it appears. */
    fun setArchiveLater(on: Boolean) = updateDraft {
        it.copy(scheduledUntilIso = if (on) ((it.scheduledSinceIso?.takeIf(::isFuture)?.let(Instant::parse) ?: nextHour()) + 7.days).toString() else null)
    }

    fun setScheduledSince(value: LocalDateTime) = updateDraft { it.copy(scheduledSinceIso = value.toInstant(timeZone).toString()) }
    fun setScheduledUntil(value: LocalDateTime) = updateDraft { it.copy(scheduledUntilIso = value.toInstant(timeZone).toString()) }

    fun isFuture(iso: String?): Boolean = iso?.let { runCatching { Instant.parse(it) }.getOrNull() }?.let { it > clock.now() } == true

    private fun nextHour(): Instant {
        val now = clock.now().toLocalDateTime(timeZone)
        return LocalDateTime(now.date, LocalTime(now.hour, 0)).toInstant(timeZone) + 1.hours
    }

    fun addAttachment(bytes: ByteArray, contentType: String, fileName: String) {
        _state.update { it.copy(uploading = it.uploading + 1, error = null) }
        viewModelScope.launch {
            try {
                val file = service.uploadAttachment(bytes, contentType, fileName)
                _state.update { it.copy(uploading = it.uploading - 1, draft = it.draft.copy(attachments = it.draft.attachments + file)) }
            } catch (e: CancellationException) { throw e } catch (ex: Exception) {
                Logger.w("AnnouncementEditViewModel", "upload failed: ${ex.message}")
                _state.update { it.copy(uploading = it.uploading - 1, error = AppError.generic(AppStrings.current.management.uploadFailed.replace("{name}", fileName), ex)) }
            }
        }
    }

    fun attachmentUnreadable(fileName: String) = _state.update {
        it.copy(error = AppError.generic(AppStrings.current.management.uploadFailed.replace("{name}", fileName)))
    }

    fun removeAttachment(id: String) = updateDraft { d -> d.copy(attachments = d.attachments.filter { it.id != id }) }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    /** [bodyHtml] is the current content of the rich-text body editor. */
    fun save(bodyHtml: String) {
        val s = _state.value
        if (s.isSaving || s.isLoading || !s.isLoaded || s.uploading > 0) return
        if (s.draft.title.isBlank()) {
            _state.value = s.copy(validationError = AppStrings.current.management.titleRequired)
            return
        }
        val until = s.draft.scheduledUntilIso
        if (s.draft.status == ManagedAnnouncementStatus.PUBLISHED && until != null &&
            (!isFuture(until) || s.draft.scheduledSinceIso?.let { Instant.parse(it) >= Instant.parse(until) } == true)
        ) {
            _state.value = s.copy(validationError = AppStrings.current.management.archiveTooEarly)
            return
        }
        val draft = s.draft.copy(body = bodyHtml)
        _state.value = s.copy(isSaving = true, validationError = null, error = null)
        viewModelScope.launch {
            try {
                val id = s.announcementId?.also { service.updateAnnouncement(it, draft, original) } ?: service.createAnnouncement(draft)
                _state.value = _state.value.copy(isSaving = false, savedAnnouncementId = id)
            } catch (e: CancellationException) { throw e } catch (ex: Exception) {
                _state.value = _state.value.copy(
                    isSaving = false,
                    error = AppError.generic(ex.message ?: AppStrings.current.errorMessages.errorUpdating, ex),
                )
            }
        }
    }
}
