package com.tkolymp.shared.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.people.AttendedEvent
import com.tkolymp.shared.people.CoupleDetail
import com.tkolymp.shared.people.PeopleService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

@Immutable
data class CoupleState(
    val coupleId: String? = null,
    val couple: CoupleDetail? = null,
    /** Trainings the couple attended, newest first. */
    val attendedEvents: List<AttendedEvent> = emptyList(),
    override val isLoading: Boolean = false,
    override val error: AppError? = null
) : ViewModelState

class CoupleViewModel(
    private val peopleService: PeopleService = ServiceLocator.peopleService
) : ViewModel() {
    private val _state = MutableStateFlow(CoupleState())
    val state: StateFlow<CoupleState> = _state.asStateFlow()

    suspend fun load(coupleId: String) {
        val sameCouple = _state.value.coupleId == coupleId
        _state.value = _state.value.copy(
            isLoading = true, error = null, coupleId = coupleId,
            attendedEvents = if (sameCouple) _state.value.attendedEvents else emptyList()
        )
        try {
            val detail = withContext(Dispatchers.Default) {
                peopleService.fetchCouple(coupleId) ?: try { ServiceLocator.offlineSyncManager.loadCouple(coupleId) } catch (_: Exception) { null }
            }
            if (detail == null) {
                // keep what we already show when a refresh fails
                _state.value = _state.value.copy(isLoading = false, error = AppError.generic(AppStrings.current.errorMessages.errorLoadingData))
                return
            }
            _state.value = _state.value.copy(couple = detail, isLoading = false)
            // Secondary data: the screen works without it, so a failure just leaves the section hidden
            val attended = try {
                withContext(Dispatchers.Default) { peopleService.fetchCoupleAttendedEvents(coupleId) }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            if (attended != null && _state.value.coupleId == coupleId) _state.value = _state.value.copy(attendedEvents = attended)
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            _state.value = _state.value.copy(isLoading = false, error = AppError.generic(ex.message ?: AppStrings.current.errorMessages.errorLoading, ex))
        }
    }
}
