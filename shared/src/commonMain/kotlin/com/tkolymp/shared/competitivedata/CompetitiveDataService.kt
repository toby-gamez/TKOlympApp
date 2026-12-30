package com.tkolymp.shared.competitivedata

import com.tkolymp.shared.competitions.CompetitionOfficial
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.Logger
import com.tkolymp.shared.graphql.GraphQlOperations
import com.tkolymp.shared.json.AppJson
import com.tkolymp.shared.network.IGraphQlClient
import com.tkolymp.shared.network.postAllNodes
import com.tkolymp.shared.storage.OfflineDataStorage
import com.tkolymp.shared.sync.OfflineKeys
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.withPermit
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import kotlinx.serialization.json.*
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource
import com.tkolymp.shared.utils.systemTimeZone
import com.tkolymp.shared.utils.safeInt

/** Reads the public "Soutěžní data" (federation events and competitions of CSTS, WDSF, SZTS). */
class CompetitiveDataService(
    private val client: IGraphQlClient = ServiceLocator.graphQlClient,
    private val cache: CacheService = ServiceLocator.cacheService,
    private val offline: OfflineDataStorage? = null
) : ICompetitiveDataService {

    override suspend fun getFederations(): List<DanceFederation> {
        cache.get<List<DanceFederation>>("cdata_federations")?.let { return it }
        val loaded = withOffline(OfflineKeys.CDATA_FEDERATIONS) {
            val resp = client.post(GraphQlOperations.Federations, JsonObject(emptyMap()))
            (resp.data()?.get("federationsList") as? JsonArray).orEmpty().mapNotNull {
                val o = it.jsonObject
                DanceFederation(o.str("code") ?: return@mapNotNull null, o.str("name") ?: return@mapNotNull null)
            }
        }
        if (loaded.data.isNotEmpty() && !loaded.fromOffline) cache.put("cdata_federations", loaded.data, ttl = 60.minutes)
        return loaded.data
    }

    override suspend fun getYears(federation: String): List<FederationYear> {
        val key = "cdata_years_$federation"
        cache.get<List<FederationYear>>(key)?.let { return it }
        val loaded = withOffline(OfflineKeys.cdataYears(federation)) {
            val resp = client.post(GraphQlOperations.FederationEventYears, buildJsonObject { put("code", federation) })
            (resp.data()?.get("federation")?.asObj()?.get("eventFacets")?.asObj()?.get("years") as? JsonArray)
                .orEmpty().mapNotNull {
                    val o = it as? JsonObject ?: return@mapNotNull null
                    FederationYear(o.int("year") ?: return@mapNotNull null, o.int("eventCount") ?: 0, o.int("mappedEventCount") ?: 0)
                }.sortedBy { it.year }
        }
        if (!loaded.fromOffline) cache.put(key, loaded.data, ttl = 15.minutes)
        return loaded.data
    }

    override suspend fun getEvents(federation: String, year: Int, forceRefresh: Boolean): LoadedData<List<FederationEventSummary>> {
        val key = "cdata_events_${federation}_$year"
        if (forceRefresh) cache.invalidate(key) else cache.get<List<FederationEventSummary>>(key)?.let { return LoadedData(it) }
        val loaded = withOffline(OfflineKeys.cdataEvents(federation, year)) {
            val vars = buildJsonObject {
                put("federation", federation)
                put("since", "$year-01-01")
                put("until", "${year + 1}-01-01")
            }
            val nodes = client.postAllNodes(GraphQlOperations.FederationEvents, "federationEvents", vars) ?: error("Malformed response")
            nodes.mapNotNull { parseSummary(it.jsonObject) }.sortedWith(compareBy({ it.startDate }, { it.name }))
        }
        // An empty "success" is a legitimate answer here (e.g. SZTS has no data yet) but is cached only briefly.
        if (!loaded.fromOffline) cache.put(key, loaded.data, ttl = if (loaded.data.isEmpty()) 1.minutes else 10.minutes)
        return loaded
    }

    override suspend fun getEventDetail(eventId: Long): FederationEventDetail? {
        val key = "cdata_event_$eventId"
        cache.get<FederationEventDetail>(key)?.let { return it }
        val loaded = withOfflineValue(OfflineKeys.cdataEventDetail(eventId)) { fetchEventDetail(eventId) }
        if (!loaded.fromOffline) loaded.data?.let { cache.put(key, it, ttl = 10.minutes) }
        return loaded.data
    }

    private suspend fun fetchEventDetail(eventId: Long): FederationEventDetail? {
        val resp = client.post(GraphQlOperations.FederationEventDetail, buildJsonObject { put("id", eventId.toString()) })
        val e = resp.data()?.get("federationEvent")?.asObj() ?: return null
        val comps = (e["competitions"]?.asObj()?.get("nodes") as? JsonArray).orEmpty().mapNotNull { n ->
            val o = n.jsonObject
            val cat = o["category"]?.asObj()
            FederationCompetitionSummary(
                id = o.str("id")?.toLongOrNull() ?: return@mapNotNull null,
                startDate = o.str("startDate") ?: return@mapNotNull null,
                competitionType = o.str("competitionType"),
                status = o.str("status") ?: "UNKNOWN",
                participants = o.int("participantsTotal"),
                categoryName = cat?.str("name"),
                discipline = cat?.str("discipline"),
                ageGroup = cat?.str("ageGroup"),
                competitorClass = cat?.str("class")
            )
        }
        val detail = FederationEventDetail(
            id = eventId,
            externalId = e.str("externalId"),
            extraId = e.str("extraId"),
            federation = e.str("federation") ?: "",
            name = e.str("name"), startDate = e.str("startDate") ?: return null, endDate = e.str("endDate"),
            city = e.str("city"), location = e.str("location"), country = e.str("country"),
            streetAddress = e.str("streetAddress"), postalCode = e.str("postalCode"), addressNote = e.str("addressNote"),
            contactName = e.str("contactName"), contactPhone = e.str("contactPhone"), contactEmail = e.str("contactEmail"),
            websiteUrl = e.str("websiteUrl"),
            lat = e.dbl("venueLat"), lng = e.dbl("venueLng"),
            status = e.str("status") ?: "UNKNOWN",
            organizer = e["organizingClub"]?.asObj()?.str("name"),
            competitions = comps,
            officials = parseOfficials(e)
        )
        return detail
    }

    override suspend fun getClubResults(kind: HighlightKind, year: Int?): ClubResults {
        val today = Clock.System.todayIn(systemTimeZone())
        val effectiveYear = if (kind == HighlightKind.YEAR_ACHIEVEMENTS) year ?: today.year else year
        val key = "cdata_club_results_${kind}_${effectiveYear}_$today"
        cache.get<ClubResults>(key)?.let { return it }
        // The offline key has no date: offline, the last list that had rows beats an empty one.
        val loaded = withOfflineValue(OfflineKeys.cdataClubResults(kind.name, effectiveYear), worthSaving = { it.rows.isNotEmpty() }) {
            fetchClubResultsFor(kind, effectiveYear, today)
        }
        val result = loaded.data!!
        if (!loaded.fromOffline) cacheClubResults(key, result)
        return result
    }

    private suspend fun fetchClubResultsFor(kind: HighlightKind, effectiveYear: Int?, today: LocalDate): ClubResults {
        val ids = clubPersonIds()
        return when (kind) {
            HighlightKind.LAST_WEEKEND -> {
                val monday = today.minus(today.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)
                // The current week, or the one before it while nothing has been danced yet.
                val current = fetchClubResults(ids, monday, monday.plus(7, DateTimeUnit.DAY), null, null)
                if (current.isNotEmpty()) {
                    ClubResults(current, monday.toString(), monday.plus(6, DateTimeUnit.DAY).toString())
                } else {
                    val previous = monday.minus(7, DateTimeUnit.DAY)
                    ClubResults(fetchClubResults(ids, previous, monday, null, null), previous.toString(), monday.minus(1, DateTimeUnit.DAY).toString())
                }
            }
            HighlightKind.YEAR_ACHIEVEMENTS ->
                ClubResults(fetchClubResults(ids, LocalDate(effectiveYear!!, 1, 1), LocalDate(effectiveYear + 1, 1, 1), null, CHAMPIONSHIP), null, null)
            HighlightKind.HALL_OF_CHAMPIONS ->
                ClubResults(
                    fetchClubResults(ids, effectiveYear?.let { LocalDate(it, 1, 1) }, effectiveYear?.let { LocalDate(it + 1, 1, 1) }, 3, CHAMPIONSHIP),
                    null, null
                )
        }
    }

    private suspend fun cacheClubResults(key: String, result: ClubResults) {
        // An empty answer is legitimate (a quiet week) but may also be the server under load: cache it briefly.
        cache.put(key, result, ttl = if (result.rows.isEmpty()) 1.minutes else 15.minutes)
    }

    /** People of the club that have a federation competitor; the result query is filtered by them. */
    private suspend fun clubPersonIds(): List<Long> {
        cache.get<List<Long>>(CLUB_IDS_KEY)?.let { return it }
        val nodes = client.postAllNodes(GraphQlOperations.CompetitionClubPeople, "people") ?: error("Malformed response")
        val ids = nodes.mapNotNull { n ->
            val obj = n.asObj() ?: return@mapNotNull null
            val hasCompetitor = (obj["federationPeople"]?.asObj()?.get("nodes") as? JsonArray)?.any { fp ->
                (fp.asObj()?.get("competitorComponents")?.asObj()?.int("totalCount") ?: 0) > 0
            } ?: false
            if (hasCompetitor) obj.str("id")?.toLongOrNull() else null
        }
        cache.put(CLUB_IDS_KEY, ids, ttl = 60.minutes)
        return ids
    }

    private suspend fun fetchClubResults(ids: List<Long>, since: LocalDate?, until: LocalDate?, maxRanking: Int?, type: String?): List<FederationHighlight> {
        if (ids.isEmpty()) return emptyList()
        val gate = kotlinx.coroutines.sync.Semaphore(CHUNK_CONCURRENCY)
        val rows = coroutineScope {
            ids.chunked(CHUNK_SIZE).map { chunk ->
                async { gate.withPermit {
                    val vars = buildJsonObject {
                        since?.let { put("since", it.toString()) }
                        until?.let { put("until", it.toString()) }
                        put("personIds", JsonArray(chunk.map { JsonPrimitive(it.toString()) }))
                        maxRanking?.let { put("maxRanking", it) }
                        type?.let { put("types", buildJsonArray { add(it) }) }
                    }
                    client.postAllNodes(GraphQlOperations.FederationHighlights, "competitionResults", vars) ?: error("Malformed response")
                } }
            }.awaitAll().flatten()
        }
        return rows.mapNotNull { n ->
            val o = n.asObj() ?: return@mapNotNull null
            val comp = o["competition"]?.asObj() ?: return@mapNotNull null
            val competitor = o["competitor"]?.asObj()
            FederationHighlight(
                competitionId = comp.str("id")?.toLongOrNull() ?: return@mapNotNull null,
                eventId = comp["event"]?.asObj()?.str("id")?.toLongOrNull(),
                eventName = comp["event"]?.asObj()?.str("name"),
                startDate = comp.str("startDate") ?: return@mapNotNull null,
                competitionType = comp.str("competitionType"),
                categoryName = comp["category"]?.asObj()?.str("name"),
                ranking = o.int("ranking") ?: return@mapNotNull null,
                rankingTo = o.int("rankingTo"),
                competitorId = competitor?.str("id"),
                competitorType = competitor?.str("competitorType"),
                competitorName = competitor?.str("name")?.takeIf { it.isNotBlank() }
                    ?: (competitor?.get("peopleList") as? JsonArray)?.mapNotNull { it.asObj()?.str("name") }
                        ?.joinToString(" - ")?.takeIf { it.isNotBlank() },
                pointGain = o.str("pointGain"),
                isFinal = (o["isFinal"] as? JsonPrimitive)?.booleanOrNull ?: false
            )
        }.distinctBy { it.competitionId to it.competitorId }
            .sortedWith(compareByDescending<FederationHighlight> { it.startDate }.thenBy { it.eventName }.thenBy { it.categoryName }.thenBy { it.ranking })
    }

    override suspend fun getCompetitionResults(competitionId: Long): FederationCompetitionResults? {
        val key = "cdata_results_$competitionId"
        cache.get<FederationCompetitionResults>(key)?.let { return it }
        val loaded = withOfflineValue(OfflineKeys.cdataResults(competitionId)) { fetchCompetitionResults(competitionId) }
        if (!loaded.fromOffline) loaded.data?.let { cache.put(key, it, ttl = 10.minutes) }
        return loaded.data
    }

    override suspend fun getEventResults(eventId: Long): Map<Long, FederationCompetitionResults> {
        val key = "cdata_event_results_$eventId"
        cache.get<Map<Long, FederationCompetitionResults>>(key)?.let { return it }
        val started = TimeSource.Monotonic.markNow()
        val resp = client.post(GraphQlOperations.FederationEventResults, buildJsonObject { put("id", eventId.toString()) })
        val nodes = resp.data()?.get("federationEvent")?.asObj()?.get("competitions")?.asObj()?.get("nodes") as? JsonArray
            ?: error("Malformed response")
        val results = nodes.mapNotNull { n ->
            val o = n.asObj() ?: return@mapNotNull null
            parseCompetitionResults(o.str("id")?.toLongOrNull() ?: return@mapNotNull null, o)
        }.associateBy { it.id }
        Logger.d("CompetitiveDataService", "results of event $eventId: ${results.size} competitions in ${started.elapsedNow()}")
        // One batch write: saving discipline by discipline rewrites the offline index every time.
        try {
            offline?.saveAll(results.entries.associate { (id, r) -> OfflineKeys.cdataResults(id) to AppJson.encodeToString(r) })
        } catch (e: CancellationException) { throw e } catch (e: Exception) { Logger.d("CompetitiveDataService", "offline save of event $eventId results failed: ${e.message}") }
        results.forEach { (id, r) -> cache.put("cdata_results_$id", r, ttl = 10.minutes) }
        if (results.isNotEmpty()) cache.put(key, results, ttl = 10.minutes)
        return results
    }

    override suspend fun getCompetitionRounds(competitionId: Long): CompetitionRounds? {
        val key = "cdata_rounds_$competitionId"
        cache.get<CompetitionRounds>(key)?.let { return it }
        val resp = client.post(GraphQlOperations.FederationCompetitionRounds, buildJsonObject { put("id", competitionId.toString()) })
        val c = resp.data()?.get("competition")?.asObj() ?: return null
        val rounds = parseRounds(competitionId, c)
        // Empty rounds are not cached: the server has been seen to answer "success" with nothing under load.
        if (rounds.rounds.isNotEmpty()) cache.put(key, rounds, ttl = 10.minutes)
        return rounds
    }

    override suspend fun getTeamRoster(competitorId: String): TeamRoster? {
        val key = "cdata_roster_$competitorId"
        cache.get<TeamRoster>(key)?.let { return it }
        val loaded = withOfflineValue(OfflineKeys.cdataRoster(competitorId), worthSaving = { !it.isEmpty }) { fetchTeamRoster(competitorId) }
        if (!loaded.fromOffline) loaded.data?.let { cache.put(key, it, ttl = if (it.isEmpty) 1.minutes else 10.minutes) }
        return loaded.data
    }

    private suspend fun fetchTeamRoster(competitorId: String): TeamRoster? {
        val resp = client.post(GraphQlOperations.FederationTeamRoster, buildJsonObject { put("id", competitorId) })
        val c = resp.data()?.get("federationCompetitor")?.asObj() ?: return null
        val people = (c["components"]?.asObj()?.get("nodes") as? JsonArray).orEmpty().mapNotNull { n ->
            val o = n.asObj() ?: return@mapNotNull null
            val person = o["person"]?.asObj()
            val name = person?.str("canonicalName")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Triple(name, person?.str("lastName") ?: name, o.str("role") == "SUBSTITUTE")
        }.sortedWith(compareBy({ it.second }, { it.first }))
        val (substitutes, members) = people.partition { it.third }
        return TeamRoster(members.map { it.first }, substitutes.map { it.first })
    }

    internal fun parseRounds(competitionId: Long, c: JsonObject): CompetitionRounds {
        val rounds = (c["roundsList"] as? JsonArray).orEmpty().mapNotNull { n ->
            val r = n.asObj() ?: return@mapNotNull null
            val dances = (r["dancesList"] as? JsonArray).orEmpty().mapNotNull { d ->
                val o = d.asObj() ?: return@mapNotNull null
                val code = o.str("danceCode") ?: return@mapNotNull null
                val name = o["danceProgramDanceByDanceProgramIdAndDanceCode"]?.asObj()?.get("danceByDanceCode")?.asObj()?.str("name")
                (o.int("danceOrder") ?: 0) to RoundDance(code, name?.takeIf { it.isNotBlank() } ?: code)
            }.sortedBy { it.first }.map { it.second }
            // Judges in the order of their labels (A, B, C…), the order the printed score sheets use.
            val judgeLabels = (r["judgesList"] as? JsonArray).orEmpty().mapNotNull { j ->
                val o = j.asObj() ?: return@mapNotNull null
                val id = o.str("personJudgeId") ?: return@mapNotNull null
                bareCompetitorId(id) to (o.str("judgeLabel") ?: o.int("judgeIndex")?.toString() ?: "?")
            }.toMap()
            // competitor id -> dance code -> marks
            val marks = HashMap<String, HashMap<String, MutableList<JudgeMark>>>()
            (r["judgeScoresList"] as? JsonArray).orEmpty().forEach { s ->
                val o = s.asObj() ?: return@forEach
                val competitor = o.str("competitorId")?.let(::bareCompetitorId) ?: return@forEach
                val dance = o.str("danceCode") ?: return@forEach
                val judge = o.str("judgePersonId")?.let(::bareCompetitorId) ?: return@forEach
                val component = o.str("component")
                if (component != "MARK" && component != "PLACES") return@forEach
                val value = o.str("score")?.toDoubleOrNull()?.toInt() ?: return@forEach
                marks.getOrPut(competitor) { HashMap() }.getOrPut(dance) { ArrayList() }
                    .add(JudgeMark(judgeLabels[judge] ?: "?", value))
            }
            val results = (r["resultsList"] as? JsonArray).orEmpty().mapNotNull { x ->
                val o = x.asObj() ?: return@mapNotNull null
                val id = o.str("competitorId") ?: return@mapNotNull null
                RoundCompetitorResult(
                    competitorId = id,
                    overallRanking = o.int("overallRanking"),
                    overallRankingTo = o.int("overallRankingTo"),
                    qualifiedNext = (o["qualifiedNext"] as? JsonPrimitive)?.booleanOrNull,
                    overallScore = o.str("overallScore")?.toDoubleOrNull(),
                    danceResults = (o["danceResults"] as? JsonArray).orEmpty().map { (it as? JsonPrimitive)?.doubleOrNull },
                    marks = marks[bareCompetitorId(id)].orEmpty().mapValues { (_, v) -> v.sortedBy { it.judgeLabel } }
                )
            }.sortedWith(compareBy(nullsLast()) { it.overallRanking })
            CompetitionRoundDetail(
                label = r.str("roundLabel") ?: r.str("roundKey") ?: "",
                key = r.str("roundKey") ?: "",
                method = r.str("scoringMethod") ?: "",
                dances = dances,
                results = results
            ) to (r.int("roundIndex") ?: 0)
        }.sortedBy { it.second }.map { it.first }
        return CompetitionRounds(competitionId, rounds)
    }

    private suspend fun fetchCompetitionResults(competitionId: Long): FederationCompetitionResults? {
        val resp = client.post(GraphQlOperations.FederationCompetitionResults, buildJsonObject { put("id", competitionId.toString()) })
        val c = resp.data()?.get("competition")?.asObj() ?: return null
        return parseCompetitionResults(competitionId, c)
    }

    private fun parseCompetitionResults(competitionId: Long, c: JsonObject): FederationCompetitionResults {
        val rows = (c["resultsList"] as? JsonArray).orEmpty().mapNotNull { n ->
            val o = n.jsonObject
            val competitor = o["competitor"]?.asObj()
            val name = competitor?.str("name")?.takeIf { it.isNotBlank() }
                ?: (competitor?.get("peopleList") as? JsonArray)?.mapNotNull { it.asObj()?.str("name") }
                    ?.joinToString(" - ")?.takeIf { it.isNotBlank() }
            FederationResultRow(
                o.int("ranking") ?: return@mapNotNull null, o.int("rankingTo"), o.str("pointGain"), name,
                competitorId = competitor?.str("id"),
                isFinal = (o["isFinal"] as? JsonPrimitive)?.booleanOrNull ?: false,
                isClub = competitor?.let(::isClubCompetitor) ?: false,
                competitorType = competitor?.str("competitorType")
            )
        }
        val entryRows = (c["entriesList"] as? JsonArray).orEmpty().mapNotNull { n ->
            val e = n.asObj() ?: return@mapNotNull null
            if ((e["cancelled"] as? JsonPrimitive)?.booleanOrNull == true) return@mapNotNull null
            val competitor = e["competitor"]?.asObj()
            val name = competitor?.str("name")?.takeIf { it.isNotBlank() }
                ?: (competitor?.get("peopleList") as? JsonArray)?.mapNotNull { it.asObj()?.str("name") }
                    ?.joinToString(" - ")?.takeIf { it.isNotBlank() }
            name?.let { FederationEntryRow(it, competitor?.str("id"), competitor?.str("competitorType"), competitor?.let(::isClubCompetitor) ?: false) }
        }.sortedBy { it.name }
        return FederationCompetitionResults(
            id = competitionId,
            startDate = c.str("startDate") ?: "",
            competitionType = c.str("competitionType"),
            status = c.str("status") ?: "UNKNOWN",
            participants = c.int("participantsTotal"),
            categoryName = c["category"]?.asObj()?.str("name"),
            results = rows,
            officials = parseOfficials(c),
            entries = entryRows.map { it.name },
            clubEntries = entryRows.filter { it.isClub }.map { it.name }.toSet(),
            entryRows = entryRows
        )
    }

    /** The API links a federation competitor to our own people (by id) through `peopleList`; it is empty for outsiders. */
    private fun isClubCompetitor(competitor: JsonObject): Boolean =
        (competitor["peopleList"] as? JsonArray).orEmpty().isNotEmpty()

    // Event-level lists repeat a person once per discipline, so identical person+role rows are collapsed.
    private fun parseOfficials(o: JsonObject): List<CompetitionOfficial> =
        (o["officials"]?.asObj()?.get("nodes") as? JsonArray).orEmpty().mapNotNull { n ->
            val r = n.asObj() ?: return@mapNotNull null
            CompetitionOfficial(r["person"]?.asObj()?.str("canonicalName"), r.str("role"), r.str("judgeLabel"))
        }.distinctBy { it.name to it.role }

    private fun parseSummary(o: JsonObject): FederationEventSummary? = FederationEventSummary(
        id = o.str("id")?.toLongOrNull() ?: return null,
        name = o.str("name"),
        startDate = o.str("startDate") ?: return null,
        endDate = o.str("endDate"),
        city = o.str("city"), location = o.str("location"), country = o.str("country"),
        lat = o.dbl("venueLat"), lng = o.dbl("venueLng"),
        status = o.str("status") ?: "UNKNOWN",
        competitionCount = o["competitions"]?.asObj()?.int("totalCount") ?: 0,
        types = COMPETITION_TYPES.filter { (o["type$it"]?.asObj()?.int("totalCount") ?: 0) > 0 }.toSet(),
        hasResults = (o["completedCompetitions"]?.asObj()?.int("totalCount") ?: 0) > 0
    )

    /**
     * Runs [fetch]; on success saves the result for offline use, on failure serves the saved copy (or rethrows when
     * there is none). An empty result never overwrites a non-empty saved copy: the server has been seen to answer
     * "success" with nothing under load.
     */
    private suspend inline fun <reified T : Collection<*>> withOffline(key: String, fetch: () -> T): LoadedData<T> {
        val store = offline
        try {
            val fresh = fetch()
            if (store != null) try {
                if (fresh.isNotEmpty() || load<T>(store, key).isNullOrEmpty()) store.save(key, AppJson.encodeToString(fresh))
            } catch (e: CancellationException) { throw e } catch (e: Exception) { Logger.d("CompetitiveDataService", "offline save $key failed: ${e.message}") }
            return LoadedData(fresh)
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            val saved = store?.let { load<T>(it, key) } ?: throw e
            Logger.d("CompetitiveDataService", "serving saved $key: ${e.message}")
            return LoadedData(saved, fromOffline = true)
        }
    }

    /** [withOffline] for a single value; a null answer (not found) is passed through and never saved. */
    private suspend inline fun <reified T : Any> withOfflineValue(
        key: String,
        worthSaving: (T) -> Boolean = { true },
        fetch: () -> T?
    ): LoadedData<T?> {
        val store = offline
        try {
            val fresh = fetch()
            if (fresh != null && store != null && worthSaving(fresh)) try {
                store.save(key, AppJson.encodeToString(fresh))
            } catch (e: CancellationException) { throw e } catch (e: Exception) { Logger.d("CompetitiveDataService", "offline save $key failed: ${e.message}") }
            return LoadedData(fresh)
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            val saved = store?.let { load<T>(it, key) } ?: throw e
            Logger.d("CompetitiveDataService", "serving saved $key: ${e.message}")
            return LoadedData(saved, fromOffline = true)
        }
    }

    private suspend inline fun <reified T> load(store: OfflineDataStorage, key: String): T? =
        try { store.load(key)?.let { AppJson.decodeFromString<T>(it) } } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    private companion object {
        const val CHUNK_SIZE = 25
        const val CHUNK_CONCURRENCY = 3
        const val CHAMPIONSHIP = "CHAMPIONSHIP"
        const val CLUB_IDS_KEY = "competitions_club_person_ids"
        val COMPETITION_TYPES = listOf("CUP", "RANKING", "LEAGUE", "CHAMPIONSHIP", "TOP_LEVEL", "SUPER_LEAGUE", "G_CUP")
    }

    private fun JsonElement.asObj(): JsonObject? = this as? JsonObject
    private fun JsonElement.data(): JsonObject? = (this as? JsonObject)?.get("data") as? JsonObject
    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
    private fun JsonObject.int(k: String): Int? = (this[k] as? JsonPrimitive)?.safeInt
    private fun JsonObject.dbl(k: String): Double? = (this[k] as? JsonPrimitive)?.doubleOrNull
}
