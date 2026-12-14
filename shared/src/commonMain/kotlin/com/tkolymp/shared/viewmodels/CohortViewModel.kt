package com.tkolymp.shared.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import com.tkolymp.shared.Logger
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.club.ClubService
import com.tkolymp.shared.club.CohortCompetition
import com.tkolymp.shared.club.CohortDetail
import com.tkolymp.shared.club.CohortStats
import com.tkolymp.shared.club.CohortTraining
import com.tkolymp.shared.language.AppStrings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import kotlin.time.Clock

@Immutable
data class CohortState(
    val cohort: CohortDetail? = null,
    val competitions: List<CohortCompetition> = emptyList(),
    val pastCompetitions: List<CohortCompetition> = emptyList(),
    val trainings: List<CohortTraining> = emptyList(),
    val stats: CohortStats = CohortStats.Empty,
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
            _state.value = if (detail != null) _state.value.copy(cohort = detail, stats = CohortStats.compute(detail.members, Clock.System.todayIn(TimeZone.currentSystemDefault()).year), isLoading = false)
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
        try {
            val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
            val list = withContext(Dispatchers.Default) {
                clubService.fetchCohortCompetitions(cohortId, today.minus(6, DateTimeUnit.MONTH).toString(), today.toString())
            }
            _state.value = _state.value.copy(pastCompetitions = list.reversed())
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            Logger.d("CohortViewModel", "past competitions failed: ${ex.message}")
        }
        try {
            val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
            val list = withContext(Dispatchers.Default) {
                clubService.fetchCohortTrainings(cohortId, "${today}T00:00:00", "${today.plus(30, DateTimeUnit.DAY)}T00:00:00")
            }
            _state.value = _state.value.copy(trainings = list)
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            Logger.d("CohortViewModel", "trainings failed: ${ex.message}")
        }
    }
}
