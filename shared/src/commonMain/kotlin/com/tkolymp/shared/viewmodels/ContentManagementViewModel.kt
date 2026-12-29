package com.tkolymp.shared.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.management.IManagementService
import com.tkolymp.shared.management.SeriesDate
import com.tkolymp.shared.management.UserPermissions
import com.tkolymp.shared.utils.formatShortDate
import com.tkolymp.shared.utils.parseToLocal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.time.Clock

@Immutable
data class ContentManagementState(
    val permissions: UserPermissions = UserPermissions.NONE,
    val isWorking: Boolean = false,
    /** Set while the user is asked to confirm an action on an event. */
    val question: EventQuestion? = null,
    override val isLoading: Boolean = false,
    override val error: AppError? = null,
) : ViewModelState

enum class EventAction { DELETE, CANCEL, RESTORE }

/** [following] are the later dates of the same series the action would change; empty when it concerns the event alone. */
@Immutable
data class EventQuestion(val action: EventAction, val event: SeriesDate, val following: List<SeriesDate> = emptyList())

sealed class ContentManagementEffect {
    data object EventDeleted : ContentManagementEffect()
    data class EventCancelledChanged(val cancelled: Boolean) : ContentManagementEffect()
    data object AnnouncementDeleted : ContentManagementEffect()
}

/** "4. 1. 2027, 11. 1. 2027" for a message about some dates of a series. */
internal fun List<SeriesDate>.dateList(): String =
    joinToString(", ") { d -> parseToLocal(d.sinceIso)?.let { formatShortDate(it.date) } ?: d.sinceIso }

/**
 * Trainer / administrator actions offered on list and detail screens: decides which
 * management actions are visible and performs the quick ones (delete, cancel/restore).
 */
class ContentManagementViewModel(
    private val service: IManagementService = ServiceLocator.managementService,
    private val clock: Clock = Clock.System,
) : ViewModel() {
    private val _state = MutableStateFlow(ContentManagementState())
    val state: StateFlow<ContentManagementState> = _state.asStateFlow()

    private val _effects = Channel<ContentManagementEffect>(Channel.BUFFERED)
    val effects: Flow<ContentManagementEffect> = _effects.receiveAsFlow()

    fun refreshPermissions(force: Boolean = false) {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true)
            val permissions = try { service.getPermissions(force) } catch (e: CancellationException) { throw e } catch (_: Exception) { UserPermissions.NONE }
            _state.value = _state.value.copy(permissions = permissions, isLoading = false)
        }
    }

    /** [eventJson] is the `eventInstance` object loaded by [com.tkolymp.shared.event.EventService.fetchEventById]. */
    fun canEditEvent(eventJson: JsonObject?): Boolean {
        if (eventJson == null) return false
        val trainerIds = (eventJson["eventTrainersList"] as? JsonArray)
            ?.mapNotNull { ((it as? JsonObject)?.get("personId") as? JsonPrimitive)?.contentOrNull }
            .orEmpty()
        val managerIds = (eventJson["managerPersonIds"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            .orEmpty()
        return _state.value.permissions.canEditEvent(trainerIds, managerIds)
    }

    fun canEditAnnouncement(authorId: String?): Boolean = _state.value.permissions.canEditAnnouncement(authorId)

    /** Looks up the rest of the series, then asks through [ContentManagementState.question]. */
    fun ask(action: EventAction, event: SeriesDate) {
        if (_state.value.isWorking) return
        _state.value = _state.value.copy(isWorking = true, error = null)
        viewModelScope.launch {
            // Without the series only the event itself is offered, which is never more than the user asked for.
            val following = try { service.getFollowingInSeries(event.id, clock.now()) } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
                .filter { action == EventAction.DELETE || it.isCancelled == (action == EventAction.RESTORE) }
            _state.value = _state.value.copy(isWorking = false, question = EventQuestion(action, event, following))
            // Restoring harms nothing, so it only asks when there is something to choose.
            if (action == EventAction.RESTORE && following.isEmpty()) confirm(withFollowing = false)
        }
    }

    fun dismissQuestion() {
        _state.value = _state.value.copy(question = null)
    }

    /** Does what was asked about to the event and, [withFollowing], to the rest of its series. */
    fun confirm(withFollowing: Boolean) {
        val question = _state.value.question ?: return
        if (_state.value.isWorking) return
        _state.value = _state.value.copy(isWorking = true, question = null, error = null)
        val deleting = question.action == EventAction.DELETE
        val cancelled = question.action == EventAction.CANCEL
        val effect = if (deleting) ContentManagementEffect.EventDeleted else ContentManagementEffect.EventCancelledChanged(cancelled)
        viewModelScope.launch {
            try {
                val events = listOf(question.event) + if (withFollowing) question.following else emptyList()
                // Leaving the screen must not stop half way through a series.
                val failed = withContext(NonCancellable) { if (deleting) service.deleteEvents(events) else service.setEventsCancelled(events, cancelled) }
                if (failed.isEmpty()) {
                    _state.value = _state.value.copy(isWorking = false)
                    _effects.send(effect)
                } else {
                    effectAfterError = effect.takeIf { failed.none { it.id == question.event.id } }
                    val strings = AppStrings.current.management
                    _state.value = _state.value.copy(
                        isWorking = false,
                        error = AppError.generic((if (deleting) strings.someNotDeleted else strings.someNotChanged).replace("{dates}", failed.dateList())),
                    )
                }
            } catch (e: CancellationException) { throw e } catch (ex: Exception) {
                _state.value = _state.value.copy(
                    isWorking = false,
                    error = AppError.generic(ex.message ?: AppStrings.current.errorMessages.errorUpdating, ex),
                )
            }
        }
    }

    /** The shown event did change although others failed: its screen has to follow once the message is read. */
    private var effectAfterError: ContentManagementEffect? = null

    fun deleteAnnouncement(id: Long) = runAction(ContentManagementEffect.AnnouncementDeleted) { service.deleteAnnouncement(id) }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
        effectAfterError?.let { _effects.trySend(it) }
        effectAfterError = null
    }

    private fun runAction(effect: ContentManagementEffect, action: suspend () -> Unit) {
        if (_state.value.isWorking) return
        _state.value = _state.value.copy(isWorking = true, error = null)
        viewModelScope.launch {
            try {
                action()
                _state.value = _state.value.copy(isWorking = false)
                _effects.send(effect)
            } catch (e: CancellationException) { throw e } catch (ex: Exception) {
                _state.value = _state.value.copy(
                    isWorking = false,
                    error = AppError.generic(ex.message ?: AppStrings.current.errorMessages.errorUpdating, ex),
                )
            }
        }
    }
}
