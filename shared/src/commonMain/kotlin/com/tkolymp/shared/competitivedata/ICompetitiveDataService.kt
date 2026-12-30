package com.tkolymp.shared.competitivedata

interface ICompetitiveDataService {
    suspend fun getFederations(): List<DanceFederation>
    suspend fun getYears(federation: String): List<FederationYear>
    suspend fun getEvents(federation: String, year: Int, forceRefresh: Boolean = false): LoadedData<List<FederationEventSummary>>
    suspend fun getEventDetail(eventId: Long): FederationEventDetail?
    /**
     * The club's placements for [kind]. [year] limits the two championship lists (YEAR_ACHIEVEMENTS defaults to the
     * current year, HALL_OF_CHAMPIONS to all years); LAST_WEEKEND ignores it.
     */
    suspend fun getClubResults(kind: HighlightKind, year: Int? = null): ClubResults
    /** Results and entries of every discipline of an event in one request, keyed by competition id. Throws on failure. */
    suspend fun getEventResults(eventId: Long): Map<Long, FederationCompetitionResults>
    suspend fun getCompetitionResults(competitionId: Long): FederationCompetitionResults?
    /** Rounds, dances and per-judge marks of one competition. Loaded on demand; null when the competition is unknown. */
    suspend fun getCompetitionRounds(competitionId: Long): CompetitionRounds?
    /** Members and substitutes of a team by its federation competitor id (`csts:83421`); null when the team is unknown. */
    suspend fun getTeamRoster(competitorId: String): TeamRoster?
}
