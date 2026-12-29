package com.tkolymp.shared.management

import kotlin.time.Clock
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.plus
import kotlinx.datetime.daysUntil
import kotlinx.datetime.TimeZone
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.DateTimeUnit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import com.tkolymp.shared.utils.systemTimeZone
import com.tkolymp.shared.files.IFileUploader
import com.tkolymp.shared.utils.isAdminPerson
import com.tkolymp.shared.utils.isTrainerPerson
import com.tkolymp.shared.graphql.GraphQlOperations
import com.tkolymp.shared.Logger
import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.network.IGraphQlClient
import kotlinx.coroutines.CancellationException
import com.tkolymp.shared.utils.isAdminPerson
import com.tkolymp.shared.utils.isTrainerPerson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import com.tkolymp.shared.utils.safeInt

/**
 * Trainer / administrator content management: creating, editing and deleting club events
 * and announcements. Mutating calls throw on failure (including server-side permission
 * errors) so view models can show the server's message.
 */
interface IManagementService {
    suspend fun getPermissions(forceRefresh: Boolean = false): UserPermissions
    suspend fun getOptions(forceRefresh: Boolean = false): ManagementOptions

    suspend fun loadEventDraft(instanceId: Long): EventDraft?
    /**
     * Creates one event, or a series with one event per item of [occurrences], in a single request. Once the events
     * exist it no longer throws, so that saving again cannot create them twice.
     */
    suspend fun createEvent(draft: EventDraft, occurrences: List<EventOccurrence> = emptyList()): CreatedEvents
    /**
     * Saves what changed between [original] and [draft], for [following] dates of the series too: only the changed
     * fields, so what differs between the dates stays. Returns the following dates that could not be saved; throws,
     * with nothing else touched, when the event itself could not.
     */
    suspend fun updateEvent(instanceId: Long, draft: EventDraft, original: EventDraft, following: List<SeriesDate> = emptyList()): List<SeriesDate>
    /** Cancels or restores [events] one by one and returns those that failed; throws when all did. */
    suspend fun setEventsCancelled(events: List<SeriesDate>, cancelled: Boolean): List<SeriesDate>
    suspend fun deleteEvent(instanceId: Long)

    /** Later events of the same series that have not started by [now], soonest first; empty outside a series. */
    suspend fun getFollowingInSeries(instanceId: Long, now: Instant): List<SeriesDate> = emptyList()

    /** Deletes [events] one by one and returns those that could not be deleted; throws when none could. */
    suspend fun deleteEvents(events: List<SeriesDate>): List<SeriesDate> { events.forEach { deleteEvent(it.id) }; return emptyList() }

    /** Overlapping events of one person between two ISO-8601 instants; offered to trainers and administrators. Throws on failure. */
    suspend fun getEventConflicts(startIso: String, endIso: String): List<EventConflict>

    suspend fun loadAnnouncementDraft(id: Long): AnnouncementDraft?
    /** Creates an announcement and returns its id. */
    suspend fun createAnnouncement(draft: AnnouncementDraft): Long
    suspend fun updateAnnouncement(id: Long, draft: AnnouncementDraft, original: AnnouncementDraft)
    /** Stores a file on the club site; attached once the announcement is saved. */
    suspend fun uploadAttachment(bytes: ByteArray, contentType: String, fileName: String): AnnouncementFile
    suspend fun deleteAnnouncement(id: Long)
}

class ManagementService(
    private val client: IGraphQlClient,
    private val cache: CacheService,
    private val fileUploader: IFileUploader? = null,
    private val clock: Clock = Clock.System,
    private val timeZone: TimeZone = systemTimeZone(),
) : IManagementService {

    override suspend fun getPermissions(forceRefresh: Boolean): UserPermissions {
        if (!forceRefresh) {
            try { cache.get<UserPermissions>(PERMISSIONS_KEY)?.let { return it } } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        }
        val user = try {
            client.post(ManagementGraphQl.CURRENT_USER_QUERY, null).dataObject()?.obj("getCurrentUser")
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            Logger.d("ManagementService", "getPermissions: user query failed: ${ex.message}")
            return UserPermissions.NONE
        } ?: return UserPermissions.NONE

        // Staff lists are a fallback for backends where the user flags are not populated.
        val tenant = try {
            client.post(ManagementGraphQl.STAFF_QUERY, null).dataObject()?.obj("getCurrentTenant")
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            Logger.d("ManagementService", "getPermissions: staff query failed: ${ex.message}")
            null
        }
        val permissions = ManagementGraphQl.parsePermissions(user, tenant)
        try { cache.put(PERMISSIONS_KEY, permissions, ttl = 10.minutes) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        return permissions
    }

    override suspend fun getOptions(forceRefresh: Boolean): ManagementOptions {
        if (!forceRefresh) {
            try { cache.get<ManagementOptions>(OPTIONS_KEY)?.let { return it } } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        }
        val tenant = client.post(ManagementGraphQl.OPTIONS_QUERY, null).dataObject()?.obj("getCurrentTenant")
            ?: return ManagementOptions()
        val options = ManagementGraphQl.parseOptions(tenant)
        try { cache.put(OPTIONS_KEY, options, ttl = 10.minutes) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        return options
    }

    override suspend fun loadEventDraft(instanceId: Long): EventDraft? {
        val vars = buildJsonObject { put("id", JsonPrimitive(instanceId.toString())) }
        val inst = client.post(ManagementGraphQl.EVENT_DRAFT_QUERY, vars).dataObject()?.obj("eventInstance") ?: return null
        return ManagementGraphQl.parseEventDraft(inst)
    }

    override suspend fun createEvent(draft: EventDraft, occurrences: List<EventOccurrence>): CreatedEvents {
        val resp = client.post(ManagementGraphQl.SAVE_EVENTS_MUTATION, ManagementGraphQl.saveEventsVariables(draft, occurrences))
        val ids = (resp.dataObject()?.obj("saveEvents")?.get("eventInstances") as? JsonArray)
            ?.mapNotNull { (it as? JsonObject)?.str("id")?.toLongOrNull() }
            .orEmpty()
        if (ids.isEmpty()) throw IllegalStateException("saveEvents returned no event instance")
        invalidateEvents(ids.first())
        // saveEvents has no description field; set it on each created event.
        val withoutDescription = if (draft.description.isBlank()) 0 else ids.count { id ->
            try {
                client.post(ManagementGraphQl.UPDATE_EVENT_INSTANCE_MUTATION, ManagementGraphQl.updateEventVariables(id, ManagementGraphQl.textPatch(draft)))
                false
            } catch (e: CancellationException) { throw e } catch (ex: Exception) {
                Logger.d("ManagementService", "description of created event $id not saved: ${ex.message}")
                true
            }
        }
        return CreatedEvents(ids, withoutDescription)
    }

    override suspend fun updateEvent(instanceId: Long, draft: EventDraft, original: EventDraft, following: List<SeriesDate>): List<SeriesDate> {
        val patch = ManagementGraphQl.changedPatch(draft, original)
        val assignments = AssignmentChange.between(original, draft)
        saveChanges(instanceId, patch, assignments)
        return failedOf(following) { date ->
            saveChanges(date.id, ManagementGraphQl.followingPatch(patch, draft, original, date, timeZone), assignments)
        }
    }

    private suspend fun saveChanges(id: Long, patch: JsonObject, assignments: AssignmentChange) {
        try {
            if (patch.isNotEmpty()) patchEvent(id, patch)
            // After the patch: this one reads the event and sends it back whole.
            if (!assignments.isEmpty) {
                val data = client.post(GraphQlOperations.ManagementEventAssignments, buildJsonObject { put("id", id.toString()) }).dataObject()
                    ?: throw IllegalStateException("event missing in the response")
                client.post(ManagementGraphQl.SAVE_EVENTS_MUTATION, EventAssignments.variables(data, assignments, clock.now()))
            }
        } finally {
            withContext(NonCancellable) { invalidateEvents(id) }
        }
    }

    private suspend fun patchEvent(id: Long, patch: JsonObject) {
        client.post(ManagementGraphQl.UPDATE_EVENT_INSTANCE_MUTATION, ManagementGraphQl.updateEventVariables(id, patch))
    }

    override suspend fun setEventsCancelled(events: List<SeriesDate>, cancelled: Boolean): List<SeriesDate> =
        failedOf(events, throwWhenAll = true) { e ->
            patchEvent(e.id, buildJsonObject { put("isCancelled", cancelled) })
            invalidateEvents(e.id)
        }

    /** Runs [action] for each of [events], carrying on after a failure; returns the failed ones. */
    private suspend fun failedOf(events: List<SeriesDate>, throwWhenAll: Boolean = false, action: suspend (SeriesDate) -> Unit): List<SeriesDate> {
        var firstError: Exception? = null
        val failed = events.filter { e ->
            try {
                action(e)
                false
            } catch (ex: CancellationException) { throw ex } catch (ex: Exception) {
                Logger.d("ManagementService", "changing event ${e.id} failed: ${ex.message}")
                if (firstError == null) firstError = ex
                true
            }
        }
        firstError?.let { if (throwWhenAll && failed.size == events.size) throw it }
        return failed
    }

    override suspend fun deleteEvent(instanceId: Long) {
        val vars = buildJsonObject { put("input", buildJsonObject { put("id", instanceId.toString()) }) }
        client.post(ManagementGraphQl.DELETE_EVENT_INSTANCE_MUTATION, vars)
        invalidateEvents(instanceId)
    }

    override suspend fun getFollowingInSeries(instanceId: Long, now: Instant): List<SeriesDate> {
        val vars = buildJsonObject { put("id", JsonPrimitive(instanceId)) }
        val event = client.post(GraphQlOperations.EventSeriesDates, vars).dataObject()?.obj("event") ?: return emptyList()
        return ManagementGraphQl.parseFollowing(event, now)
    }

    override suspend fun deleteEvents(events: List<SeriesDate>): List<SeriesDate> = failedOf(events, throwWhenAll = true) { deleteEvent(it.id) }

    override suspend fun getEventConflicts(startIso: String, endIso: String): List<EventConflict> {
        val out = mutableListOf<EventConflict>()
        repeat(CONFLICT_MAX_PAGES) { page ->
            val vars = buildJsonObject {
                put("start", startIso)
                put("end", endIso)
                put("first", CONFLICT_PAGE)
                put("offset", page * CONFLICT_PAGE)
            }
            val rows = client.post(GraphQlOperations.EventConflicts, vars).dataObject()?.get("eventConflictsList") as? JsonArray
                ?: throw IllegalStateException("eventConflictsList missing in the response")
            out += ManagementGraphQl.parseConflicts(rows)
            if (rows.size < CONFLICT_PAGE) return out
        }
        return out
    }

    override suspend fun loadAnnouncementDraft(id: Long): AnnouncementDraft? {
        val vars = buildJsonObject { put("id", JsonPrimitive(id.toString())) }
        val a = client.post(ManagementGraphQl.ANNOUNCEMENT_DRAFT_QUERY, vars).dataObject()?.obj("announcement") ?: return null
        return ManagementGraphQl.parseAnnouncementDraft(a)
    }

    override suspend fun createAnnouncement(draft: AnnouncementDraft): Long {
        val resp = client.post(ManagementGraphQl.UPSERT_ANNOUNCEMENT_MUTATION, ManagementGraphQl.upsertAnnouncementVariables(draft, clock.now()))
        val id = resp.dataObject()?.obj("upsertAnnouncement")?.obj("announcement")?.str("id")?.toLongOrNull()
            ?: throw IllegalStateException("upsertAnnouncement returned no announcement")
        invalidateAnnouncements(id)
        return id
    }

    override suspend fun updateAnnouncement(id: Long, draft: AnnouncementDraft, original: AnnouncementDraft) {
        // Attachments can only be changed by the whole-announcement mutation; without them the narrower patch is enough.
        if (draft.attachments != original.attachments) {
            client.post(ManagementGraphQl.UPSERT_ANNOUNCEMENT_MUTATION, ManagementGraphQl.upsertAnnouncementVariables(draft, clock.now(), id))
        } else {
            client.post(ManagementGraphQl.UPDATE_ANNOUNCEMENT_MUTATION, ManagementGraphQl.updateAnnouncementVariables(id, draft, original, clock.now()))
        }
        invalidateAnnouncements(id)
    }

    override suspend fun uploadAttachment(bytes: ByteArray, contentType: String, fileName: String): AnnouncementFile {
        val uploader = fileUploader ?: throw IllegalStateException("File upload is not available")
        return AnnouncementFile(uploader.upload(bytes, contentType, fileName), fileName)
    }

    override suspend fun deleteAnnouncement(id: Long) {
        val vars = buildJsonObject { put("input", buildJsonObject { put("id", id.toString()) }) }
        client.post(ManagementGraphQl.DELETE_ANNOUNCEMENT_MUTATION, vars)
        invalidateAnnouncements(id)
    }

    private suspend fun invalidateEvents(instanceId: Long) {
        // Event lists are cached under several namespaces (calendar, overview, events tab, widgets).
        for (prefix in listOf("events", "calendar", "cal_", "overview", "camps", "timeline", "free_lessons", "widget", "trainer_attendance_", "cohort_trainings_")) {
            try { cache.invalidatePrefix(prefix) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        }
        try { cache.invalidate("event_$instanceId") } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }

    private suspend fun invalidateAnnouncements(id: Long) {
        try { cache.invalidatePrefix("announcements") } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        try { cache.invalidatePrefix("overview") } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        try { cache.invalidate("announcement_$id") } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }

    private companion object {
        const val PERMISSIONS_KEY = "management_permissions"
        const val OPTIONS_KEY = "management_options"
        const val CONFLICT_PAGE = 100
        const val CONFLICT_MAX_PAGES = 10
    }
}

/** GraphQL documents plus pure request builders / response parsers (unit-tested). */
internal object ManagementGraphQl {
    const val CURRENT_USER_QUERY =
        GraphQlOperations.ManagementCurrentUser

    const val STAFF_QUERY =
        GraphQlOperations.ManagementStaff

    const val OPTIONS_QUERY = GraphQlOperations.ManagementOptions

    const val EVENT_DRAFT_QUERY = GraphQlOperations.ManagementEventDraft

    const val ANNOUNCEMENT_DRAFT_QUERY = GraphQlOperations.ManagementAnnouncementDraft

    const val SAVE_EVENTS_MUTATION = GraphQlOperations.ManagementSaveEvents

    const val UPDATE_EVENT_INSTANCE_MUTATION = GraphQlOperations.ManagementUpdateEventInstance

    const val DELETE_EVENT_INSTANCE_MUTATION = GraphQlOperations.ManagementDeleteEventInstance

    const val UPSERT_ANNOUNCEMENT_MUTATION = GraphQlOperations.ManagementUpsertAnnouncement

    const val UPDATE_ANNOUNCEMENT_MUTATION = GraphQlOperations.ManagementUpdateAnnouncement

    const val DELETE_ANNOUNCEMENT_MUTATION = GraphQlOperations.ManagementDeleteAnnouncement

    fun parsePermissions(user: JsonObject, tenant: JsonObject?): UserPermissions {
        val persons = (user["userProxiesList"] as? JsonArray)
            ?.mapNotNull { (it as? JsonObject)?.obj("person") }
            .orEmpty()
        val personIds = persons.mapNotNull { it.str("id") }.toSet()
        fun activeStaff(key: String): Set<String> = (tenant?.get(key) as? JsonArray)
            ?.mapNotNull { it as? JsonObject }
            ?.filter { it.str("status").let { s -> s == null || s == "ACTIVE" } }
            ?.mapNotNull { it.str("personId") }
            ?.toSet()
            .orEmpty()
        val isAdmin = persons.any { it.isAdminPerson() == true } || activeStaff("tenantAdministratorsList").any { it in personIds }
        val isTrainer = persons.any { it.isTrainerPerson() == true } || activeStaff("tenantTrainersList").any { it in personIds }
        return UserPermissions(
            userId = user.str("id"),
            personIds = personIds,
            isTrainer = isTrainer,
            isAdmin = isAdmin,
        )
    }

    fun parseOptions(tenant: JsonObject): ManagementOptions {
        val trainers = (tenant["tenantTrainersList"] as? JsonArray).objects()
            .filter { it.str("status").let { s -> s == null || s == "ACTIVE" } }
            .mapNotNull { t ->
                val person = t.obj("person")
                val id = t.str("personId") ?: person?.str("id") ?: return@mapNotNull null
                val name = listOfNotNull(person?.str("firstName"), person?.str("lastName")).joinToString(" ").trim()
                ManagementOption(id, name.ifBlank { id })
            }
            .distinctBy { it.id }
            .sortedBy { it.name.lowercase() }
        val locations = (tenant["tenantLocationsList"] as? JsonArray).objects()
            .mapNotNull { l -> ManagementOption(l.str("id") ?: return@mapNotNull null, l.str("name").orEmpty()) }
            .sortedBy { it.name.lowercase() }
        val cohorts = (tenant["cohortsList"] as? JsonArray).objects()
            .filter { it.bool("isArchived") != true }
            .mapNotNull { c -> ManagementOption(c.str("id") ?: return@mapNotNull null, c.str("name").orEmpty(), c.str("colorRgb")) }
        return ManagementOptions(trainers = trainers, cohorts = cohorts, locations = locations,
            lockEventsByDefault = tenant.bool("lockEventsByDefault") ?: false)
    }

    fun parseConflicts(rows: JsonArray): List<EventConflict> = rows.objects().mapNotNull { r ->
        fun event(prefix: String): ConflictEvent? = r.str("${prefix}EventId")?.toLongOrNull()?.let {
            ConflictEvent(it, r.str("${prefix}EventName"), r.str("${prefix}Since"), r.str("${prefix}Until"))
        }
        EventConflict(r.str("personId") ?: return@mapNotNull null, r.str("personName"),
            event("first") ?: return@mapNotNull null, event("second") ?: return@mapNotNull null)
    }.sortedBy { it.first.since.orEmpty() }

    private fun isLocked(inst: JsonObject): Boolean =
        inst.obj("registrationInfo")?.bool("registrationOpen")?.not() ?: inst.bool("isLocked") ?: false

    fun parseEventDraft(inst: JsonObject): EventDraft = EventDraft(
        name = inst.str("name").orEmpty(),
        type = inst.str("type")?.let { t -> ManagedEventType.entries.firstOrNull { it.name == t } } ?: ManagedEventType.LESSON,
        sinceIso = inst.str("since").orEmpty(),
        untilIso = inst.str("until").orEmpty(),
        locationId = inst.str("locationId"),
        locationText = inst.str("locationText").orEmpty(),
        capacity = (inst["capacity"] as? JsonPrimitive)?.safeInt,
        isVisible = inst.bool("isVisible") ?: true,
        isPublic = inst.bool("isPublic") ?: false,
        isLocked = isLocked(inst),
        wasLocked = isLocked(inst),
        enableNotes = inst.bool("enableNotes") ?: false,
        isCancelled = inst.bool("isCancelled") ?: false,
        description = inst.str("description").orEmpty(),
        trainerPersonIds = (inst["eventInstanceTrainersByInstanceIdList"] as? JsonArray).objects().mapNotNull { it.str("personId") },
        cohortIds = (inst["targetCohortsList"] as? JsonArray).objects().mapNotNull { it.str("cohortId") },
        disciplines = com.tkolymp.shared.event.parseDisciplines(inst["disciplines"]),
    )

    fun parseFollowing(event: JsonObject, now: Instant): List<SeriesDate> {
        fun start(o: JsonObject) = o.str("since")?.let { runCatching { Instant.parse(it) }.getOrNull() }
        val own = start(event) ?: return emptyList()
        val dates = (event.obj("series")?.get("eventsList") as? JsonArray).objects()
        val cancelled = dates.filter { it.bool("isCancelled") == true }.mapNotNull { it.str("id")?.toLongOrNull() }.toSet()
        return dates
            .mapNotNull { e -> e.str("id")?.toLongOrNull()?.let { id -> start(e)?.let { id to it } } }
            .filter { (id, since) -> id.toString() != event.str("id") && since > own && since > now }
            .sortedBy { it.second }
            .map { (id, since) -> SeriesDate(id, since.toString(), isCancelled = id in cancelled) }
    }

    fun parseAnnouncementDraft(a: JsonObject): AnnouncementDraft = AnnouncementDraft(
        title = a.str("title").orEmpty(),
        body = a.str("body").orEmpty(),
        isSticky = a.bool("isSticky") ?: false,
        status = a.str("status")?.let { s -> ManagedAnnouncementStatus.entries.firstOrNull { it.name == s } } ?: ManagedAnnouncementStatus.PUBLISHED,
        cohortIds = (a.obj("announcementAudiences")?.get("nodes") as? JsonArray).objects().mapNotNull { it.str("cohortId") },
        scheduledSinceIso = a.str("scheduledSince"),
        scheduledUntilIso = a.str("scheduledUntil"),
        // Pictures inside the text are attachments too ("inline"); the server keeps track of those by itself.
        attachments = (a.obj("attachments")?.get("nodes") as? JsonArray).objects().filter { it.bool("inline") != true }.mapNotNull { n ->
            n.obj("file")?.let { f -> f.str("id")?.let { AnnouncementFile(it, f.str("displayName") ?: f.str("name").orEmpty()) } }
        },
        audiences = (a.obj("announcementAudiences")?.get("nodes") as? JsonArray).objects().mapNotNull { n ->
            n.str("id")?.let { AnnouncementAudience(it, n.str("cohortId"), n.str("audienceRole")) }
        },
    )

    /** Locked registration is a null period, open registration an unbounded one (matches what the API reads back). */
    private fun registrationPeriod(locked: Boolean): JsonElement =
        if (locked) JsonNull else buildJsonObject { put("start", JsonNull); put("end", JsonNull) }

    /** Without [occurrences] a single event at the draft's own time; two or more are tied together as a series. */
    fun saveEventsVariables(draft: EventDraft, occurrences: List<EventOccurrence> = emptyList()): JsonObject = buildJsonObject {
        put("input", buildJsonObject {
            put("details", buildJsonObject {
                put("name", draft.name.trim())
                put("type", draft.type.name)
                if (draft.locationId != null) put("locationId", draft.locationId)
                put("locationText", draft.locationText.trim())
                if (draft.capacity != null) put("capacity", draft.capacity)
                put("capacityUnit", "PEOPLE")
                put("isVisible", draft.isVisible)
                put("isPublic", draft.isPublic)
                put("registrationPeriod", registrationPeriod(draft.isLocked))
                put("enableNotes", draft.enableNotes)
                if (draft.disciplines.isNotEmpty()) put("disciplines", buildJsonArray { draft.disciplines.distinct().forEach { add(JsonPrimitive(it)) } })
            })
            put("events", buildJsonArray {
                occurrences.map { it.sinceIso to it.untilIso }.ifEmpty { listOf(draft.sinceIso to draft.untilIso) }.forEach { (since, until) ->
                    add(buildJsonObject {
                        put("since", since)
                        put("until", until)
                        put("isCancelled", draft.isCancelled)
                        put("registrations", JsonArray(emptyList()))
                    })
                }
            })
            if (occurrences.size > 1) put("series", buildJsonObject { put("name", draft.name.trim()) })
            put("trainers", buildJsonArray {
                draft.trainerPersonIds.distinct().forEach { pid ->
                    add(buildJsonObject { put("personId", pid) })
                }
            })
            put("cohortIds", buildJsonArray { draft.cohortIds.distinct().forEach { add(JsonPrimitive(it)) } })
        })
    }

    /** Patch for editing an existing instance; trainers and cohorts are not part of it. */
    fun eventPatch(draft: EventDraft): JsonObject = buildJsonObject {
        put("name", draft.name.trim())
        put("type", draft.type.name)
        put("since", draft.sinceIso)
        put("until", draft.untilIso)
        put("locationId", draft.locationId?.let { JsonPrimitive(it) } ?: JsonNull)
        put("locationText", draft.locationText.trim())
        put("capacity", draft.capacity?.let { JsonPrimitive(it) } ?: JsonNull)
        put("isVisible", draft.isVisible)
        put("isPublic", draft.isPublic)
        // The web can set exact registration dates; keep them unless the switch was really flipped here.
        if (draft.isLocked != draft.wasLocked) put("registrationPeriod", registrationPeriod(draft.isLocked))
        put("enableNotes", draft.enableNotes)
        put("isCancelled", draft.isCancelled)
        put("description", draft.description)
        put("disciplines", buildJsonArray { draft.disciplines.distinct().forEach { add(JsonPrimitive(it)) } })
    }

    /** Only the fields whose value differs between [original] and [draft]. */
    fun changedPatch(draft: EventDraft, original: EventDraft): JsonObject {
        val before = eventPatch(original)
        return JsonObject(eventPatch(draft).filter { (key, value) -> before[key] != value })
    }

    /** [patch] for another [date] of the series: its day is kept (or moved by as many days), the new time of day is taken over. */
    fun followingPatch(patch: JsonObject, draft: EventDraft, original: EventDraft, date: SeriesDate, timeZone: TimeZone): JsonObject {
        if ("since" !in patch && "until" !in patch) return patch
        val start = Instant.parse(draft.sinceIso)
        val oldStart = Instant.parse(original.sinceIso)
        val newLocal = start.toLocalDateTime(timeZone)
        val moved = Instant.parse(date.sinceIso).let { own ->
            if (start == oldStart) own
            else {
                val days = oldStart.toLocalDateTime(timeZone).date.daysUntil(newLocal.date)
                LocalDateTime(own.toLocalDateTime(timeZone).date.plus(days, DateTimeUnit.DAY), newLocal.time).toInstant(timeZone)
            }
        }
        val length = Instant.parse(draft.untilIso) - start
        return JsonObject(patch - "since" - "until" + mapOf("since" to JsonPrimitive(moved.toString()), "until" to JsonPrimitive((moved + length).toString())))
    }

    fun textPatch(draft: EventDraft): JsonObject = buildJsonObject {
        put("description", draft.description)
    }

    fun updateEventVariables(instanceId: Long, patch: JsonObject): JsonObject = buildJsonObject {
        put("input", buildJsonObject {
            put("id", instanceId.toString())
            put("patch", patch)
        })
    }

    /** The whole announcement. With [id] it replaces the existing one, whose audiences are therefore sent back as they were. */
    fun upsertAnnouncementVariables(draft: AnnouncementDraft, now: Instant, id: Long? = null): JsonObject = buildJsonObject {
        put("input", buildJsonObject {
            put("info", buildJsonObject {
                if (id != null) put("id", id.toString())
                put("title", draft.title.trim())
                put("body", draft.body)
                put("isSticky", draft.isSticky)
                put("status", draft.status.name)
                put("scheduledSince", publishedFrom(draft, now))
                put("scheduledUntil", draft.scheduledUntilIso)
            })
            put("audiences", buildJsonArray {
                if (id != null) draft.audiences.forEach { a ->
                    add(buildJsonObject { put("id", a.id); a.cohortId?.let { put("cohortId", it) }; a.role?.let { put("audienceRole", it) } })
                } else draft.cohortIds.distinct().forEach { cid -> add(buildJsonObject { put("cohortId", cid) }) }
            })
            put("attachments", buildJsonArray { draft.attachments.forEach { add(JsonPrimitive(it.id)) } })
        })
    }

    /** The server turns a published announcement with a future start into a scheduled one; without a start it is published now. */
    private fun publishedFrom(draft: AnnouncementDraft, now: Instant): String? =
        draft.scheduledSinceIso ?: now.toString().takeIf { draft.status == ManagedAnnouncementStatus.PUBLISHED }

    /** Edits only the announcement's own columns; audiences are left untouched, and the dates unless they changed. */
    fun updateAnnouncementVariables(id: Long, draft: AnnouncementDraft, original: AnnouncementDraft, now: Instant): JsonObject = buildJsonObject {
        put("input", buildJsonObject {
            put("id", id.toString())
            put("patch", buildJsonObject {
                put("title", draft.title.trim())
                put("body", draft.body)
                put("isSticky", draft.isSticky)
                put("status", draft.status.name)
                if (draft.scheduledSinceIso != original.scheduledSinceIso) put("scheduledSince", publishedFrom(draft, now))
                if (draft.scheduledUntilIso != original.scheduledUntilIso) put("scheduledUntil", draft.scheduledUntilIso)
            })
        })
    }
}

private fun JsonElement.dataObject(): JsonObject? = (this as? JsonObject)?.get("data") as? JsonObject
private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.let { it.booleanOrNull ?: it.contentOrNull?.toBooleanStrictOrNull() }
private fun JsonArray?.objects(): List<JsonObject> = this?.mapNotNull { it as? JsonObject }.orEmpty()
