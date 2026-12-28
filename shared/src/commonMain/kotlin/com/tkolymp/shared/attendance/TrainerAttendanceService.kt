package com.tkolymp.shared.attendance

import com.tkolymp.shared.Logger
import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.graphql.GraphQlOperations
import com.tkolymp.shared.network.IGraphQlClient
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Instant
import com.tkolymp.shared.utils.safeInt

/** Attendance value of one registration, mirrors the API's `AttendanceType`. */
enum class AttendanceStatus { UNKNOWN, ATTENDED, NOT_EXCUSED;
    companion object {
        fun parse(raw: String?): AttendanceStatus = entries.firstOrNull { it.name == raw } ?: UNKNOWN
    }
}

/** One person whose attendance a trainer fills in; [registrationId] is the `eirId` the mutation takes. */
data class AttendanceRow(
    val registrationId: String,
    val name: String,
    val status: AttendanceStatus,
    val note: String? = null,
)

/** A past event the trainer trains that still has attendance to fill. */
data class PendingAttendanceEvent(
    val id: Long,
    val name: String,
    val type: String?,
    val since: String?,
    val until: String?,
    val location: String?,
    val rows: List<AttendanceRow>,
) {
    val pendingCount: Int get() = rows.count { it.status == AttendanceStatus.UNKNOWN }

    /** Whether the event is over at [now]; unparseable or missing ends count as over. */
    fun hasEnded(now: Instant): Boolean =
        until?.let { runCatching { Instant.parse(it) }.getOrNull() }?.let { it <= now } ?: true

    /** Lessons are marked in bulk without asking (also per day); other events get a confirmed "rest attended". */
    val isLesson: Boolean get() = type == "LESSON"
}

/** What the trainer taught and how much of its attendance is filled in over a period, summed over their person ids. */
data class TrainerSeasonSummary(
    val lessonCount: Int,
    val groupCount: Int,
    val totalEvents: Int,
    val filledEvents: Int,
    val unfilledEvents: Int,
) {
    /** Share of events with attendance filled in (0..1); null when there were no events. */
    val filledRatio: Float? get() = if (totalEvents > 0) filledEvents.toFloat() / totalEvents else null
}

interface ITrainerAttendanceService {
    /** Teaching and attendance totals in [sinceIso, untilIso); null when the server cannot say. */
    suspend fun fetchSeasonSummary(trainerPersonIds: Collection<String>, sinceIso: String, untilIso: String): TrainerSeasonSummary? = null

    /**
     * Started (running or past), non-cancelled events trained by any of [trainerPersonIds] in [sinceIso, untilIso) that still have
     * at least one registration with unknown attendance, newest first.
     */
    suspend fun fetchPendingEvents(
        trainerPersonIds: Collection<String>,
        sinceIso: String,
        untilIso: String,
        now: Instant,
        forceRefresh: Boolean = false
    ): List<PendingAttendanceEvent>

    /**
     * Attendance of one event, filled values included; null when it is cancelled, has not started or does not exist.
     * Never cached. Throws when the server cannot be reached.
     */
    suspend fun fetchEventAttendance(eventId: Long, now: Instant): PendingAttendanceEvent? = null

    /** Sets the attendance of one registration; throws when the server rejects it. The server replaces both values: pass the current [note] to keep it. */
    suspend fun setAttendance(registrationId: String, status: AttendanceStatus, note: String?)
}

class TrainerAttendanceService(
    private val client: IGraphQlClient,
    private val cache: CacheService,
) : ITrainerAttendanceService {

    override suspend fun fetchPendingEvents(
        trainerPersonIds: Collection<String>,
        sinceIso: String,
        untilIso: String,
        now: Instant,
        forceRefresh: Boolean
    ): List<PendingAttendanceEvent> {
        if (trainerPersonIds.isEmpty()) return emptyList()
        val ids = trainerPersonIds.sorted()
        val cacheKey = "$CACHE_PREFIX${ids.joinToString(",")}_${sinceIso}_$untilIso"
        if (!forceRefresh) {
            try {
                cache.get<List<PendingAttendanceEvent>>(cacheKey)?.let { return it }
            } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        }

        val all = mutableListOf<JsonObject>()
        var offset = 0
        while (true) {
            val variables = buildJsonObject {
                put("condition", buildJsonObject {
                    put("overlaps", buildJsonObject {
                        put("start", JsonPrimitive(sinceIso))
                        put("end", JsonPrimitive(untilIso))
                    })
                    put("isCancelled", JsonPrimitive(false))
                })
                put("calendarFilter", buildJsonObject {
                    put("trainerIds", buildJsonArray { ids.forEach { id -> add(id.toLongOrNull()?.let(::JsonPrimitive) ?: JsonPrimitive(id)) } })
                })
                put("first", JsonPrimitive(PAGE_SIZE))
                put("offset", JsonPrimitive(offset))
            }
            val page = TrainerAttendanceParser.eventObjects(client.post(GraphQlOperations.TrainerAttendanceEvents, variables))
            all += page
            if (page.size < PAGE_SIZE || offset >= MAX_EVENTS) break
            offset += PAGE_SIZE
        }

        val result = TrainerAttendanceParser.parsePending(all, now)
        Logger.d("TrainerAttendanceService", "fetchPendingEvents: ${all.size} events, ${result.size} pending")
        try { cache.put(cacheKey, result) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        return result
    }

    override suspend fun fetchSeasonSummary(trainerPersonIds: Collection<String>, sinceIso: String, untilIso: String): TrainerSeasonSummary? {
        if (trainerPersonIds.isEmpty()) return null
        val ids = trainerPersonIds.sorted()
        val cacheKey = "${CACHE_PREFIX}summary_${ids.joinToString(",")}_${sinceIso}_$untilIso"
        try { cache.get<TrainerSeasonSummary>(cacheKey)?.let { return it } } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        val variables = buildJsonObject {
            put("startRange", JsonPrimitive(sinceIso))
            put("endRange", JsonPrimitive(untilIso))
            put("calendarFilter", buildJsonObject {
                put("trainerIds", buildJsonArray { ids.forEach { id -> add(id.toLongOrNull()?.let(::JsonPrimitive) ?: JsonPrimitive(id)) } })
            })
        }
        val rows = (((client.post(GraphQlOperations.EventTrainerSummary, variables) as? JsonObject)?.get("data") as? JsonObject)
            ?.get("eventTrainerSummaryList") as? JsonArray)?.mapNotNull { it as? JsonObject } ?: return null
        // Only the rows of the trainer's own ids: the list may hold more trainers when the filter matches co-trainers.
        val mine = rows.filter { r -> (r["personId"] as? JsonPrimitive)?.contentOrNull in ids }
        fun JsonObject.int(key: String) = (this[key] as? JsonPrimitive)?.safeInt ?: 0
        val result = TrainerSeasonSummary(
            lessonCount = mine.sumOf { it.int("lessonCount") },
            groupCount = mine.sumOf { it.int("groupCount") },
            totalEvents = mine.sumOf { (it["attendance"] as? JsonObject)?.int("totalEvents") ?: 0 },
            filledEvents = mine.sumOf { (it["attendance"] as? JsonObject)?.int("filledEvents") ?: 0 },
            unfilledEvents = mine.sumOf { (it["attendance"] as? JsonObject)?.int("unfilledEvents") ?: 0 },
        )
        try { cache.put(cacheKey, result) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        return result
    }

    override suspend fun fetchEventAttendance(eventId: Long, now: Instant): PendingAttendanceEvent? {
        val resp = client.post(GraphQlOperations.EventAttendance, buildJsonObject { put("id", JsonPrimitive(eventId)) })
        val event = ((resp as? JsonObject)?.get("data") as? JsonObject)?.get("event") as? JsonObject ?: return null
        return TrainerAttendanceParser.parseStarted(event, now)
    }

    override suspend fun setAttendance(registrationId: String, status: AttendanceStatus, note: String?) {
        val variables = buildJsonObject {
            put("input", buildJsonObject {
                put("eirId", registrationId.toLongOrNull()?.let(::JsonPrimitive) ?: JsonPrimitive(registrationId))
                put("status", JsonPrimitive(status.name))
                put("note", JsonPrimitive(note))
            })
        }
        val resp = client.post(GraphQlOperations.UpdateAttendance, variables)
        val result = ((resp as? JsonObject)?.get("data") as? JsonObject)
            ?.let { it["updateAttendance"] as? JsonObject }
            ?.let { it["result"] as? JsonObject }
            ?: throw IllegalStateException("updateAttendance returned no result")
        val saved = (result["status"] as? JsonPrimitive)?.contentOrNull
        if (saved != status.name) throw IllegalStateException("updateAttendance saved $saved instead of ${status.name}")
        try { cache.invalidatePrefix(CACHE_PREFIX) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }

    companion object {
        const val CACHE_PREFIX = "trainer_attendance_"
        private const val PAGE_SIZE = 200
        private const val MAX_EVENTS = 2000
    }
}

/** Pure parsing of the TrainerAttendanceEvents response, kept separate for unit tests. */
object TrainerAttendanceParser {

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    fun eventObjects(resp: JsonElement): List<JsonObject> =
        ((((resp as? JsonObject)?.get("data") as? JsonObject)?.get("eventsList")) as? JsonArray)
            ?.mapNotNull { it as? JsonObject }
            .orEmpty()

    private fun fullName(first: String?, last: String?) = listOfNotNull(first, last).filter { it.isNotBlank() }.joinToString(" ")

    private fun registrationName(r: JsonObject): String {
        r.obj("person")?.let { p -> fullName(p.str("firstName"), p.str("lastName")).takeIf { it.isNotBlank() }?.let { return it } }
        r.obj("couple")?.let { c ->
            val man = c.obj("man")?.let { fullName(it.str("firstName"), it.str("lastName")) }.orEmpty()
            val woman = c.obj("woman")?.let { fullName(it.str("firstName"), it.str("lastName")) }.orEmpty()
            listOf(man, woman).filter { it.isNotBlank() }.joinToString(" – ").takeIf { it.isNotBlank() }?.let { return it }
        }
        return "?"
    }

    /**
     * Attendance is kept on leaf registrations: a couple's registration has per-person children, and only
     * those children carry a meaningful status. Cancelled registrations are skipped.
     */
    fun rowsOf(event: JsonObject): List<AttendanceRow> {
        val regs = (event["registrationsList"] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
        val parentIds = regs.mapNotNull { it.str("parentRegistrationId") }.toSet()
        return regs
            .filter { it.str("registrationStatus") != "CANCELLED" }
            .filter { r -> r.str("id")?.let { it !in parentIds } == true }
            .map { r -> AttendanceRow(r.str("id")!!, registrationName(r), AttendanceStatus.parse(r.str("status")), r.str("attendanceNote")?.takeIf { it.isNotBlank() }) }
            .sortedBy { it.name }
    }

    /** The event with all its attendance, or null when it is cancelled or has not started yet. */
    fun parseStarted(e: JsonObject, now: Instant): PendingAttendanceEvent? {
        val id = e.str("id")?.toLongOrNull() ?: return null
        if (e.str("isCancelled") == "true") return null
        val until = e.str("until")
        // Open from the start: many trainers fill attendance during the training.
        val started = (e.str("since") ?: until)?.let { runCatching { Instant.parse(it) }.getOrNull() }?.let { it <= now } ?: false
        if (!started) return null
        return PendingAttendanceEvent(
            id = id,
            name = e.str("name")?.takeIf { it.isNotBlank() } ?: "",
            type = e.str("type"),
            since = e.str("since"),
            until = until,
            location = e.obj("location")?.str("name") ?: e.str("locationText")?.takeIf { it.isNotBlank() },
            rows = rowsOf(e),
        )
    }

    fun parsePending(events: List<JsonObject>, now: Instant): List<PendingAttendanceEvent> = events.mapNotNull { e ->
        val unknownStat = (e.obj("stats")?.get("unknown") as? JsonPrimitive)?.safeInt
        if (unknownStat == 0) null else parseStarted(e, now)?.takeIf { it.pendingCount > 0 }
    }.sortedByDescending { it.since }
}
