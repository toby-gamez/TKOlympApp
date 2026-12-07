package com.tkolymp.shared.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.json.AppJson
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.people.Cohort
import com.tkolymp.shared.people.CohortMembership
import com.tkolymp.shared.people.activeCohorts
import com.tkolymp.shared.people.PeopleService
import com.tkolymp.shared.people.Person
import com.tkolymp.shared.people.ScoreboardEntry
import com.tkolymp.shared.sync.OfflineKeys
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** A cohort that can be used to filter the leaderboard. */
@Immutable
data class LeaderboardGroup(val id: String, val name: String, val colorRgb: String? = null)

/** The point categories a scoreboard total is made of. */
enum class LeaderboardScoreCategory { LESSON, GROUP, EVENT, COMPETITION, MANUAL }

/** One line of a person's score breakdown; [share] is 0..1 of the person's total. */
@Immutable
data class LeaderboardScorePart(val category: LeaderboardScoreCategory, val points: Double, val share: Double)

/** Everything the detail sheet shows for one person. */
@Immutable
data class LeaderboardPersonDetail(
    val entry: ScoreboardEntry,
    val rank: Int,
    val totalPeople: Int,
    val parts: List<LeaderboardScorePart>,
    val groups: List<LeaderboardGroup>,
)

@Immutable
data class LeaderboardState(
    val rankings: List<ScoreboardEntry> = emptyList(),
    val peopleById: Map<String, Person> = emptyMap(),
    val seasons: List<SeasonSelection> = SeasonSelection.recent(),
    val selectedSeason: SeasonSelection = SeasonSelection.current(),
    val groups: List<LeaderboardGroup> = emptyList(),
    val selectedGroups: Set<String> = emptySet(),
    val displayed: List<ScoreboardEntry> = emptyList(),
    val selectedPerson: LeaderboardPersonDetail? = null,
    override val isLoading: Boolean = false,
    override val error: AppError? = null
) : ViewModelState

/** Pure leaderboard logic, kept out of the ViewModel so it can be unit-tested. */
object LeaderboardLogic {

    private fun JsonObject.str(key: String) = (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull

    /** Parses the people list stored offline by OfflineSyncManager. */
    fun parsePeopleJson(raw: String?): List<Person> {
        if (raw.isNullOrBlank()) return emptyList()
        val arr = try { AppJson.parseToJsonElement(raw) as? JsonArray } catch (_: Exception) { null } ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = obj.str("id") ?: return@mapNotNull null
            val memberships = (obj["cohortMembershipsList"] as? JsonArray)?.mapNotNull { mEl ->
                val mObj = mEl as? JsonObject ?: return@mapNotNull null
                val c = mObj["cohort"] as? JsonObject
                CohortMembership(
                    Cohort(c?.str("id"), c?.str("name"), c?.str("colorRgb"), c?.str("isVisible")?.let { it == "true" }),
                    mObj.str("since"),
                    mObj.str("until")
                )
            } ?: emptyList()
            Person(id, obj.str("firstName"), obj.str("lastName"), obj.str("prefixTitle"), obj.str("suffixTitle"), obj.str("birthDate"), memberships)
        }
    }

    /** Parses a scoreboard stored offline, keeping the per-category breakdown. */
    fun parseScoreboardJson(raw: String?): List<ScoreboardEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        val arr = try { AppJson.parseToJsonElement(raw) as? JsonArray } catch (_: Exception) { null } ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            ScoreboardEntry(
                ranking = obj.str("ranking")?.toIntOrNull()?.takeIf { it > 0 },
                personId = obj.str("personId")?.takeIf { it.isNotBlank() },
                personFirstName = obj.str("personFirstName"),
                personLastName = obj.str("personLastName"),
                totalScore = obj.str("totalScore")?.toDoubleOrNull(),
                lessonTotalScore = obj.str("lessonTotalScore")?.toDoubleOrNull(),
                groupTotalScore = obj.str("groupTotalScore")?.toDoubleOrNull(),
                eventTotalScore = obj.str("eventTotalScore")?.toDoubleOrNull(),
                manualTotalScore = obj.str("manualTotalScore")?.toDoubleOrNull(),
                competitionTotalScore = obj.str("competitionTotalScore")?.toDoubleOrNull(),
            )
        }
    }

    /** Active cohorts of one person. */
    fun groupsOf(person: Person?): List<LeaderboardGroup> =
        person?.cohortMembershipsList.orEmpty()
            .activeCohorts()
            .mapNotNull { c -> c.id?.let { LeaderboardGroup(it, c.name ?: it, c.colorRgb) } }
            .distinctBy { it.id }

    /** All active cohorts of the people who appear in [rankings], in first-seen order. */
    fun groupsFor(rankings: List<ScoreboardEntry>, peopleById: Map<String, Person>): List<LeaderboardGroup> =
        rankings.flatMap { e -> groupsOf(e.personId?.let { peopleById[it] }) }.distinctBy { it.id }

    /** Entries belonging to any of [selected] cohorts; an empty selection (or all of them) means no filter. */
    fun filter(
        rankings: List<ScoreboardEntry>,
        peopleById: Map<String, Person>,
        selected: Set<String>,
        allGroups: List<LeaderboardGroup>
    ): List<ScoreboardEntry> {
        if (selected.isEmpty() || allGroups.all { it.id in selected }) return rankings
        return rankings.filter { e ->
            groupsOf(e.personId?.let { peopleById[it] }).any { it.id in selected }
        }
    }

    /** The non-zero point categories of [entry], biggest first. */
    fun breakdown(entry: ScoreboardEntry): List<LeaderboardScorePart> {
        val raw = listOf(
            LeaderboardScoreCategory.LESSON to entry.lessonTotalScore,
            LeaderboardScoreCategory.GROUP to entry.groupTotalScore,
            LeaderboardScoreCategory.EVENT to entry.eventTotalScore,
            LeaderboardScoreCategory.COMPETITION to entry.competitionTotalScore,
            LeaderboardScoreCategory.MANUAL to entry.manualTotalScore,
        ).mapNotNull { (c, v) -> v?.takeIf { it != 0.0 }?.let { c to it } }
        val sum = entry.totalScore?.takeIf { it > 0.0 } ?: raw.sumOf { it.second }.takeIf { it > 0.0 }
        return raw
            .map { (c, v) -> LeaderboardScorePart(c, v, if (sum == null) 0.0 else (v / sum).coerceIn(0.0, 1.0)) }
            .sortedByDescending { it.points }
    }

    fun detail(entry: ScoreboardEntry, rankings: List<ScoreboardEntry>, peopleById: Map<String, Person>): LeaderboardPersonDetail {
        val rank = entry.ranking ?: (rankings.indexOf(entry) + 1)
        return LeaderboardPersonDetail(
            entry = entry,
            rank = rank,
            totalPeople = rankings.size,
            parts = breakdown(entry),
            groups = groupsOf(entry.personId?.let { peopleById[it] })
        )
    }
}

class LeaderboardViewModel(
    private val peopleService: PeopleService = ServiceLocator.peopleService
) : ViewModel() {
    private val _state = MutableStateFlow(LeaderboardState())
    val state: StateFlow<LeaderboardState> = _state.asStateFlow()

    private var loadRevision = 0
    private var seasonJob: Job? = null

    fun selectSeason(season: SeasonSelection) {
        if (season == _state.value.selectedSeason) return
        _state.value = _state.value.copy(selectedSeason = season, selectedPerson = null)
        seasonJob?.cancel()
        seasonJob = viewModelScope.launch { loadLeaderboard() }
    }

    fun toggleGroup(id: String) {
        val s = _state.value
        val next = if (id in s.selectedGroups) s.selectedGroups - id else s.selectedGroups + id
        _state.value = s.copy(selectedGroups = next, displayed = LeaderboardLogic.filter(s.rankings, s.peopleById, next, s.groups))
    }

    fun clearGroups() {
        val s = _state.value
        _state.value = s.copy(selectedGroups = emptySet(), displayed = s.rankings)
    }

    fun openPerson(entry: ScoreboardEntry) {
        val s = _state.value
        _state.value = s.copy(selectedPerson = LeaderboardLogic.detail(entry, s.rankings, s.peopleById))
    }

    fun closePerson() {
        _state.value = _state.value.copy(selectedPerson = null)
    }

    private suspend fun loadPeople(): List<Person> {
        val online = try {
            peopleService.fetchPeople()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        if (online.isNotEmpty()) return online
        return try {
            LeaderboardLogic.parsePeopleJson(ServiceLocator.offlineDataStorage.load(OfflineKeys.PEOPLE))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun loadOfflineScoreboard(): List<ScoreboardEntry> = try {
        ServiceLocator.offlineDataStorage.allKeys()
            .filter { it.startsWith(OfflineKeys.SCOREBOARD_PREFIX) }
            .firstNotNullOfOrNull { k ->
                LeaderboardLogic.parseScoreboardJson(ServiceLocator.offlineDataStorage.load(k)).takeIf { it.isNotEmpty() }
            } ?: emptyList()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    suspend fun loadLeaderboard() {
        val revision = ++loadRevision
        val season = _state.value.selectedSeason
        _state.value = _state.value.copy(isLoading = true, error = null)
        try {
            val people = loadPeople()
            val peopleById = people.associateBy { it.id }

            val fetched = try {
                peopleService.fetchScoreboard(null, season.start.toString(), season.end.toString())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            // The offline snapshot only covers the current season, so never show it for a past one.
            val list = if (fetched.isEmpty() && season == SeasonSelection.current()) loadOfflineScoreboard() else fetched
            if (revision != loadRevision) return

            val current = _state.value
            val groups = LeaderboardLogic.groupsFor(list, peopleById)
            val selected = current.selectedGroups.filterTo(mutableSetOf()) { id -> groups.any { it.id == id } }
            val reselected = current.selectedPerson?.entry?.personId?.let { pid -> list.find { it.personId == pid } }
            _state.value = current.copy(
                rankings = list,
                peopleById = peopleById,
                groups = groups,
                selectedGroups = selected,
                displayed = LeaderboardLogic.filter(list, peopleById, selected, groups),
                selectedPerson = reselected?.let { LeaderboardLogic.detail(it, list, peopleById) },
                isLoading = false
            )
        } catch (e: CancellationException) {
            throw e
        } catch (ex: Exception) {
            if (revision != loadRevision) return
            _state.value = _state.value.copy(
                isLoading = false,
                error = AppError.generic(ex.message ?: AppStrings.current.errorMessages.errorLoadingLeaderboard, ex)
            )
        }
    }
}
