package com.tkolymp.shared.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import com.tkolymp.shared.Logger
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.club.ClubService
import com.tkolymp.shared.club.CohortCompetition
import com.tkolymp.shared.club.CohortDetail
import com.tkolymp.shared.language.AppStrings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import kotlin.time.Clock

@Immutable
data class CohortState(
    val cohort: CohortDetail? = null,
    val competitions: List<CohortCompetition> = emptyList(),
    override val isLoading: Boolean = false,
    override val error: AppError? = null
) : ViewModelState

class CohortViewModel(
    private val clubService: ClubService = ServiceLocator.clubService
) : ViewModel() {
    private val _state = MutableStateFlow(CohortState())
    val state: StateFlow<CohortState> = _state.asStateFlow()

    suspend fun load(cohortId: String) {
        _state.value = _state.value.copy(isLoading = true, error = null)
        try {
            val detail = withContext(Dispatchers.Default) { clubService.fetchCohort(cohortId) }
            _state.value = if (detail != null) _state.value.copy(cohort = detail, isLoading = false)
            // keep what we already show when a refresh fails
            else _state.value.copy(isLoading = false, error = AppError.generic(AppStrings.current.errorMessages.errorLoadingData))
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            _state.value = _state.value.copy(isLoading = false, error = AppError.generic(ex.message ?: AppStrings.current.errorMessages.errorLoading, ex))
        }
        // Extra section: without it the group detail is still complete.
        try {
            val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
            val list = withContext(Dispatchers.Default) {
                clubService.fetchCohortCompetitions(cohortId, today.toString(), today.plus(6, DateTimeUnit.MONTH).toString())
            }
            _state.value = _state.value.copy(competitions = list)
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            Logger.d("CohortViewModel", "competitions failed: ${ex.message}")
        }
    }
}
