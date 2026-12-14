package com.tkolymp.shared.club

import com.tkolymp.shared.utils.bool
import com.tkolymp.shared.utils.fileUrl
import com.tkolymp.shared.utils.str
import com.tkolymp.shared.people.progressNodes
import com.tkolymp.shared.utils.isTrainerPerson
import com.tkolymp.shared.graphql.GraphQlOperations
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.Logger
import kotlinx.coroutines.CancellationException
import com.tkolymp.shared.cache.CacheService
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import com.tkolymp.shared.network.IGraphQlClient
import com.tkolymp.shared.json.AppJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

data class Location(val name: String?)

data class Money(val amount: Double?, val currency: String?)

data class TrainerPerson(val id: String?, val firstName: String?, val lastName: String?, val prefixTitle: String?, val suffixTitle: String?, val imageUrl: String? = null)

data class Trainer(
    val person: TrainerPerson?,
    val guestPrice45Min: Money?,
    val guestPayout45Min: Money?,
    val isVisible: Boolean?,
    val disciplines: List<String> = emptyList()
)

data class Cohort(
    val colorRgb: String?,
    val name: String?,
    val description: String?,
    val location: String?,
    val id: String? = null,
    val imageUrl: String? = null
)

data class CohortMember(
    val id: String,
    val name: String,
    val isTrainer: Boolean,
    val imageUrl: String?,
    val birthYear: Int? = null,
    val danceClasses: com.tkolymp.shared.competitions.DanceClasses? = null
)

/** An upcoming training or lesson of the group. [since]/[until] are ISO date-times. */
data class CohortTraining(
    val eventId: String,
    val name: String?,
    val since: String,
    val until: String?,
    val location: String?,
    val trainers: List<String>,
    val isCancelled: Boolean,
    val type: String? = null,
    /** Names of the people or couples signed up (lessons). */
    val registered: List<String> = emptyList()
)

data class CohortDetail(
    val id: String,
    val name: String?,
    val description: String?,
    val location: String?,
    val colorRgb: String?,
    val imageUrl: String?,
    val groupName: String?,
    val members: List<CohortMember>
)

/** An upcoming competition event with the names of the group members entered in it. */
data class CohortCompetition(val eventId: String, val name: String?, val location: String?, val date: String, val competitors: List<String>)

data class ClubData(val locations: List<Location>, val trainers: List<Trainer>, val cohorts: List<Cohort>, val raw: JsonElement?)

class ClubService(private val client: IGraphQlClient = ServiceLocator.graphQlClient,
                  private val cache: CacheService = ServiceLocator.cacheService) {
    

    suspend fun fetchClubData(): ClubData {
        val cacheKey = "club_data"
        try {
            val cached: ClubData? = cache.get(cacheKey)
            if (cached != null) return cached
        } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        val query = GraphQlOperations.ClubData

        val el: JsonElement = try { client.post(query, null) } catch (ex: Exception) {
            Logger.d("ClubService", "fetchClubData failed: ${ex.message}")
            return ClubData(emptyList(), emptyList(), emptyList(), null)
        }

        val root = (el as? JsonObject)?.get("data") as? JsonObject
        if (root == null) return ClubData(emptyList(), emptyList(), emptyList(), el)

        val tenantObj = root["tenant"] as? JsonObject
        val locationsArr = (tenantObj?.get("tenantLocationsList") as? JsonArray) ?: JsonArray(emptyList())
        val trainersArr = (tenantObj?.get("tenantTrainersList") as? JsonArray) ?: JsonArray(emptyList())
        val cohortsArr = (tenantObj?.get("cohortsList") as? JsonArray) ?: JsonArray(emptyList())

        val locations = locationsArr.mapNotNull { it as? JsonObject }.map { obj ->
            Location(obj["name"]?.jsonPrimitive?.contentOrNull)
        }

        val trainers = trainersArr.mapNotNull { it as? JsonObject }.map { obj ->
            val personObj = obj["person"] as? JsonObject
            val person = TrainerPerson(
                id = personObj?.get("id")?.jsonPrimitive?.contentOrNull,
                firstName = personObj?.get("firstName")?.jsonPrimitive?.contentOrNull,
                lastName = personObj?.get("lastName")?.jsonPrimitive?.contentOrNull,
                prefixTitle = personObj?.get("prefixTitle")?.jsonPrimitive?.contentOrNull,
                suffixTitle = personObj?.get("suffixTitle")?.jsonPrimitive?.contentOrNull,
                imageUrl = personObj.fileUrl()
            )

            fun parseMoney(key: String): Money? {
                val mObj = obj[key] as? JsonObject ?: return null
                val amt = mObj["amount"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                val cur = mObj["currency"]?.jsonPrimitive?.contentOrNull
                return Money(amt, cur)
            }

            val guestPrice = parseMoney("guestPrice45Min")
            val guestPayout = parseMoney("guestPayout45Min")
            val visible = obj["isVisible"]?.jsonPrimitive?.contentOrNull?.let { it == "true" }

            Trainer(person, guestPrice, guestPayout, visible, com.tkolymp.shared.event.parseDisciplines(obj["disciplines"]))
        }

        val cohorts = cohortsArr.mapNotNull { it as? JsonObject }.map { obj ->
            Cohort(
                colorRgb = obj["colorRgb"]?.jsonPrimitive?.contentOrNull,
                name = obj["name"]?.jsonPrimitive?.contentOrNull,
                description = obj["description"]?.jsonPrimitive?.contentOrNull,
                location = obj["location"]?.jsonPrimitive?.contentOrNull,
                id = obj["id"]?.jsonPrimitive?.contentOrNull,
                imageUrl = obj.fileUrl()
            )
        }

        val cd = ClubData(locations, trainers, cohorts, el)
        try { cache.put(cacheKey, cd, ttl = 10.minutes) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        return cd
    }

    /** Competitions of the group's current members between two ISO dates ([until] exclusive), one row per event and day. Throws on failure. */
    suspend fun fetchCohortCompetitions(cohortId: String, since: String, until: String): List<CohortCompetition> {
        val cacheKey = "cohort_competitions_${cohortId}_${since}_$until"
        try {
            cache.get<List<CohortCompetition>>(cacheKey)?.let { return it }
        } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        val variables = buildJsonObject {
            put("cohortIds", JsonArray(listOf(JsonPrimitive(cohortId))))
            put("since", JsonPrimitive(since))
            put("until", JsonPrimitive(until))
            put("first", JsonPrimitive(200))
        }
        val data = (client.post(GraphQlOperations.CohortCompetitions, variables) as? JsonObject)?.get("data") as? JsonObject
        val nodes = (data?.get("competitions") as? JsonObject)?.get("nodes") as? JsonArray
            ?: throw IllegalStateException("competitions missing in the response")
        val rows = nodes.mapNotNull { n ->
            val o = n as? JsonObject ?: return@mapNotNull null
            val event = o["event"] as? JsonObject ?: return@mapNotNull null
            // Every entry of the group was withdrawn. No entries at all means none are published yet.
            val entries = (o["entriesList"] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
            val active = entries.filter { it.bool("cancelled") != true }
            if (entries.isNotEmpty() && active.isEmpty()) return@mapNotNull null
            val names = active.mapNotNull { e ->
                val comp = e["competitor"] as? JsonObject ?: return@mapNotNull null
                // Couples have an empty name server-side; show the partners instead.
                comp.str("name")?.takeIf { it.isNotBlank() }
                    ?: (comp["peopleList"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.str("name") }
                        ?.joinToString(" - ")?.takeIf { it.isNotBlank() }
            }
            CohortCompetition(event.str("id") ?: return@mapNotNull null, event.str("name"), event.str("location"), o.str("startDate") ?: return@mapNotNull null, names)
        }
        val list = rows.groupBy { it.eventId to it.date }.values
            .map { g -> g.first().copy(competitors = g.flatMap { it.competitors }.distinct()) }
            .sortedBy { it.date }
        try { cache.put(cacheKey, list, ttl = 10.minutes) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        return list
    }

    /** Trainings and lessons of the group between two ISO date-times. Throws on failure. */
    suspend fun fetchCohortTrainings(cohortId: String, since: String, until: String): List<CohortTraining> {
        val cacheKey = "cohort_trainings_${cohortId}_${since}_$until"
        try {
            cache.get<List<CohortTraining>>(cacheKey)?.let { return it }
        } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        val variables = buildJsonObject {
            put("condition", buildJsonObject {
                put("overlaps", buildJsonObject { put("start", JsonPrimitive(since)); put("end", JsonPrimitive(until)) })
            })
            put("calendarFilter", buildJsonObject {
                put("cohortId", cohortId.toLongOrNull()?.let { JsonPrimitive(it) } ?: JsonPrimitive(cohortId))
                put("types", JsonArray(listOf(JsonPrimitive("LESSON"), JsonPrimitive("GROUP"))))
            })
            put("first", JsonPrimitive(100))
        }
        val data = (client.post(GraphQlOperations.CohortTrainings, variables) as? JsonObject)?.get("data") as? JsonObject
        val nodes = data?.get("eventsList") as? JsonArray ?: throw IllegalStateException("eventsList missing in the response")
        val list = nodes.mapNotNull { n ->
            val o = n as? JsonObject ?: return@mapNotNull null
            CohortTraining(
                eventId = o.str("id") ?: return@mapNotNull null,
                name = o.str("name"),
                since = o.str("since") ?: return@mapNotNull null,
                until = o.str("until"),
                location = (o["location"] as? JsonObject)?.str("name") ?: o.str("locationText"),
                trainers = (o["trainersList"] as? JsonArray)?.mapNotNull { ((it as? JsonObject)?.get("person") as? JsonObject)?.str("name") }.orEmpty(),
                isCancelled = o.bool("isCancelled") == true,
                type = o.str("type"),
                // A person can appear on their own and again inside a couple registration: list each person once.
                registered = (o["registrationsList"] as? JsonArray).orEmpty().flatMap { r ->
                    val ro = r as? JsonObject ?: return@flatMap emptyList()
                    // Child registrations (parts of a parent registration) are not separate participants, as in participantsForEvent.
                    if (ro["parentRegistrationId"].let { it != null && it !is kotlinx.serialization.json.JsonNull }) return@flatMap emptyList()
                    val c = ro["couple"] as? JsonObject
                    listOf(ro["person"], c?.get("man"), c?.get("woman")).mapNotNull { (it as? JsonObject)?.str("name")?.trim()?.takeIf { n -> n.isNotEmpty() } }
                }.distinctBy { it.lowercase() }
            )
        }
        try { cache.put(cacheKey, list, ttl = 10.minutes) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        return list
    }

    suspend fun fetchCohort(id: String): CohortDetail? {
        val cacheKey = "cohort_$id"
        try {
            val cached: CohortDetail? = cache.get(cacheKey)
            if (cached != null) return cached
        } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        val variables = buildJsonObject { put("id", id.toLongOrNull()?.let { JsonPrimitive(it) } ?: JsonPrimitive(id)) }
        val el: JsonElement = try { client.post(GraphQlOperations.CohortDetail, variables) } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            Logger.d("ClubService", "fetchCohort failed: ${ex.message}")
            return null
        }
        val obj = ((el as? JsonObject)?.get("data") as? JsonObject)?.get("cohort") as? JsonObject ?: return null
        val members = (obj["cohortMembershipsList"] as? JsonArray)?.mapNotNull { m ->
            val p = (m as? JsonObject)?.get("person") as? JsonObject ?: return@mapNotNull null
            val pid = p["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val base = listOf("prefixTitle", "firstName", "lastName").mapNotNull { k -> p[k]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } }.joinToString(" ")
            val suffix = p["suffixTitle"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val name = (if (suffix != null) "$base, $suffix" else base).ifBlank { pid }
            val progress = p["cstsProgressList"].progressNodes()?.mapNotNull { n ->
                val cat = (n as? JsonObject)?.get("category") as? JsonObject ?: return@mapNotNull null
                com.tkolymp.shared.competitions.CstsProgress(
                    points = null, finals = null, competitorName = null,
                    category = com.tkolymp.shared.competitions.CompetitionCategory(
                        id = null, name = null, series = null, discipline = cat.str("discipline"), ageGroup = null,
                        genderGroup = null, competitorClass = cat.str("class"), competitorType = null, baseDanceProgramId = null
                    )
                )
            }.orEmpty()
            CohortMember(
                pid, name, p.isTrainerPerson() == true, p.fileUrl(),
                birthYear = p.str("birthDate")?.take(4)?.toIntOrNull(),
                danceClasses = com.tkolymp.shared.competitions.deriveDanceClasses(progress)
            )
        }?.sortedBy { it.name.lowercase() } ?: emptyList()
        val detail = CohortDetail(
            id = obj["id"]?.jsonPrimitive?.contentOrNull ?: id,
            name = obj["name"]?.jsonPrimitive?.contentOrNull,
            description = obj["description"]?.jsonPrimitive?.contentOrNull,
            location = obj["location"]?.jsonPrimitive?.contentOrNull,
            colorRgb = obj["colorRgb"]?.jsonPrimitive?.contentOrNull,
            imageUrl = obj.fileUrl(),
            groupName = (obj["cohortGroup"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull,
            members = members
        )
        try { cache.put(cacheKey, detail, ttl = 10.minutes) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        return detail
    }
}
