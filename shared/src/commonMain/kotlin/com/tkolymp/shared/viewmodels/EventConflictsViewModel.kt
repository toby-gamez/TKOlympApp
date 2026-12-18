package com.tkolymp.shared.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.management.EventConflict
import com.tkolymp.shared.management.IManagementService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

@Immutable
data class EventConflictsState(
    val conflicts: List<EventConflict> = emptyList(),
    val isLoaded: Boolean = false,
    override val isLoading: Boolean = false,
    override val error: AppError? = null,
) : ViewModelState

/** Trainers' and administrators' overview of overlapping events in the next [RANGE_DAYS] days. */
class EventConflictsViewModel(
    private val service: IManagementService = ServiceLocator.managementService,
    private val clock: Clock = Clock.System,
) : ViewModel() {
    private val _state = MutableStateFlow(EventConflictsState())
    val state: StateFlow<EventConflictsState> = _state.asStateFlow()

    suspend fun load() {
        _state.value = _state.value.copy(isLoading = true, error = null)
        try {
            // The entry is hidden from others; this covers a role lost while the screen is open.
            check(service.getPermissions().canManage) { AppStrings.current.errorMessages.errorLoading }
            val now = clock.now()
            val list = service.getEventConflicts(now.toString(), (now + RANGE_DAYS.days).toString())
            _state.value = EventConflictsState(conflicts = list, isLoaded = true)
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            _state.value = _state.value.copy(
                isLoading = false,
                error = AppError.generic(ex.message ?: AppStrings.current.errorMessages.errorLoading, ex),
            )
        }
    }

    private companion object {
        const val RANGE_DAYS = 30
    }
}
