package com.tkolymp.shared.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.competitionplan.FEDERATION_CSTS
import com.tkolymp.shared.competitionplan.FEDERATION_SZTS
import com.tkolymp.shared.competitionplan.FEDERATION_WDSF
import com.tkolymp.shared.competitionplan.ICompetitionPlanService
import com.tkolymp.shared.competitionplan.PlanTarget
import com.tkolymp.shared.competitionplan.PlanTargetOptions
import com.tkolymp.shared.competitionplan.PlannedCompetition
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import com.tkolymp.shared.utils.systemTimeZone

/** Look-ahead choices of the planner, in months. */
val PLAN_MONTH_OPTIONS = listOf(1, 3, 6, 12)

/** Federations in the order the filter offers them. */
val PLAN_FEDERATIONS = listOf(FEDERATION_CSTS, FEDERATION_WDSF, FEDERATION_SZTS)

@Immutable
data class CompetitionPlanState(
    val target: PlanTarget = PlanTarget.Mine,
    val months: Int = 3,
    /** Federation code to show; null = all. */
    val federation: String? = null,
    val competitions: List<PlannedCompetition> = emptyList(),
    val options: PlanTargetOptions? = null,
    val optionsLoading: Boolean = false,
    override val isLoading: Boolean = false,
    override val error: AppError? = null
) : ViewModelState {
    val visible: List<PlannedCompetition>
        get() = if (federation == null) competitions else competitions.filter { it.federation == federation }
}

/** The (inclusive) start and (exclusive) end of a [months]-long window starting [today]. */
fun planRange(today: LocalDate, months: Int): Pair<String, String> =
    today.toString() to today.plus(months, DateTimeUnit.MONTH).toString()

class CompetitionPlanViewModel(
    private val service: ICompetitionPlanService = ServiceLocator.competitionPlanService,
    private val today: () -> LocalDate = { Clock.System.todayIn(systemTimeZone()) }
) : ViewModel() {
    private val _state = MutableStateFlow(CompetitionPlanState())
    val state: StateFlow<CompetitionPlanState> = _state.asStateFlow()

    private var loadJob: Job? = null

    /** Reloads the list for the current target and range; a newer call replaces one still running. */
    fun load() {
        loadJob?.cancel()
        val s = _state.value
        _state.update { it.copy(isLoading = true, error = null) }
        loadJob = viewModelScope.launch {
            val (since, until) = planRange(today(), s.months)
            try {
                val list = service.getPlan(s.target, since, until)
                _state.update { it.copy(competitions = list, isLoading = false) }
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                _state.update { it.copy(competitions = emptyList(), isLoading = false, error = AppError.network(e.message, e)) }
            }
        }
    }

    fun selectTarget(target: PlanTarget) {
        if (target == _state.value.target) return
        _state.update { it.copy(target = target) }
        load()
    }

    fun selectMonths(months: Int) {
        if (months == _state.value.months) return
        _state.update { it.copy(months = months) }
        load()
    }

    fun selectFederation(code: String?) = _state.update { it.copy(federation = code) }

    /** Loads the picker lists once; failures leave them empty so the picker still opens. */
    fun loadOptions() {
        val s = _state.value
        if (s.options != null || s.optionsLoading) return
        _state.update { it.copy(optionsLoading = true) }
        viewModelScope.launch {
            val options = try { service.getTargetOptions() } catch (e: CancellationException) { throw e } catch (_: Exception) { PlanTargetOptions() }
            _state.update { it.copy(options = options, optionsLoading = false) }
        }
    }
}
