package com.tkolymp.shared.viewmodels

import com.tkolymp.shared.utils.fileUrl
import androidx.lifecycle.ViewModel
import com.tkolymp.shared.Logger
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.club.Cohort
import com.tkolymp.shared.club.CohortMember
import com.tkolymp.shared.club.CohortStats
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import com.tkolymp.shared.json.AppJson
import com.tkolymp.shared.language.AppStrings
import androidx.compose.runtime.Immutable
import com.tkolymp.shared.sync.OfflineKeys
import com.tkolymp.shared.utils.systemTimeZone

/** One row of the comparison tab; [cohort] is null for the whole-club row. */
@Immutable
data class GroupComparison(val cohort: Cohort?, val stats: CohortStats)

@Immutable
data class GroupsState(
    val cohorts: List<Cohort> = emptyList(),
    val comparison: List<GroupComparison> = emptyList(),
    val comparisonLoading: Boolean = false,
    override val isLoading: Boolean = false,
    override val error: AppError? = null
) : ViewModelState

class GroupsViewModel(
    private val clubService: com.tkolymp.shared.club.ClubService = ServiceLocator.clubService
) : ViewModel() {
    private val _state = MutableStateFlow(GroupsState())
    val state: StateFlow<GroupsState> = _state.asStateFlow()

    suspend fun load() {
        _state.value = _state.value.copy(isLoading = true, error = null)
        try {
            val d = try { withContext(Dispatchers.Default) { clubService.fetchClubData() } } catch (e: CancellationException) { throw e } catch (ex: Exception) { null }
            if (d == null || d.raw == null) {
                // Try offline fallback (offline_club saved by OfflineSyncManager)
                try {
                    val raw = try { ServiceLocator.offlineSyncManager.loadClubCohorts() } catch (_: Exception) { null } ?: run {
                        _state.value = _state.value.copy(isLoading = false, error = AppError.generic(AppStrings.current.errorMessages.errorLoadingData))
                        return
                    }
                    try { com.tkolymp.shared.Logger.d("GroupsViewModel", "offline_club_cohorts loaded, len=${raw.length}") } catch (_: Exception) {}
                    val parsed = AppJson.parseToJsonElement(raw)
                    val cohortsArr = when (parsed) {
                        is kotlinx.serialization.json.JsonArray -> parsed
                        is kotlinx.serialization.json.JsonObject -> (parsed["cohortsList"] as? kotlinx.serialization.json.JsonArray) ?: kotlinx.serialization.json.JsonArray(emptyList())
                        else -> parsed.jsonArray
                    }
                    val cohorts = cohortsArr.mapNotNull { it as? kotlinx.serialization.json.JsonObject }.map { c ->
                        com.tkolymp.shared.club.Cohort(
                            colorRgb = c["colorRgb"]?.jsonPrimitive?.contentOrNull,
                            name = c["name"]?.jsonPrimitive?.contentOrNull,
                            description = c["description"]?.jsonPrimitive?.contentOrNull,
                            location = c["location"]?.jsonPrimitive?.contentOrNull,
                            id = c["id"]?.jsonPrimitive?.contentOrNull,
                            imageUrl = c.fileUrl()
                        )
                    }
                    _state.value = _state.value.copy(cohorts = cohorts, isLoading = false)
                } catch (_: Exception) {
                    _state.value = _state.value.copy(isLoading = false, error = AppError.generic(AppStrings.current.errorMessages.errorLoadingData))
                }
            } else {
                _state.value = _state.value.copy(cohorts = d.cohorts, isLoading = false)
            }
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            _state.value = _state.value.copy(isLoading = false, error = AppError.generic(ex.message ?: AppStrings.current.errorMessages.errorLoading, ex))
        }
    }

    /** Age / STT / LAT distribution of every group plus the whole club, on shared axes so the rows compare. */
    suspend fun loadComparison() {
        val cohorts = _state.value.cohorts.filter { it.id != null }
        if (cohorts.isEmpty()) return
        _state.value = _state.value.copy(comparisonLoading = true)
        try {
            val year = Clock.System.todayIn(systemTimeZone()).year
            val members: List<Pair<Cohort, List<CohortMember>>> = withContext(Dispatchers.Default) {
                coroutineScope {
                    cohorts.map { c -> async { c to (try { clubService.fetchCohort(c.id!!)?.members } catch (e: CancellationException) { throw e } catch (_: Exception) { null }) } }
                        .awaitAll()
                        .mapNotNull { (c, m) -> m?.let { c to it } }
                }
            }
            val rows = members.map { (c, m) -> GroupComparison(c, CohortStats.compute(m, year, fullAxes = true)) }
            val club = GroupComparison(null, CohortStats.compute(members.flatMap { it.second }.distinctBy { it.id }, year, fullAxes = true))
            // Keep what we already show when nothing could be loaded.
            _state.value = _state.value.copy(
                comparison = if (rows.isEmpty()) _state.value.comparison else listOf(club) + rows,
                comparisonLoading = false
            )
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            Logger.d("GroupsViewModel", "comparison failed: ${ex.message}")
            _state.value = _state.value.copy(comparisonLoading = false)
        }
    }
}
