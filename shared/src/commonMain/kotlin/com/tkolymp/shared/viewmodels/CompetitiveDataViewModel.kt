package com.tkolymp.shared.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import com.tkolymp.shared.Logger
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.competitivedata.*
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import com.tkolymp.shared.utils.systemTimeZone

/** All non-cancelled events of [federationCode] starting on the nearest day that has any and not ended yet, looking at this year and the next. */
internal suspend fun ICompetitiveDataService.findNearestUpcomingEvents(federationCode: String): List<FederationEventSummary> {
    val today = Clock.System.todayIn(systemTimeZone())
    val todayIso = today.toString()
    for (year in today.year..today.year + 1) {
        val upcoming = getEvents(federationCode, year).data
            .filter { !it.isCancelled && (it.endDate ?: it.startDate) >= todayIso }
        val nearestDay = upcoming.minOfOrNull { it.startDate } ?: continue
        return upcoming.filter { it.startDate == nearestDay }
    }
    return emptyList()
}

/** Soonest non-cancelled event of [federationCode] that has not ended yet, looking at this year and the next. */
internal suspend fun ICompetitiveDataService.findNearestUpcomingEvent(federationCode: String): FederationEventSummary? =
    findNearestUpcomingEvents(federationCode).firstOrNull()

/** Organization list screen ("Taneční organizace"). */
@Immutable
data class DanceOrganizationsState(
    val federations: List<DanceFederation> = emptyList(),
    val nearestCompetition: FederationEventSummary? = null,
    override val isLoading: Boolean = false,
    override val error: AppError? = null
) : ViewModelState

private const val NEAREST_COMPETITION_FEDERATION = "csts"

class DanceOrganizationsViewModel(
    private val service: ICompetitiveDataService = ServiceLocator.competitiveDataService
) : ViewModel() {
    private val _state = MutableStateFlow(DanceOrganizationsState())
    val state: StateFlow<DanceOrganizationsState> = _state.asStateFlow()

    suspend fun load() {
        _state.update { it.copy(isLoading = true, error = null) }
        try {
            val list = service.getFederations()
            // Never let an empty "success" wipe data we already have.
            _state.update { it.copy(federations = list.ifEmpty { it.federations }, isLoading = false) }
            // Best effort: the countdown card is optional, so a failure here must not turn the list into an error.
            val nearest = try { service.findNearestUpcomingEvent(NEAREST_COMPETITION_FEDERATION) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            _state.update { it.copy(nearestCompetition = nearest ?: it.nearestCompetition) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            _state.update { it.copy(isLoading = false, error = AppError.network(e.message, e)) }
        }
    }
}

/** Club result lists under the federation list: one tab per [HighlightKind]. */
@Immutable
data class ClubResultsState(
    val kind: HighlightKind = HighlightKind.YEAR_ACHIEVEMENTS,
    /** Years that have federation data, newest first. */
    val years: List<Int> = emptyList(),
    /** Selected year of the current list; null = all years (only offered by the hall of champions). */
    val year: Int? = null,
    /** CompetitorType names hidden in the hall of champions; empty = all shown. */
    val hiddenTypes: Set<String> = emptySet(),
    val results: ClubResults? = null,
    override val isLoading: Boolean = false,
    override val error: AppError? = null
) : ViewModelState {
    /** Rows after the competitor-type filter. */
    val rows: List<FederationHighlight>
        get() = results?.rows.orEmpty().filter { kind != HighlightKind.HALL_OF_CHAMPIONS || it.competitorType !in hiddenTypes }
    /** CompetitorType names present in the loaded rows, for the filter chips. */
    val availableTypes: List<String>
        get() = results?.rows.orEmpty().mapNotNull { it.competitorType }.distinct().sorted()
}

class ClubResultsViewModel(
    private val service: ICompetitiveDataService = ServiceLocator.competitiveDataService
) : ViewModel() {
    private val _state = MutableStateFlow(ClubResultsState(year = Clock.System.todayIn(systemTimeZone()).year))
    val state: StateFlow<ClubResultsState> = _state.asStateFlow()
    private var job: Job? = null

    /** Loads the years once and the current list. */
    suspend fun load() {
        if (_state.value.years.isEmpty()) {
            val years = try { service.getYears("csts").map { it.year }.sortedDescending() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
            _state.update { it.copy(years = years) }
        }
        fetch()
    }

    fun selectKind(kind: HighlightKind) {
        if (kind == _state.value.kind) return
        val thisYear = Clock.System.todayIn(systemTimeZone()).year
        _state.update {
            it.copy(kind = kind, year = if (kind == HighlightKind.HALL_OF_CHAMPIONS) null else thisYear, results = null, hiddenTypes = emptySet(), error = null)
        }
        launchFetch()
    }

    fun selectYear(year: Int?) {
        if (year == _state.value.year) return
        _state.update { it.copy(year = year, results = null, hiddenTypes = emptySet(), error = null) }
        launchFetch()
    }

    fun toggleType(type: String) =
        _state.update { it.copy(hiddenTypes = if (type in it.hiddenTypes) it.hiddenTypes - type else it.hiddenTypes + type) }

    private fun launchFetch() {
        job?.cancel()
        job = viewModelScope.launch { fetch() }
    }

    private suspend fun fetch() {
        val s = _state.value
        _state.update { it.copy(isLoading = true, error = null) }
        try {
            val r = service.getClubResults(s.kind, s.year)
            _state.update { if (it.kind == s.kind && it.year == s.year) it.copy(results = r, isLoading = false) else it }
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            _state.update { it.copy(isLoading = false, error = AppError.network(e.message, e)) }
        }
    }
}

/**
 * UPCOMING = everything from today on (across the year boundary), soonest first; PAST = everything already over,
 * most recent first; YEAR = the selected calendar year, oldest first.
 */
enum class EventsViewMode { UPCOMING, PAST, YEAR }

@Immutable
data class FederationEventsState(
    val federationCode: String = "",
    val federationName: String = "",
    val years: List<FederationYear> = emptyList(),
    val year: Int? = null,
    val viewMode: EventsViewMode = EventsViewMode.UPCOMING,
    /** 1..12, null = whole year. */
    val month: Int? = null,
    val query: String = "",
    /** Competition types (CUP, ...) to keep; an event matches when it has a competition of any selected type. */
    val selectedTypes: Set<String> = emptySet(),
    /** The year's events, oldest first. */
    val allEvents: List<FederationEventSummary> = emptyList(),
    val showMap: Boolean = false,
    /** The shown events are the saved copy because the live request failed. */
    val isOffline: Boolean = false,
    /** Events after every filter including the month, oldest first. Derived - see [recomputed]. */
    val events: List<FederationEventSummary> = emptyList(),
    /** Event counts per month (1..12) before the month filter, for the month chips. Derived. */
    val monthCounts: Map<Int, Int> = emptyMap(),
    /** Events per competition type among the loaded ones, in the API's type order. Derived. */
    val typeCounts: Map<String, Int> = emptyMap(),
    override val isLoading: Boolean = false,
    override val error: AppError? = null
) : ViewModelState {
    /** Recomputes the derived fields once per change instead of on every read (the UI reads them a lot). */
    fun recomputed(): FederationEventsState {
        val byFilters = allEvents.filter { e ->
            !e.isCancelled &&
                (selectedTypes.isEmpty() || e.types.any { it in selectedTypes }) &&
                (query.isBlank() || e.matches(query))
        }
        val visible = allEvents.filter { !it.isCancelled }
        return copy(
            events = byFilters.filter { month == null || it.month == month },
            monthCounts = byFilters.groupingBy { it.month }.eachCount(),
            typeCounts = visible.flatMap { it.types }.groupingBy { it }.eachCount()
                .toList().sortedBy { (t, _) -> TYPE_ORDER.indexOf(t).let { if (it < 0) Int.MAX_VALUE else it } }.toMap()
        )
    }
}

private val TYPE_ORDER = listOf("CUP", "RANKING", "LEAGUE", "CHAMPIONSHIP", "TOP_LEVEL", "SUPER_LEAGUE", "G_CUP")

private fun FederationEventSummary.matches(q: String): Boolean {
    val needle = q.trim().lowercase()
    return listOfNotNull(name, place, country).any { it.lowercase().contains(needle) }
}

class FederationEventsViewModel(
    private val service: ICompetitiveDataService = ServiceLocator.competitiveDataService
) : ViewModel() {
    private val _state = MutableStateFlow(FederationEventsState())
    val state: StateFlow<FederationEventsState> = _state.asStateFlow()

    private fun today() = Clock.System.todayIn(systemTimeZone())

    suspend fun load(code: String, forceRefresh: Boolean = false) {
        if (!forceRefresh && _state.value.federationCode == code && _state.value.allEvents.isNotEmpty()) return
        _state.update { if (it.federationCode == code) it.copy(isLoading = true, error = null) else FederationEventsState(federationCode = code, isLoading = true) }
        try {
            val name = service.getFederations().firstOrNull { it.code == code }?.name
            val years = service.getYears(code).ifEmpty { _state.value.years }
            val thisYear = today().year
            val year = _state.value.year ?: years.map { it.year }.let { ys -> if (thisYear in ys) thisYear else ys.lastOrNull() } ?: thisYear
            _state.update { it.copy(years = years, year = year, federationName = name ?: it.federationName).recomputed() }
            loadSource(forceRefresh)
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            _state.update { it.copy(isLoading = false, error = AppError.network(e.message, e)) }
        }
    }

    suspend fun selectYear(year: Int) {
        if (_state.value.year == year && _state.value.viewMode == EventsViewMode.YEAR) return
        _state.update { it.copy(year = year, month = null, isLoading = true, error = null, allEvents = emptyList()).recomputed() }
        reload()
    }

    suspend fun setViewMode(mode: EventsViewMode) {
        if (_state.value.viewMode == mode) return
        _state.update { it.copy(viewMode = mode, month = null, isLoading = true, error = null, allEvents = emptyList()).recomputed() }
        reload()
    }

    private suspend fun reload() {
        try { loadSource(false) } catch (e: CancellationException) { throw e } catch (e: Exception) {
            _state.update { it.copy(isLoading = false, error = AppError.network(e.message, e)) }
        }
    }

    private suspend fun loadSource(forceRefresh: Boolean) {
        val code = _state.value.federationCode
        val mode = _state.value.viewMode
        val year = _state.value.year
        val loaded = when (mode) {
            EventsViewMode.YEAR -> service.getEvents(code, year ?: today().year, forceRefresh)
            EventsViewMode.UPCOMING -> {
                val now = today()
                val todayIso = now.toString()
                // An event that is still running counts as upcoming.
                val parts = listOf(service.getEvents(code, now.year, forceRefresh), service.getEvents(code, now.year + 1, forceRefresh))
                LoadedData(
                    parts.flatMap { it.data }
                        .filter { (it.endDate ?: it.startDate) >= todayIso }
                        .sortedWith(compareBy({ it.startDate }, { it.name })),
                    fromOffline = parts.any { it.fromOffline }
                )
            }
            EventsViewMode.PAST -> {
                val now = today()
                val todayIso = now.toString()
                val years = _state.value.years.map { it.year }.filter { it <= now.year }.ifEmpty { listOf(now.year) }
                val parts = coroutineScope { years.map { y -> async { service.getEvents(code, y, forceRefresh) } }.awaitAll() }
                LoadedData(
                    parts.flatMap { it.data }
                        .filter { (it.endDate ?: it.startDate) < todayIso }
                        .sortedWith(compareByDescending<FederationEventSummary> { it.startDate }.thenBy { it.name }),
                    fromOffline = parts.any { it.fromOffline }
                )
            }
        }
        val events = loaded.data
        // Ignore a response for a view the user already navigated away from.
        _state.update { if (it.viewMode == mode && (mode != EventsViewMode.YEAR || it.year == year)) it.copy(allEvents = events, isOffline = loaded.fromOffline, isLoading = false).recomputed() else it }
    }

    fun selectMonth(month: Int?) = _state.update { it.copy(month = month).recomputed() }
    fun setQuery(q: String) = _state.update { it.copy(query = q).recomputed() }
    fun toggleType(type: String) = _state.update { it.copy(selectedTypes = if (type in it.selectedTypes) it.selectedTypes - type else it.selectedTypes + type).recomputed() }
    fun setShowMap(show: Boolean) = _state.update { it.copy(showMap = show) }
}

@Immutable
data class FederationEventDetailState(
    val event: FederationEventDetail? = null,
    val results: Map<Long, FederationCompetitionResults> = emptyMap(),
    val loadingResults: Set<Long> = emptySet(),
    /** Per-round marks, loaded when a result row is expanded; keyed by competition id. */
    val rounds: Map<Long, CompetitionRounds> = emptyMap(),
    val loadingRounds: Set<Long> = emptySet(),
    /** Competitions whose round detail failed to load, so the UI can offer a retry. */
    val roundsFailed: Set<Long> = emptySet(),
    /** Members of the teams whose row was expanded; keyed by federation competitor id. */
    val rosters: Map<String, TeamRoster> = emptyMap(),
    val loadingRosters: Set<String> = emptySet(),
    val rostersFailed: Set<String> = emptySet(),
    /** True until the results of every discipline have arrived; the club summary is incomplete until then. */
    val isLoadingSummary: Boolean = false,
    override val isLoading: Boolean = false,
    override val error: AppError? = null
) : ViewModelState

class FederationEventDetailViewModel(
    private val service: ICompetitiveDataService = ServiceLocator.competitiveDataService
) : ViewModel() {
    private val _state = MutableStateFlow(FederationEventDetailState())
    val state: StateFlow<FederationEventDetailState> = _state.asStateFlow()

    suspend fun load(eventId: Long) {
        _state.update { it.copy(isLoading = true, error = null) }
        try {
            val e = service.getEventDetail(eventId)
            _state.update { it.copy(event = e ?: it.event, isLoading = false, isLoadingSummary = e != null && e.competitions.any { c -> c.id !in it.results }, error = if (e == null && it.event == null) AppError.notFound(null) else null) }
            // Results of every discipline are needed up front for the "our results" summary.
            e?.competitions?.let { cs -> loadAllResults(eventId, cs.map { c -> c.id }) }
            _state.update { it.copy(isLoadingSummary = false) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            _state.update { it.copy(isLoading = false, isLoadingSummary = false, error = AppError.network(e.message, e)) }
        }
    }

    private suspend fun loadAllResults(eventId: Long, competitionIds: List<Long>) {
        if (competitionIds.all { it in _state.value.results }) return
        try {
            val all = service.getEventResults(eventId)
            _state.update { it.copy(results = it.results + all) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            Logger.d("FederationEventDetail", "bulk results failed, loading one by one: ${e.message}")
        }
        // Whatever the bulk request did not deliver (offline, server limit) is loaded per discipline.
        kotlinx.coroutines.coroutineScope { competitionIds.map { id -> async { loadResults(id) } }.awaitAll() }
    }

    suspend fun loadResults(competitionId: Long) {
        if (competitionId in _state.value.results || competitionId in _state.value.loadingResults) return
        _state.update { it.copy(loadingResults = it.loadingResults + competitionId) }
        try {
            val r = service.getCompetitionResults(competitionId)
            _state.update { it.copy(results = if (r != null) it.results + (competitionId to r) else it.results) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            _state.update { it.copy(error = AppError.network(e.message, e)) }
        } finally {
            // Also on cancellation, otherwise the id would never be requested again.
            _state.update { it.copy(loadingResults = it.loadingResults - competitionId) }
        }
    }

    /** Loads the rounds of [competitionId] once; a failure is recorded in `roundsFailed` and retried by the next call. */
    suspend fun loadRounds(competitionId: Long) {
        if (competitionId in _state.value.rounds || competitionId in _state.value.loadingRounds) return
        _state.update { it.copy(loadingRounds = it.loadingRounds + competitionId, roundsFailed = it.roundsFailed - competitionId) }
        try {
            val r = service.getCompetitionRounds(competitionId)
            // An empty answer is treated like a failure so the user can retry instead of seeing "no detail".
            _state.update { it.copy(rounds = if (r != null && r.rounds.isNotEmpty()) it.rounds + (competitionId to r) else it.rounds,
                roundsFailed = if (r == null || r.rounds.isEmpty()) it.roundsFailed + competitionId else it.roundsFailed) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            Logger.d("FederationEventDetail", "rounds of $competitionId failed: ${e.message}")
            _state.update { it.copy(roundsFailed = it.roundsFailed + competitionId) }
        } finally {
            _state.update { it.copy(loadingRounds = it.loadingRounds - competitionId) }
        }
    }

    /** Loads the members of a team once; a failure is recorded in `rostersFailed` and retried by the next call. */
    suspend fun loadRoster(competitorId: String) {
        if (competitorId in _state.value.rosters || competitorId in _state.value.loadingRosters) return
        _state.update { it.copy(loadingRosters = it.loadingRosters + competitorId, rostersFailed = it.rostersFailed - competitorId) }
        try {
            val r = service.getTeamRoster(competitorId) ?: TeamRoster(emptyList())
            _state.update { it.copy(rosters = it.rosters + (competitorId to r)) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            Logger.d("FederationEventDetail", "roster of $competitorId failed: ${e.message}")
            _state.update { it.copy(rostersFailed = it.rostersFailed + competitorId) }
        } finally {
            _state.update { it.copy(loadingRosters = it.loadingRosters - competitorId) }
        }
    }
}
