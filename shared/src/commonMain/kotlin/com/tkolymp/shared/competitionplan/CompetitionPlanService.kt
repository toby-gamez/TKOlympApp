package com.tkolymp.shared.competitionplan

import com.tkolymp.shared.Logger
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.club.ClubService
import com.tkolymp.shared.graphql.GraphQlOperations
import com.tkolymp.shared.network.IGraphQlClient
import com.tkolymp.shared.network.postAllNodes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

interface ICompetitionPlanService {
    /**
     * Competitions from [since] (inclusive) to [until] (exclusive, ISO dates) that [target] can enter or is already
     * entered in, across ČSTS, WDSF and SZTŠ. Throws when the ČSTS/WDSF suggestions cannot be loaded.
     */
    suspend fun getPlan(target: PlanTarget, since: String, until: String): List<PlannedCompetition>

    /** People, active couples and cohorts of the club, for picking a target other than oneself. */
    suspend fun getTargetOptions(): PlanTargetOptions
}

// ČSTS and WDSF eligibility (class, discipline, age group, gender, leagues) is decided by the server's
// `competitionSuggestionsList`, which needs event ids, so the events with any suggestion are read first
// (`federationEvents` with `suggestedFor`). The server does not check whether a WDSF license is still valid, so
// WDSF suggestions are dropped here unless every member holds an active athlete license for the category's
// division. SZTŠ is not covered by the server at all: its categories are matched here against the SZTŠ categories
// the target's competitors have progress in.
class CompetitionPlanService(
    private val client: IGraphQlClient = ServiceLocator.graphQlClient,
    private val cache: CacheService = ServiceLocator.cacheService,
    private val clubService: () -> ClubService = { ServiceLocator.clubService },
    private val activePersonId: suspend () -> String? = { ServiceLocator.userStorage.getPersonId() }
) : ICompetitionPlanService {

    override suspend fun getPlan(target: PlanTarget, since: String, until: String): List<PlannedCompetition> {
        // No linked person (e.g. profile not fetched yet): nothing to plan, which is not an error.
        val myId = if (target is PlanTarget.Mine) activePersonId()?.toLongOrNull() ?: return emptyList() else null
        val key = "competition_plan_${targetKey(target, myId)}_${since}_$until"
        cache.get<List<PlannedCompetition>>(key)?.let { return it }

        val suggested = suggestions(target, myId, since, until)
        // SZTŠ is best effort: a failure there must not hide the ČSTS/WDSF list.
        val szts = try { sztsPlan(target, myId, since, until) } catch (e: CancellationException) { throw e } catch (e: Exception) {
            Logger.d(TAG, "SZTŠ matching failed: ${e.message}")
            emptyList()
        }
        val plan = (suggested + szts).sortedForPlan()
        try { cache.put(key, plan, ttl = 10.minutes) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        return plan
    }

    private fun targetKey(target: PlanTarget, myId: Long?): String = when (target) {
        PlanTarget.Mine -> "p$myId"
        is PlanTarget.Person -> "p${target.id}"
        is PlanTarget.Couple -> "c${target.id}"
        is PlanTarget.Cohort -> "g${target.id}"
    }

    private fun competitorCondition(target: PlanTarget, myId: Long?): JsonObject = buildJsonObject {
        when (target) {
            PlanTarget.Mine -> put("personIds", JsonArray(listOf(JsonPrimitive(myId.toString()))))
            is PlanTarget.Person -> put("personIds", JsonArray(listOf(JsonPrimitive(target.id.toString()))))
            is PlanTarget.Couple -> put("coupleId", JsonPrimitive(target.id.toString()))
            is PlanTarget.Cohort -> put("cohortId", JsonPrimitive(target.id.toString()))
        }
    }

    // ---- ČSTS + WDSF via the server's suggestions ----

    private class Suggestion(val row: PlannedCompetition, val members: List<Long>, val series: String?)

    private suspend fun suggestions(target: PlanTarget, myId: Long?, since: String, until: String): List<PlannedCompetition> {
        val competitor = competitorCondition(target, myId)
        val eventNodes = client.postAllNodes(
            GraphQlOperations.PlanSuggestedEvents, "federationEvents",
            buildJsonObject {
                put("since", JsonPrimitive(since))
                put("until", JsonPrimitive(until))
                put("competitor", competitor)
            }
        ) ?: error("federationEvents response has no nodes")
        val eventIds = eventNodes.mapNotNull { (it as? JsonObject)?.str("id") }.distinct()
        if (eventIds.isEmpty()) return emptyList()

        val rows = mutableListOf<Suggestion>()
        for (chunk in eventIds.chunked(EVENT_CHUNK)) {
            var offset = 0
            for (page in 0 until MAX_PAGES) {
                val vars = buildJsonObject {
                    put("eventIds", JsonArray(chunk.map { JsonPrimitive(it) }))
                    put("since", JsonPrimitive(since))
                    put("until", JsonPrimitive(until))
                    competitor.forEach { (k, v) -> put(k, v) }
                    put("first", JsonPrimitive(PAGE_SIZE))
                    put("offset", JsonPrimitive(offset))
                }
                val resp = client.post(GraphQlOperations.PlanCompetitionSuggestions, vars)
                val list = (resp as? JsonObject)?.obj("data")?.get("competitionSuggestionsList") as? JsonArray
                    ?: error("competitionSuggestionsList missing")
                list.mapNotNullTo(rows) { parseSuggestion(it as? JsonObject) }
                if (list.size < PAGE_SIZE) break
                offset += PAGE_SIZE
            }
        }
        val unique = rows.distinctBy { Triple(it.row.competitionId, it.row.competitorName, it.row.status) }
        return filterWdsfLicenses(unique)
    }

    private fun parseSuggestion(rec: JsonObject?): Suggestion? {
        rec ?: return null
        val c = rec.obj("competition") ?: return null
        val id = c.str("id")?.toLongOrNull() ?: return null
        val event = c.obj("event")
        if (c.str("status") == "CANCELLED" || event?.str("status") == "CANCELLED") return null
        val status = when (rec.str("status")) {
            "registered" -> PlanStatus.REGISTERED
            "cancelled" -> PlanStatus.CANCELLED
            else -> PlanStatus.SUGGESTED
        }
        val person = rec.obj("person")
        val couple = rec.obj("couple")
        val man = couple?.obj("man")
        val woman = couple?.obj("woman")
        val name = if (couple != null) {
            listOfNotNull(man?.str("name"), woman?.str("name")).filter { it.isNotBlank() }.joinToString(" – ")
                .ifBlank { couple.str("name") }
        } else person?.str("name")
        val members = if (couple != null) listOfNotNull(man?.str("id")?.toLongOrNull(), woman?.str("id")?.toLongOrNull())
        else listOfNotNull(person?.str("id")?.toLongOrNull())
        val category = c.obj("category")
        return Suggestion(
            row = PlannedCompetition(
                competitionId = id,
                federation = c.str("federation")?.lowercase() ?: "",
                date = c.str("startDate") ?: return null,
                checkInEnd = c.str("checkInEnd"),
                competitionType = c.str("competitionType"),
                categoryName = category?.str("name"),
                eventId = event?.str("id")?.toLongOrNull(),
                eventName = event?.str("name"),
                place = event?.str("city")?.takeIf { it.isNotBlank() } ?: event?.str("location"),
                competitorName = name,
                status = status
            ),
            members = members,
            series = category?.str("series")
        )
    }

    /** Drops WDSF suggestions whose members have no valid license; entries already made are always kept. */
    private suspend fun filterWdsfLicenses(rows: List<Suggestion>): List<PlannedCompetition> {
        val toCheck = rows.filter { it.row.federation == FEDERATION_WDSF && it.row.status == PlanStatus.SUGGESTED }
        val licenses = loadLicenses(toCheck.flatMap { it.members }.distinct())
        return rows.filter { s ->
            if (s !in toCheck) return@filter true
            val perMember = s.members.map { licenses[it] }
            // A member whose licenses could not be read is not held against the suggestion.
            if (perMember.any { it == null }) return@filter true
            wdsfLicensesAllow(s.series, perMember.filterNotNull(), s.row.date)
        }.map { it.row }
    }

    private suspend fun loadLicenses(ids: List<Long>): Map<Long, List<AthleteLicense>?> = coroutineScope {
        val gate = Semaphore(CONCURRENCY)
        ids.map { id -> async { id to gate.withPermit { licensesOf(id) } } }.awaitAll().toMap()
    }

    private suspend fun licensesOf(personId: Long): List<AthleteLicense>? {
        val key = "competition_plan_wdsf_licenses_$personId"
        cache.get<List<AthleteLicense>>(key)?.let { return it }
        return try {
            val resp = client.post(GraphQlOperations.PlanWdsfLicenses, buildJsonObject { put("id", JsonPrimitive(personId.toString())) })
            val person = (resp as? JsonObject)?.obj("data")?.obj("person") ?: return emptyList()
            val list = person.nodes("federationPeople").flatMap { fp ->
                fp.nodes("licenses").mapNotNull { l ->
                    AthleteLicense(
                        discipline = l.str("discipline") ?: return@mapNotNull null,
                        status = l.str("status") ?: return@mapNotNull null,
                        validUntil = l.str("validUntil")
                    )
                }
            }
            cache.put(key, list, ttl = 1.hours)
            list
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            Logger.d(TAG, "licenses of $personId failed: ${e.message}")
            null
        }
    }

    // ---- SZTŠ, matched in the app ----

    private suspend fun sztsPlan(target: PlanTarget, myId: Long?, since: String, until: String): List<PlannedCompetition> {
        val profiles: List<SztsProfile> = when (target) {
            PlanTarget.Mine -> sztsProfiles(myId!!)
            is PlanTarget.Person -> sztsProfiles(target.id)
            is PlanTarget.Couple -> {
                val (man, woman) = coupleMembers(target.id) ?: return emptyList()
                val womanCompetitors = sztsProfiles(woman).map { it.competitorId }.toSet()
                // The couple's own competitor is the one both partners are part of.
                sztsProfiles(man).filter { it.competitorType == "COUPLE" && it.competitorId in womanCompetitors }
                    .map { it.copy(competitorName = target.name) }
            }
            is PlanTarget.Cohort -> {
                val members = clubService().fetchCohort(target.id.toString())?.members.orEmpty()
                    .filter { !it.isTrainer }.mapNotNull { it.id.toLongOrNull() }.take(MAX_COHORT_PEOPLE)
                coroutineScope {
                    val gate = Semaphore(CONCURRENCY)
                    members.map { id -> async { gate.withPermit { sztsProfiles(id) } } }.awaitAll().flatten()
                }
            }
        }
        if (profiles.isEmpty()) return emptyList()

        val competitions = client.postAllNodes(
            GraphQlOperations.PlanSztsCompetitions, "competitions",
            buildJsonObject { put("since", JsonPrimitive(since)); put("until", JsonPrimitive(until)) }
        ) ?: return emptyList()

        val out = mutableListOf<PlannedCompetition>()
        for (node in competitions) {
            val c = node as? JsonObject ?: continue
            val event = c.obj("event")
            if (c.str("status") == "CANCELLED" || event?.str("status") == "CANCELLED") continue
            val id = c.str("id")?.toLongOrNull() ?: continue
            val date = c.str("startDate") ?: continue
            val cat = c.obj("category") ?: continue
            val category = SztsCategory(
                series = cat.str("series"),
                discipline = cat.str("discipline"),
                competitorClass = cat.str("class"),
                competitorType = cat.str("competitorType"),
                ageGroup = cat.str("ageGroup"),
                genderGroup = cat.str("genderGroup")
            )
            profiles.filter { sztsMatches(it, category) }.distinctBy { it.competitorId }.forEach { p ->
                out += PlannedCompetition(
                    competitionId = id,
                    federation = FEDERATION_SZTS,
                    date = date,
                    checkInEnd = c.str("checkInEnd"),
                    competitionType = c.str("competitionType"),
                    categoryName = cat.str("name"),
                    eventId = event?.str("id")?.toLongOrNull(),
                    eventName = event?.str("name"),
                    place = event?.str("city")?.takeIf { it.isNotBlank() } ?: event?.str("location"),
                    competitorName = p.competitorName,
                    status = PlanStatus.SUGGESTED
                )
            }
        }
        return out
    }

    /** Active SZTŠ competitors of [personId], one profile per category they have progress in. */
    private suspend fun sztsProfiles(personId: Long): List<SztsProfile> {
        val key = "competition_plan_szts_profile_$personId"
        cache.get<List<SztsProfile>>(key)?.let { return it }
        val resp = client.post(GraphQlOperations.PlanSztsProfile, buildJsonObject { put("id", JsonPrimitive(personId.toString())) })
        val person = (resp as? JsonObject)?.obj("data")?.obj("person") ?: return emptyList()
        val personName = person.str("name")
        val gender = person.str("gender")
        val list = person.nodes("federationCategoryProgresses").mapNotNull { n ->
            val comp = n.obj("competitor") ?: return@mapNotNull null
            if (comp.str("federation")?.lowercase() != FEDERATION_SZTS) return@mapNotNull null
            if ((comp["active"] as? JsonPrimitive)?.booleanOrNull == false) return@mapNotNull null
            val cat = n.obj("category") ?: return@mapNotNull null
            val type = comp.str("competitorType") ?: cat.str("competitorType") ?: return@mapNotNull null
            SztsProfile(
                competitorId = comp.str("id") ?: return@mapNotNull null,
                competitorName = comp.str("name")?.takeIf { it.isNotBlank() } ?: personName,
                competitorType = type,
                series = cat.str("series"),
                discipline = cat.str("discipline"),
                competitorClass = cat.str("class"),
                ageGroup = comp.str("ageGroup"),
                allowedAgeGroups = (comp.obj("ageGroupDetails")?.get("allowedToDanceIn") as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty(),
                gender = gender
            )
        }
        try { cache.put(key, list, ttl = 1.hours) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        return list
    }

    private suspend fun coupleMembers(coupleId: Long): Pair<Long, Long>? {
        loadTargets()
        return cache.get<Map<Long, Pair<Long, Long>>>(COUPLE_MEMBERS_KEY)?.get(coupleId)
    }

    // ---- target picker ----

    override suspend fun getTargetOptions(): PlanTargetOptions {
        val (people, couples) = loadTargets()
        val cohorts = try {
            clubService().fetchClubData().cohorts.mapNotNull { c ->
                val id = c.id?.toLongOrNull() ?: return@mapNotNull null
                PlanOption(id, c.name?.takeIf { it.isNotBlank() } ?: "#$id")
            }.sortedBy { it.name.lowercase() }
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            Logger.d(TAG, "cohorts failed: ${e.message}")
            emptyList()
        }
        return PlanTargetOptions(people, couples, cohorts)
    }

    private suspend fun loadTargets(): Pair<List<PlanOption>, List<PlanOption>> {
        cache.get<Pair<List<PlanOption>, List<PlanOption>>>(TARGETS_KEY)?.let { return it }
        val nodes = client.postAllNodes(GraphQlOperations.PlanTargets, "people") ?: error("people response has no nodes")
        fun JsonObject.fullName() = listOfNotNull(str("firstName"), str("lastName")).filter { it.isNotBlank() }.joinToString(" ")
        val people = mutableListOf<PlanOption>()
        val couples = mutableMapOf<Long, PlanOption>()
        val members = mutableMapOf<Long, Pair<Long, Long>>()
        for (n in nodes) {
            val p = n as? JsonObject ?: continue
            val id = p.str("id")?.toLongOrNull() ?: continue
            people += PlanOption(id, p.fullName().ifBlank { "#$id" })
            (p["couplesList"] as? JsonArray).orEmpty().forEach { ce ->
                val c = ce as? JsonObject ?: return@forEach
                val cid = c.str("id")?.toLongOrNull() ?: return@forEach
                val man = c.obj("man")
                val woman = c.obj("woman")
                couples[cid] = PlanOption(cid, listOfNotNull(man?.fullName(), woman?.fullName()).filter { it.isNotBlank() }.joinToString(" – ").ifBlank { "#$cid" })
                val manId = man?.str("id")?.toLongOrNull()
                val womanId = woman?.str("id")?.toLongOrNull()
                if (manId != null && womanId != null) members[cid] = manId to womanId
            }
        }
        val result = people.sortedBy { it.name.lowercase() } to couples.values.sortedBy { it.name.lowercase() }
        try {
            cache.put(TARGETS_KEY, result, ttl = 1.hours)
            cache.put(COUPLE_MEMBERS_KEY, members.toMap(), ttl = 1.hours)
        } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        return result
    }

    private companion object {
        const val TAG = "CompetitionPlanService"
        const val PAGE_SIZE = 500
        const val MAX_PAGES = 10
        const val EVENT_CHUNK = 100
        const val CONCURRENCY = 4
        const val MAX_COHORT_PEOPLE = 80
        const val TARGETS_KEY = "competition_plan_targets"
        const val COUPLE_MEMBERS_KEY = "competition_plan_couple_members"
    }
}

private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

private fun JsonObject.str(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull

private fun JsonObject.nodes(key: String): List<JsonObject> =
    ((this[key] as? JsonObject)?.get("nodes") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
