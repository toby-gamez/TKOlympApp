package com.tkolymp.shared.competitivedata

import com.tkolymp.shared.competitions.CompetitionOfficial
import kotlinx.serialization.Serializable

@Serializable
data class DanceFederation(val code: String, val name: String)

@Serializable
data class FederationYear(val year: Int, val eventCount: Int, val mappedEventCount: Int)

@Serializable
data class FederationEventSummary(
    val id: Long,
    val name: String?,
    val startDate: String,
    val endDate: String?,
    val city: String?,
    val location: String?,
    val country: String?,
    val lat: Double?,
    val lng: Double?,
    val status: String,
    val competitionCount: Int,
    val hasResults: Boolean,
    /** CompetitionType names (CUP, RANKING, ...) of the competitions held at this event. */
    val types: Set<String> = emptySet()
) {
    val place: String? get() = city?.takeIf { it.isNotBlank() } ?: location?.takeIf { it.isNotBlank() }
    val isCancelled: Boolean get() = status == "CANCELLED"
    val hasCoordinates: Boolean get() = lat != null && lng != null
    /** 1..12, parsed from the ISO start date. */
    val month: Int get() = startDate.substring(5, 7).toInt()
}

@Serializable
data class FederationCompetitionSummary(
    val id: Long,
    val startDate: String,
    val competitionType: String?,
    val status: String,
    val participants: Int?,
    val categoryName: String?,
    val discipline: String?,
    val ageGroup: String?,
    val competitorClass: String?
)

@Serializable
data class FederationEventDetail(
    val id: Long,
    /** The federation's own event id and secondary id; ČSTS sign-up links are built from both. */
    val externalId: String? = null,
    val extraId: String? = null,
    val federation: String,
    val name: String?,
    val startDate: String,
    val endDate: String?,
    val city: String?,
    val location: String?,
    val country: String?,
    val streetAddress: String?,
    val postalCode: String?,
    val addressNote: String?,
    val contactName: String?,
    val contactPhone: String?,
    val contactEmail: String?,
    val websiteUrl: String?,
    val lat: Double?,
    val lng: Double?,
    val status: String,
    val organizer: String?,
    val competitions: List<FederationCompetitionSummary>,
    val officials: List<CompetitionOfficial> = emptyList()
)

@Serializable
data class FederationResultRow(
    val ranking: Int,
    val rankingTo: Int?,
    val pointGain: String?,
    val competitorName: String?,
    /** Federation competitor id (e.g. `csts:2495`); links the row to its per-round detail. Null in older saved copies. */
    val competitorId: String? = null,
    /** The API's `isFinal` flag (a ČSTS "final" credit), shown as "F" like on the old competition screens. */
    val isFinal: Boolean = false,
    /** True when the competitor (or a member of the pair) is a person from our club's people list. */
    val isClub: Boolean = false,
    /** CompetitorType name (COUPLE, TEAM, GROUP…). Null in older saved copies. */
    val competitorType: String? = null
) {
    val hasRoster: Boolean get() = competitorId != null && isTeamType(competitorType)
}

/** One non-cancelled entry of a competition. */
@Serializable
data class FederationEntryRow(
    val name: String,
    val competitorId: String? = null,
    val competitorType: String? = null,
    val isClub: Boolean = false
) {
    val hasRoster: Boolean get() = competitorId != null && isTeamType(competitorType)
}

/** Competitor types that have a list of members behind their name. */
private fun isTeamType(type: String?): Boolean = type == "TEAM" || type == "GROUP" || type == "FORMATION"

/**
 * The people of a team. The API keeps them per team, not per competition, so this is not necessarily the line-up that
 * danced at one event. Only ČSTS fills it in; it is empty for other federations.
 */
@Serializable
data class TeamRoster(val members: List<String>, val substitutes: List<String> = emptyList()) {
    val isEmpty: Boolean get() = members.isEmpty() && substitutes.isEmpty()
}

@Serializable
data class FederationCompetitionResults(
    val id: Long,
    val startDate: String,
    val competitionType: String?,
    val status: String,
    val participants: Int?,
    val categoryName: String?,
    val results: List<FederationResultRow>,
    val officials: List<CompetitionOfficial> = emptyList(),
    /** Names of the non-cancelled entries, sorted by name. */
    val entries: List<String> = emptyList(),
    /** The subset of [entries] that belongs to our club. */
    val clubEntries: Set<String> = emptySet(),
    /** The same entries as [entries] with the competitor's id and type. Empty in older saved copies. */
    val entryRows: List<FederationEntryRow> = emptyList()
) {
    /** [entryRows], or rows built from the plain names when an older saved copy has none. */
    fun entryRowsOrNames(): List<FederationEntryRow> =
        entryRows.ifEmpty { entries.map { FederationEntryRow(it, isClub = it in clubEntries) } }
}

/** The club result lists of the "Soutěžní data" screen. */
enum class HighlightKind { YEAR_ACHIEVEMENTS, HALL_OF_CHAMPIONS, LAST_WEEKEND }

/** One placement of a club competitor: [competitorName] finished [ranking]. in [categoryName] at [eventName]. */
@Serializable
data class FederationHighlight(
    val competitionId: Long,
    val eventId: Long?,
    val eventName: String?,
    val startDate: String,
    val competitionType: String?,
    val categoryName: String?,
    val ranking: Int,
    val rankingTo: Int?,
    val competitorId: String?,
    /** CompetitorType name: COUPLE, SOLO, DUO, TRIO, TEAM, GROUP, FORMATION. */
    val competitorType: String?,
    val competitorName: String?,
    val pointGain: String? = null,
    /** The API's `isFinal` flag, shown as "F". */
    val isFinal: Boolean = false
)

/** [rows] of one list plus the covered range, [since] to [until] both inclusive (ISO dates). */
@Serializable
data class ClubResults(val rows: List<FederationHighlight>, val since: String?, val until: String?)

/** [data] plus whether it is the saved copy served because the live request failed. */
data class LoadedData<T>(val data: T, val fromOffline: Boolean = false)

/** One dance of a round, [name] as the API names it (falls back to the dance code). */
@Serializable
data class RoundDance(val code: String, val name: String)

/**
 * One judge's mark of a dance. [value] is a placement (1..n) for SKATING_PLACES rounds and 1/0 for SKATING_MARKS
 * rounds (a cross or none).
 */
@Serializable
data class JudgeMark(val judgeLabel: String, val value: Int)

/** How one competitor did in one round: the marks per dance (judge order A, B, C…), per-dance results and the total. */
@Serializable
data class RoundCompetitorResult(
    val competitorId: String,
    val overallRanking: Int?,
    val overallRankingTo: Int?,
    val qualifiedNext: Boolean?,
    val overallScore: Double?,
    /** Per-dance result (a placement, or the number of crosses), in dance order; may be shorter than the dances. */
    val danceResults: List<Double?>,
    /** Marks keyed by dance code; absent when the round has no per-judge marks (e.g. AJS). */
    val marks: Map<String, List<JudgeMark>> = emptyMap()
)

/** [method] is the API's ScoringMethod: SKATING_MARKS (crosses), SKATING_PLACES (placements) or AJS_3_0. */
@Serializable
data class CompetitionRoundDetail(
    val label: String,
    val key: String,
    val method: String,
    val dances: List<RoundDance>,
    val results: List<RoundCompetitorResult>
)

/** Per-round detail of one competition, in competition order (e.g. semi-final, final). */
@Serializable
data class CompetitionRounds(val competitionId: Long, val rounds: List<CompetitionRoundDetail>) {
    /** The rounds [competitorId] took part in, with its result in each. Ids match ignoring the federation prefix. */
    fun forCompetitor(competitorId: String?): List<Pair<CompetitionRoundDetail, RoundCompetitorResult>> {
        val id = competitorId?.let(::bareCompetitorId) ?: return emptyList()
        return rounds.mapNotNull { r -> r.results.firstOrNull { bareCompetitorId(it.competitorId) == id }?.let { r to it } }
    }
}

/** `csts:2495` -> `2495`; the score list omits the federation prefix. */
fun bareCompetitorId(id: String): String = id.substringAfter(':')
