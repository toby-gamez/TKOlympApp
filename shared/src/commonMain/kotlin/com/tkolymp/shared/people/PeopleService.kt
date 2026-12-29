package com.tkolymp.shared.people

import com.tkolymp.shared.utils.fileUrl
import com.tkolymp.shared.utils.isTrainerPerson
import com.tkolymp.shared.graphql.GraphQlOperations
import com.tkolymp.shared.network.postAllNodes
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.language.AppStrings
import kotlinx.coroutines.CancellationException
import com.tkolymp.shared.cache.CacheService
import kotlin.time.Duration
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Duration.Companion.minutes
import com.tkolymp.shared.network.IGraphQlClient
import com.tkolymp.shared.json.AppJson
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import com.tkolymp.shared.utils.systemTimeZone
import com.tkolymp.shared.utils.safeLong
import com.tkolymp.shared.utils.safeInt

/** The server exposes progress as a connection (`{ nodes: [...] }`); older payloads/offline caches hold a bare array. */
fun JsonElement?.progressNodes(): kotlinx.serialization.json.JsonArray? = when (this) {
    is kotlinx.serialization.json.JsonArray -> this
    is JsonObject -> this["nodes"] as? kotlinx.serialization.json.JsonArray
    else -> null
}

/** Competitor name from either the legacy flat `competitorName` or the connection's `competitor { name }`. */
fun JsonObject.progressCompetitorName(): String? =
    this["competitorName"]?.jsonPrimitive?.contentOrNull
        ?: (this["competitor"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull

private fun todayIsoDate(): String = kotlin.time.Clock.System.todayIn(systemTimeZone()).toString()

/** Memberships that have started and have no end date, in cohorts that are not hidden. */
fun List<CohortMembership>.activeMemberships(today: String = todayIsoDate()): List<CohortMembership> =
    filter { m -> (m.since.isNullOrBlank() || m.since.take(10) <= today) && m.until.isNullOrBlank() && m.cohort?.isVisible != false }

fun List<CohortMembership>.activeCohorts(): List<Cohort> = activeMemberships().mapNotNull { it.cohort }

data class PersonName(val firstName: String?, val lastName: String?)

data class Cohort(val id: String?, val name: String?, val colorRgb: String?, val isVisible: Boolean?)
data class CohortMembership(val cohort: Cohort?, val since: String? = null, val until: String? = null)
data class Person(
    val id: String,
    val firstName: String?,
    val lastName: String?,
    val prefixTitle: String? = null,
    val suffixTitle: String? = null,
    val birthDate: String?,
    val cohortMembershipsList: List<CohortMembership>,
    val imageUrl: String? = null
)

data class CoupleMember(val firstName: String?, val lastName: String?, val imageUrl: String? = null)
data class ActiveCouple(val id: String?, val man: CoupleMember?, val woman: CoupleMember?)

/** A single man/woman pairing period from the club's own relationship records (not the CSTS federation feed) — has real `since`/`until` dates, unlike [ActiveCouple]. */
data class CouplePeriod(
    val id: String?,
    val manId: String?,
    val womanId: String?,
    val since: String?,
    val until: String?,
    val status: String?,
    val man: CoupleMember? = null,
    val woman: CoupleMember? = null,
) {
    /** The club marks a relationship ACTIVE; a missing end date also counts, as the status can lag behind. */
    val isActive: Boolean get() = status.equals("ACTIVE", ignoreCase = true) || (status.isNullOrBlank() && until.isNullOrBlank())
}

/** Reads one `couplesList` entry (live response or the offline people blob); blank strings become null. */
fun parseCouplePeriod(cObj: JsonObject): CouplePeriod {
    fun s(k: String) = (cObj[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    fun member(k: String): CoupleMember? {
        val m = cObj[k] as? JsonObject ?: return null
        val first = (m["firstName"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        val last = (m["lastName"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        if (first == null && last == null) return null
        return CoupleMember(first, last, m.fileUrl())
    }
    return CouplePeriod(s("id"), s("manId"), s("womanId"), s("since"), s("until"), s("status"), member("man"), member("woman"))
}

@kotlinx.serialization.Serializable
data class CouplePartner(val id: String, val name: String, val imageUrl: String? = null)

/** The couple's identity in one federation (ČSTS, WDSF, ...). */
@kotlinx.serialization.Serializable
data class CoupleFederation(val federation: String, val externalId: String?, val ageGroup: String?, val latestResultAt: String?)

/** One placing of the couple in a competition. */
@kotlinx.serialization.Serializable
data class CoupleResult(
    val federation: String?,
    val competitionId: String?,
    val eventId: String?,
    val eventName: String?,
    val city: String?,
    val country: String?,
    val startDate: String?,
    val categoryName: String?,
    val ranking: Int,
    val rankingTo: Int?,
    val participants: Int?,
    val pointGain: String?,
    val isFinal: Boolean?
)

@kotlinx.serialization.Serializable
data class CoupleDetail(
    val id: String,
    val name: String?,
    val ageGroup: String?,
    val since: String?,
    val until: String?,
    val status: String?,
    val imageUrl: String?,
    val man: CouplePartner?,
    val woman: CouplePartner?,
    val federations: List<CoupleFederation> = emptyList(),
    val progress: List<com.tkolymp.shared.competitions.CstsProgress> = emptyList(),
    val rankings: List<FederationRanking> = emptyList(),
    val results: List<CoupleResult> = emptyList(),
    val ageGroupNextYear: String? = null
)

data class AddressDetails(
    val street: String? = null,
    val city: String? = null,
    val postalCode: String? = null,
    val region: String? = null,
    val district: String? = null,
    val conscriptionNumber: String? = null,
    val orientationNumber: String? = null
)

data class FederationLicense(
    val kind: String?, val discipline: String?, val grade: String?, val validUntil: String?, val status: String?
)

data class FederationProfile(
    val federation: String,
    val externalId: String?,
    val name: String?,
    val birthDate: String?,
    val nationality: String?,
    val ageGroup: String?,
    val medicalCheckupExpiration: String?,
    val medicalCheckupType: String?,
    val licenses: List<FederationLicense> = emptyList()
)

@kotlinx.serialization.Serializable
data class FederationRanking(
    val federation: String?,
    val ranklistName: String?,
    val categoryName: String?,
    val competitorName: String?,
    val ranking: Int,
    val rankingTo: Int?,
    val points: String?,
    val asOfDate: String?
)

data class FederationCompetitionEntry(
    val id: String?,
    val federation: String?,
    val startDate: String?,
    val competitionType: String?,
    val status: String?,
    val participants: Int?,
    val categoryName: String?,
    val eventName: String?,
    val eventId: String? = null,
    val city: String?,
    val country: String?
)

data class PersonDetails(
    val id: String,
    val firstName: String?,
    val lastName: String?,
    val prefixTitle: String? = null,
    val suffixTitle: String? = null,
    val birthDate: String?,
    val cstsId: String?,
    val email: String?,
    val gender: String?,
    val isTrainer: Boolean?,
    val phone: String?,
    val wdsfId: String?,
    val activeCouplesList: List<ActiveCouple>,
    val cohortMembershipsList: List<CohortMembership>,
    val rawResponse: JsonElement? = null,
    val address: AddressDetails? = null,
    val nationality: String? = null,
    val nationalIdNumber: String? = null,
    /** The website stores the personal ID here; used when [nationalIdNumber] is empty. */
    val taxIdentificationNumber: String? = null,
    val cstsProgressList: List<com.tkolymp.shared.competitions.CstsProgress> = emptyList(),
    val instagramUsername: String? = null,
    val tiktokUsername: String? = null,
    val facebookUrl: String? = null,
    val websiteUrl: String? = null,
    val note: String? = null,
    val allCouplesList: List<CouplePeriod> = emptyList(),
    val federationProfiles: List<FederationProfile> = emptyList(),
    val federationRankings: List<FederationRanking> = emptyList(),
    val federationCompetitions: List<FederationCompetitionEntry> = emptyList(),
    val imageUrl: String? = null,
    val ageGroup: String? = null,
    val ageGroupNextYear: String? = null
)

/** Next year's age group, only when it is known and differs from the current one. */
fun upcomingAgeGroup(current: String?, nextYear: String?): String? =
    nextYear?.takeIf { it.isNotBlank() && !it.equals(current, ignoreCase = true) }

data class ScoreboardEntry(
    val ranking: Int?,
    val personId: String?,
    val personFirstName: String?,
    val personLastName: String?,
    val totalScore: Double? = null,
    val lessonTotalScore: Double? = null,
    val groupTotalScore: Double? = null,
    val eventTotalScore: Double? = null,
    val manualTotalScore: Double? = null,
    val competitionTotalScore: Double? = null,
    val imageUrl: String? = null
)

private const val COMPETITIONS_PAGE = 300

class PeopleService(private val client: IGraphQlClient = ServiceLocator.graphQlClient,
                    private val cache: CacheService = ServiceLocator.cacheService) {
    

    suspend fun fetchPersonName(personId: String): PersonName? {
        val query = GraphQlOperations.PersonName
        val idVar = personId.toLongOrNull()?.let { JsonPrimitive(it) } ?: JsonPrimitive(personId)
        val variables = buildJsonObject { put("id", idVar) }

        val el: JsonElement = try { client.post(query, variables) } catch (_: Exception) { return null }
        val personObj = (el as? JsonObject)
            ?.get("data")?.let { it as? JsonObject }
            ?.get("person")?.let { it as? JsonObject }

        val first = personObj?.get("firstName")?.jsonPrimitive?.contentOrNull
        val last = personObj?.get("lastName")?.jsonPrimitive?.contentOrNull
        return if (first == null && last == null) null else PersonName(first, last)
    }

    /**
     * When the person last had a lesson, as an ISO datetime, or null when unknown. Not every account may read
     * activity, and the screen works without it, so any failure is treated as "unknown".
     */
    suspend fun fetchPersonLastLessonAt(personId: String): String? {
        val idVar = personId.toLongOrNull()?.let { JsonPrimitive(it) } ?: JsonPrimitive(personId)
        val el: JsonElement = try { client.post(GraphQlOperations.PersonLastActivity, buildJsonObject { put("id", idVar) }) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { return null }
        return (((el as? JsonObject)?.get("data") as? JsonObject)?.get("person") as? JsonObject)
            ?.get("lastActivity")?.let { it as? JsonObject }
            ?.get("lessonAt")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
    }

    suspend fun fetchPersonAttendedEvents(personId: String): List<AttendedEvent> {
        val idVar = personId.toLongOrNull()?.let { JsonPrimitive(it) } ?: JsonPrimitive(personId)
        val el: JsonElement = try { client.post(GraphQlOperations.PersonAttendedEvents, buildJsonObject { put("id", idVar) }) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { return emptyList() }
        return parseAttendedEvents(el, personId)
    }

    suspend fun fetchCoupleAttendedEvents(coupleId: String): List<AttendedEvent> {
        val idVar = coupleId.toLongOrNull()?.let { JsonPrimitive(it) } ?: JsonPrimitive(coupleId)
        val el: JsonElement = try { client.post(GraphQlOperations.CoupleAttendedEvents, buildJsonObject { put("id", idVar) }) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { return emptyList() }
        return parseAttendedEvents(el, root = "couple")
    }

    suspend fun fetchPersonDisplayName(personId: String, markMe: Boolean = false): String? {
        val p = fetchPersonName(personId) ?: return null
        val name = listOfNotNull(p.firstName, p.lastName).joinToString(" ")
        return if (name.isBlank()) null else if (markMe) "$name (${AppStrings.current.people.me})" else name
    }

    suspend fun fetchCoupleDisplayName(coupleId: String): String? {
        val query = GraphQlOperations.CoupleName
        val idVar = coupleId.toLongOrNull()?.let { JsonPrimitive(it) } ?: JsonPrimitive(coupleId)
        val variables = buildJsonObject { put("id", idVar) }

        val el: JsonElement = try { client.post(query, variables) } catch (_: Exception) { return null }
        val coupleObj = (el as? JsonObject)
            ?.get("data")?.let { it as? JsonObject }
            ?.get("couple")?.let { it as? JsonObject }

        val manObj = coupleObj?.get("man") as? JsonObject
        val womanObj = coupleObj?.get("woman") as? JsonObject

        val manLast = manObj?.get("lastName")?.jsonPrimitive?.contentOrNull
        val womanLast = womanObj?.get("lastName")?.jsonPrimitive?.contentOrNull

        return when {
            !manLast.isNullOrBlank() && !womanLast.isNullOrBlank() -> "$manLast - $womanLast"
            else -> {
                val manName = listOfNotNull(manObj?.get("firstName")?.jsonPrimitive?.contentOrNull, manLast).joinToString(" ").trim()
                val womanName = listOfNotNull(womanObj?.get("firstName")?.jsonPrimitive?.contentOrNull, womanLast).joinToString(" ").trim()
                val parts = listOfNotNull(manName.takeIf { it.isNotBlank() }, womanName.takeIf { it.isNotBlank() })
                if (parts.isEmpty()) null else parts.joinToString(" - ")
            }
        }
    }

    suspend fun fetchCouple(coupleId: String): CoupleDetail? {
        val cacheKey = "couple_$coupleId"
        try {
            val cached: CoupleDetail? = cache.get(cacheKey)
            if (cached != null) return cached
        } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        val idVar = coupleId.toLongOrNull()?.let { JsonPrimitive(it) } ?: JsonPrimitive(coupleId)
        val el: JsonElement = try { client.post(GraphQlOperations.CoupleDetail, buildJsonObject { put("id", idVar) }) } catch (e: CancellationException) { throw e } catch (_: Exception) { return null }
        val obj = ((el as? JsonObject)?.get("data") as? JsonObject)?.get("couple") as? JsonObject ?: return null

        fun partner(key: String): CouplePartner? {
            val p = obj[key] as? JsonObject ?: return null
            val pid = p["id"]?.jsonPrimitive?.contentOrNull ?: return null
            val base = listOf("prefixTitle", "firstName", "lastName").mapNotNull { k -> p[k]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } }.joinToString(" ")
            val suffix = p["suffixTitle"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val name = (if (suffix != null) "$base, $suffix" else base).ifBlank { pid }
            return CouplePartner(pid, name, p.fileUrl())
        }

        fun JsonObject.s(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        fun JsonObject.o(k: String): JsonObject? = this[k] as? JsonObject
        fun JsonObject.list(k: String): List<JsonObject> = (this[k].progressNodes()).orEmpty().mapNotNull { it as? JsonObject }
        fun JsonObject.int(k: String): Int? = (this[k] as? JsonPrimitive)?.safeInt

        val competitors = obj.list("federationCompetitors")
        val federations = competitors.mapNotNull { c ->
            CoupleFederation(c.s("federation") ?: return@mapNotNull null, c.s("externalId"), c.s("ageGroup"), c.s("latestResultAt"))
        }
        val progress = competitors.flatMap { c ->
            val fed = c.s("federation")
            val name = c.s("name")
            c.list("categoryProgressesList").map { p ->
                val cat = p.o("category")
                com.tkolymp.shared.competitions.CstsProgress(
                    points = p.s("points"), finals = p.int("domesticFinals"), competitorName = name, federation = fed, foreignFinals = p.int("foreignFinals"),
                    category = cat?.let {
                        com.tkolymp.shared.competitions.CompetitionCategory(
                            id = (it["id"] as? JsonPrimitive)?.safeLong, name = it.s("name"), series = it.s("series"), discipline = it.s("discipline"),
                            ageGroup = it.s("ageGroup"), genderGroup = it.s("genderGroup"), competitorClass = it.s("class"), competitorType = it.s("competitorType"),
                            baseDanceProgramId = (it["baseDanceProgramId"] as? JsonPrimitive)?.safeLong
                        )
                    }
                )
            }
        }
        val rankings = competitors.flatMap { c ->
            c.list("ranklistEntries").mapNotNull { n ->
                val rank = n.int("ranking") ?: return@mapNotNull null
                val snap = n.o("snapshot")
                val list = snap?.o("ranklist")
                FederationRanking(
                    federation = list?.s("federation") ?: c.s("federation"), ranklistName = list?.s("name"), categoryName = list?.o("category")?.s("name"),
                    competitorName = c.s("name"), ranking = rank, rankingTo = n.int("rankingTo"), points = n.s("points"), asOfDate = snap?.s("asOfDate")
                )
            }
        }
        val results = competitors.flatMap { c ->
            c.list("competitionResultsList").mapNotNull { r ->
                val rank = r.int("ranking") ?: return@mapNotNull null
                val comp = r.o("competition") ?: return@mapNotNull null
                val ev = comp.o("event")
                CoupleResult(
                    federation = c.s("federation"), competitionId = comp.s("id"), eventId = ev?.s("id"), eventName = ev?.s("name"), city = ev?.s("city"), country = ev?.s("country"),
                    startDate = comp.s("startDate"), categoryName = comp.o("category")?.s("name"), ranking = rank, rankingTo = r.int("rankingTo"),
                    participants = comp.int("participantsTotal"), pointGain = r.s("pointGain"), isFinal = (r["isFinal"] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull()
                )
            }
        }.sortedByDescending { it.startDate.orEmpty() }

        val detail = CoupleDetail(
            id = obj["id"]?.jsonPrimitive?.contentOrNull ?: coupleId,
            name = obj["name"]?.jsonPrimitive?.contentOrNull,
            ageGroup = obj["ageGroup"]?.jsonPrimitive?.contentOrNull,
            since = obj["since"]?.jsonPrimitive?.contentOrNull,
            until = obj["until"]?.jsonPrimitive?.contentOrNull,
            status = obj["status"]?.jsonPrimitive?.contentOrNull,
            imageUrl = obj.fileUrl(),
            man = partner("man"),
            woman = partner("woman"),
            federations = federations,
            progress = progress,
            rankings = rankings,
            results = results,
            ageGroupNextYear = obj["ageGroupNextYear"]?.jsonPrimitive?.contentOrNull
        )
        try { cache.put(cacheKey, detail, ttl = 10.minutes) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        return detail
    }

    suspend fun fetchPeople(): List<Person> {
        val cacheKey = "people_all"
        try {
            val cached: List<Person>? = cache.get(cacheKey)
            if (cached != null) return cached
        } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        val query = GraphQlOperations.People

        val nodes = try { client.postAllNodes(query, "people") } catch (_: Exception) { return emptyList() }
            ?: return emptyList()

        val result = nodes.mapNotNull { nodeEl ->
            val node = nodeEl as? JsonObject ?: return@mapNotNull null
            val id = node.get("id")?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val first = node.get("firstName")?.jsonPrimitive?.contentOrNull
            val last = node.get("lastName")?.jsonPrimitive?.contentOrNull
            val prefix = node.get("prefixTitle")?.jsonPrimitive?.contentOrNull
            val suffix = node.get("suffixTitle")?.jsonPrimitive?.contentOrNull
            val birth = node.get("birthDate")?.jsonPrimitive?.contentOrNull

            val memberships = (node.get("cohortMembershipsList") as? kotlinx.serialization.json.JsonArray)?.mapNotNull { mEl ->
                val mObj = mEl as? JsonObject ?: return@mapNotNull null
                val cohortObj = mObj.get("cohort") as? JsonObject
                val cId = cohortObj?.get("id")?.jsonPrimitive?.contentOrNull
                val cName = cohortObj?.get("name")?.jsonPrimitive?.contentOrNull
                val cColor = cohortObj?.get("colorRgb")?.jsonPrimitive?.contentOrNull
                val cVis = cohortObj?.get("isVisible")?.jsonPrimitive?.contentOrNull?.let { it == "true" }
                val since = mObj.get("since")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val until = mObj.get("until")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                CohortMembership(Cohort(cId, cName, cColor, cVis), since, until)
            } ?: emptyList()

            Person(id, first, last, prefix, suffix, birth, memberships, node.fileUrl())
        }
        try { cache.put(cacheKey, result, ttl = 10.minutes) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        return result
    }

        suspend fun fetchPerson(personId: String): PersonDetails? {
            val cacheKey = "person_$personId"
            try {
                val cached: PersonDetails? = cache.get(cacheKey)
                if (cached != null) return cached
            } catch (e: CancellationException) { throw e } catch (_: Exception) {}
                // use GraphQL variable for person id and pass it via `variables` to the client
                val query = GraphQlOperations.PersonBasic

                val idVar = personId.toLongOrNull()?.let { JsonPrimitive(it) } ?: JsonPrimitive(personId)
                val variables = buildJsonObject { put("id", idVar) }
                val el = try { client.post(query, variables) } catch (ex: Exception) {
                    // surface exception for callers/logging
                    throw ex
                }
            val root = (el as? JsonObject)?.get("data") as? JsonObject
            if (root == null) {
                    // return an object with the raw response so UI can show it for debugging
                    return PersonDetails(
                        id = personId,
                        firstName = null,
                        lastName = null,
                        prefixTitle = null,
                        suffixTitle = null,
                        birthDate = null,
                        cstsId = null,
                        email = null,
                        gender = null,
                        isTrainer = null,
                        phone = null,
                        wdsfId = null,
                        activeCouplesList = emptyList(),
                        cohortMembershipsList = emptyList(),
                        rawResponse = el
                    )
                }

            val personObj = root.get("person") as? JsonObject
            val id = personObj?.get("id")?.jsonPrimitive?.contentOrNull ?: personId
                val first = personObj?.get("firstName")?.jsonPrimitive?.contentOrNull
                val last = personObj?.get("lastName")?.jsonPrimitive?.contentOrNull
                val prefix = personObj?.get("prefixTitle")?.jsonPrimitive?.contentOrNull
                val suffix = personObj?.get("suffixTitle")?.jsonPrimitive?.contentOrNull
                val birth = personObj?.get("birthDate")?.jsonPrimitive?.contentOrNull
                val csts = personObj?.get("cstsId")?.jsonPrimitive?.contentOrNull
                val email = personObj?.get("email")?.jsonPrimitive?.contentOrNull
                val gender = personObj?.get("gender")?.jsonPrimitive?.contentOrNull
                val isTrainer = personObj?.isTrainerPerson()
                val phone = personObj?.get("phone")?.jsonPrimitive?.contentOrNull
                val wdsf = personObj?.get("wdsfId")?.jsonPrimitive?.contentOrNull
                val instagramUsername = personObj?.get("instagramUsername")?.jsonPrimitive?.contentOrNull
                val tiktokUsername = personObj?.get("tiktokUsername")?.jsonPrimitive?.contentOrNull
                val facebookUrl = personObj?.get("facebookUrl")?.jsonPrimitive?.contentOrNull
                val websiteUrl = personObj?.get("websiteUrl")?.jsonPrimitive?.contentOrNull
                val note = personObj?.get("note")?.jsonPrimitive?.contentOrNull

            val couplesArr = (personObj?.get("activeCouplesList") as? kotlinx.serialization.json.JsonArray)?._safeMap { cEl ->
                        val cObj = cEl as? JsonObject ?: return@_safeMap null
                        val cid = cObj.get("id")?.jsonPrimitive?.contentOrNull
                        val manObj = cObj.get("man") as? JsonObject
                        val womanObj = cObj.get("woman") as? JsonObject
                        val man = CoupleMember(manObj?.get("firstName")?.jsonPrimitive?.contentOrNull, manObj?.get("lastName")?.jsonPrimitive?.contentOrNull, manObj.fileUrl())
                        val woman = CoupleMember(womanObj?.get("firstName")?.jsonPrimitive?.contentOrNull, womanObj?.get("lastName")?.jsonPrimitive?.contentOrNull, womanObj.fileUrl())
                        ActiveCouple(cid, man, woman)
            } ?: emptyList()

            val allCouples = (personObj?.get("allCouplesList") as? kotlinx.serialization.json.JsonArray)?._safeMap { cEl ->
                        parseCouplePeriod(cEl as? JsonObject ?: return@_safeMap null)
            } ?: emptyList()

            val memberships = (personObj?.get("cohortMembershipsList") as? kotlinx.serialization.json.JsonArray)?._safeMap { mEl ->
                val mObj = mEl as? JsonObject ?: return@_safeMap null
                val cohortObj = mObj.get("cohort") as? JsonObject
                val cId = cohortObj?.get("id")?.jsonPrimitive?.contentOrNull
                val cName = cohortObj?.get("name")?.jsonPrimitive?.contentOrNull
                val cColor = cohortObj?.get("colorRgb")?.jsonPrimitive?.contentOrNull
                val cVis = cohortObj?.get("isVisible")?.jsonPrimitive?.contentOrNull?.let { it == "true" }
                val since = mObj.get("since")?.jsonPrimitive?.contentOrNull
                val until = mObj.get("until")?.jsonPrimitive?.contentOrNull
                CohortMembership(Cohort(cId, cName, cColor, cVis), since, until)
            } ?: emptyList()

            val cstsProgress = personObj?.get("cstsProgressList").progressNodes()?._safeMap { pEl ->
                val pObj = pEl as? kotlinx.serialization.json.JsonObject ?: return@_safeMap null
                val catObj = pObj["category"] as? kotlinx.serialization.json.JsonObject
                val cat = catObj?.let { cat ->
                    com.tkolymp.shared.competitions.CompetitionCategory(
                        id = cat["id"]?.jsonPrimitive?.safeLong ?: cat["id"]?.jsonPrimitive?.contentOrNull?.toLongOrNull(),
                        name = cat["name"]?.jsonPrimitive?.contentOrNull,
                        series = cat["series"]?.jsonPrimitive?.contentOrNull,
                        discipline = cat["discipline"]?.jsonPrimitive?.contentOrNull,
                        ageGroup = cat["ageGroup"]?.jsonPrimitive?.contentOrNull,
                        genderGroup = cat["genderGroup"]?.jsonPrimitive?.contentOrNull,
                        competitorClass = cat["class"]?.jsonPrimitive?.contentOrNull,
                        competitorType = cat["competitorType"]?.jsonPrimitive?.contentOrNull,
                        baseDanceProgramId = cat["baseDanceProgramId"]?.jsonPrimitive?.safeLong ?: cat["baseDanceProgramId"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                    )
                }
                com.tkolymp.shared.competitions.CstsProgress(
                    points = pObj["points"]?.jsonPrimitive?.contentOrNull,
                    finals = pObj["finals"]?.jsonPrimitive?.safeInt,
                    competitorName = pObj.progressCompetitorName(),
                    category = cat,
                    federation = ((pObj["competitor"] as? JsonObject)?.get("federation") as? JsonPrimitive)?.contentOrNull,
                    foreignFinals = pObj["foreignFinals"]?.jsonPrimitive?.safeInt
                )
            } ?: emptyList()

            fun JsonObject.s(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            fun JsonObject.o(k: String): JsonObject? = this[k] as? JsonObject
            fun JsonObject?.nodes(k: String): List<JsonObject> =
                (this?.get(k).progressNodes()).orEmpty().mapNotNull { it as? JsonObject }

            val fedProfiles = personObj.nodes("federationPeople").mapNotNull { n ->
                val fed = n.s("federation") ?: return@mapNotNull null
                FederationProfile(
                    federation = fed, externalId = n.s("externalId"), name = n.s("canonicalName"), birthDate = n.s("dob"),
                    nationality = n.s("nationality"), ageGroup = n.s("ageGroup"),
                    medicalCheckupExpiration = n.s("medicalCheckupExpiration"), medicalCheckupType = n.s("medicalCheckupType"),
                    licenses = n.nodes("licenses").map { l ->
                        FederationLicense(l.s("kind"), l.s("discipline"), l.s("grade"), l.s("validUntil"), l.s("status"))
                    }
                )
            }
            val fedRankings = personObj.nodes("federationRanklistEntries").mapNotNull { n ->
                val rank = (n["ranking"] as? JsonPrimitive)?.safeInt ?: return@mapNotNull null
                val snap = n.o("snapshot")
                val list = snap?.o("ranklist")
                FederationRanking(
                    federation = list?.s("federation") ?: n.o("competitor")?.s("federation"),
                    ranklistName = list?.s("name"), categoryName = list?.o("category")?.s("name"),
                    competitorName = n.o("competitor")?.s("name"),
                    ranking = rank, rankingTo = (n["rankingTo"] as? JsonPrimitive)?.safeInt,
                    points = n.s("points"), asOfDate = snap?.s("asOfDate")
                )
            }
            // The server caps one page at 300; only people with more need the paged query.
            var competitionNodes = root.nodes("federationCompetitions")
            if (competitionNodes.size >= COMPETITIONS_PAGE) {
                val all = try {
                    client.postAllNodes(GraphQlOperations.PersonCompetitions, "federationCompetitions", variables, pageSize = COMPETITIONS_PAGE)
                } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                if (all != null && all.size > competitionNodes.size) competitionNodes = all.mapNotNull { it as? JsonObject }
            }
            val fedCompetitions = competitionNodes.map { n ->
                val ev = n.o("event")
                FederationCompetitionEntry(
                    id = n.s("id"), federation = n.s("federation"), startDate = n.s("startDate"),
                    competitionType = n.s("competitionType"), status = n.s("status"),
                    participants = (n["participantsTotal"] as? JsonPrimitive)?.safeInt,
                    categoryName = n.o("category")?.s("name"),
                    eventName = ev?.s("name"), eventId = ev?.s("id"), city = ev?.s("city"), country = ev?.s("country")
                )
            }
            val pd = PersonDetails(
                id, first, last, prefix, suffix, birth, csts, email, gender, isTrainer, phone, wdsf, couplesArr, memberships, el,
                cstsProgressList = cstsProgress,
                instagramUsername = instagramUsername,
                tiktokUsername = tiktokUsername,
                facebookUrl = facebookUrl,
                websiteUrl = websiteUrl,
                note = note,
                allCouplesList = allCouples,
                federationProfiles = fedProfiles,
                federationRankings = fedRankings,
                federationCompetitions = fedCompetitions,
                imageUrl = personObj.fileUrl(),
                ageGroup = personObj?.get("ageGroup")?.jsonPrimitive?.contentOrNull,
                ageGroupNextYear = personObj?.get("ageGroupNextYear")?.jsonPrimitive?.contentOrNull
            )
            try { cache.put(cacheKey, pd, ttl = 15.minutes) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            return pd
        }

        suspend fun fetchScoreboard(cohortId: String? = null, since: String, until: String): List<ScoreboardEntry> {
            val keyPart = cohortId ?: "all"
            val cacheKey = "scoreboard_${keyPart}_${since}_${until}"
            try {
                val cached: List<ScoreboardEntry>? = cache.get(cacheKey)
                if (cached != null) return cached
            } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            val query = GraphQlOperations.Scoreboard

            val idVar = cohortId?.toLongOrNull()?.let { JsonPrimitive(it) } ?: cohortId?.let { JsonPrimitive(it) }
            val variables = buildJsonObject {
                if (idVar != null) put("cohortId", idVar)
                put("since", JsonPrimitive(since))
                put("until", JsonPrimitive(until))
            }

            val el = try { client.post(query, variables) } catch (_: Exception) { return emptyList() }
            val arr = (el as? JsonObject)
                ?.get("data")?.let { it as? JsonObject }
                ?.get("scoreboardEntriesList") as? kotlinx.serialization.json.JsonArray
                ?: return emptyList()

            val res = arr.mapNotNull { e ->
                val obj = e as? JsonObject ?: return@mapNotNull null
                val ranking = obj.get("ranking")?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                val personId = obj.get("personId")?.jsonPrimitive?.contentOrNull
                val total = obj.get("totalScore")?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                val lesson = obj.get("lessonTotalScore")?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                val group = obj.get("groupTotalScore")?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                val event = obj.get("eventTotalScore")?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                val manual = obj.get("manualTotalScore")?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                val competition = obj.get("competitionTotalScore")?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                val personObj = obj.get("person") as? JsonObject
                val first = personObj?.get("firstName")?.jsonPrimitive?.contentOrNull
                val last = personObj?.get("lastName")?.jsonPrimitive?.contentOrNull
                ScoreboardEntry(ranking, personId, first, last, total, lesson, group, event, manual, competition, personObj.fileUrl())
            }
            try { cache.put(cacheKey, res, ttl = 15.minutes) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            return res
        }

        // helper extension to map JsonArray safely to list (generic)
        private fun <T> kotlinx.serialization.json.JsonArray._safeMap(mapper: (kotlinx.serialization.json.JsonElement) -> T?): List<T> {
            return this.mapNotNull { mapper(it) }
        }
}
