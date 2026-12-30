package com.tkolymp.shared.demo

import com.tkolymp.shared.graphql.GraphQlOperations as Op
import com.tkolymp.shared.network.GraphQlException
import com.tkolymp.shared.network.IGraphQlClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.time.Instant

/**
 * Stands in for the club API in the demo build: answers every operation of the app from [DemoData], in memory.
 * The logged-in user is a trainer. Edits work until the app is restarted; nothing is ever sent over the network.
 *
 * Objects carry the union of the fields the queries select, so one builder serves all operations.
 */
class DemoGraphQlClient : IGraphQlClient, com.tkolymp.shared.files.IFileUploader {
    private val db by lazy { DemoData() }
    private val mutex = Mutex()
    private val personPatches = mutableMapOf<Long, JsonObject>()

    override suspend fun post(query: String, variables: JsonObject?): JsonElement = withContext(Dispatchers.Default) {
        mutex.withLock { o("data" to answer(query, variables ?: JsonObject(emptyMap()))) }
    }

    private fun answer(q: String, v: JsonObject): JsonObject = when (q) {
        Op.Login -> o("login" to o("result" to o("jwt" to TOKEN)))
        Op.Refresh -> o("refreshJwt" to TOKEN)
        Op.ChangePassword -> o("changePassword" to o("clientMutationId" to null))
        Op.CurrentUserProxies, Op.ManagementCurrentUser, Op.ActiveCouples, Op.CurrentUserByVersion -> o("getCurrentUser" to user())
        Op.ManagementStaff, Op.ManagementOptions, Op.ClubSettings, Op.TenantBankAccount -> o("getCurrentTenant" to tenant())
        Op.ClubData -> o("tenant" to tenant())

        Op.EventsForRange, Op.CohortTrainings -> o("eventsList" to page(selectEvents(v), v).map(::event))
        Op.TrainerAttendanceEvents -> o("eventsList" to page(selectEvents(v).asReversed(), v).map(::event))
        Op.EventDetail, Op.ManagementEventDraft -> o("eventInstance" to db.events[v.id()]?.let(::event))
        Op.EventAttendance -> o("event" to db.events[v.id()]?.let(::event))
        Op.EventSeriesDates -> o("event" to db.events[v.id()]?.let { e ->
            val dates = db.events.values.filter { it.seriesId != null && it.seriesId == e.seriesId }.sortedBy { it.since }
            o("id" to e.id.toString(), "since" to e.since.toString(), "series" to e.seriesId?.let { sid ->
                o("id" to sid.toString(), "eventsList" to dates.map { o("id" to it.id.toString(), "since" to it.since.toString(), "isCancelled" to it.cancelled) })
            })
        })
        Op.EventTrainerSummary -> o("eventTrainerSummaryList" to trainerSummary(v))
        Op.EventConflicts -> o("eventConflictsList" to page(conflicts(v), v))
        Op.UpdateAttendance -> updateAttendance(v.input())
        Op.SetEventInstanceRegistration -> setRegistration(v.input())
        Op.SetLessonDemand -> setDemand(v.input())
        Op.ManagementSaveEvents -> v.input().let { i ->
            val existing = (i["events"] as? JsonArray)?.firstOrNull()?.let { (it as? JsonObject)?.str("id")?.toLongOrNull() }
            if (existing == null) createEvent(i) else replaceEvent(eventOrFail(existing), i)
        }
        Op.ManagementEventAssignments -> o("event" to event(eventOrFail(v.id())).let { e ->
            JsonObject(e + o("registrationsList" to (e["registrationsList"] as JsonArray).filter { (it as JsonObject).str("parentRegistrationId") == null }))
        }, "getCurrentTenant" to o("cohortsList" to db.cohorts.map { c ->
            o("id" to c.id.toString(), "cohortMembershipsList" to db.members(c.id).filter { !it.trainer }.map {
                o("since" to "2020-01-01T00:00:00Z", "until" to null, "status" to "ACTIVE", "person" to o("id" to it.id.toString()))
            })
        }))
        Op.ManagementUpdateEventInstance -> updateEvent(v.input())
        Op.ManagementDeleteEventInstance -> v.input().id().let { id ->
            db.events.remove(id) ?: notFound()
            o("deleteEventInstance" to o("eventInstance" to o("id" to id.toString())))
        }

        Op.Announcements -> o("announcements" to nodes(page(
            db.announcements.values.filter { it.sticky == (v.str("sticky") == "true") && it.status == "PUBLISHED" || it.status in listOf("DRAFT", "SCHEDULED") && it.sticky == (v.str("sticky") == "true") && it.authorPersonId == DemoData.ME }
                .sortedByDescending { it.createdAt }, v).map(::announcement)))
        Op.AnnouncementById, Op.ManagementAnnouncementDraft -> o("announcement" to db.announcements[v.id()]?.let(::announcement))
        Op.ManagementUpsertAnnouncement -> createAnnouncement(v.input())
        Op.ManagementUpdateAnnouncement -> updateAnnouncement(v.input())
        Op.ManagementDeleteAnnouncement -> v.input().id().let { id ->
            db.announcements.remove(id) ?: notFound()
            o("deleteAnnouncement" to o("announcement" to o("id" to id.toString())))
        }

        Op.People, Op.PlanTargets, Op.CompetitionClubPeople -> o("people" to nodes(page(db.people, v).map { person(it) }))
        Op.PersonBasic -> o(
            "person" to db.byId[v.id()]?.let { person(it) },
            "federationCompetitions" to nodes(competitionsOf(setOf(v.id())).sortedByDescending { it.date }.map { competition(it, null) }),
        )
        Op.PersonCompetitions -> o("federationCompetitions" to nodes(page(competitionsOf(setOf(v.id())).sortedByDescending { it.date }, v).map { competition(it, null) }))
        Op.PersonDetails, Op.PersonName, Op.PersonLastActivity, Op.PlanSztsProfile, Op.PlanWdsfLicenses -> o("person" to db.byId[v.id()]?.let { person(it) })
        Op.PersonEventRegistrations -> o("person" to o("eventInstanceRegistrationsList" to db.events.values.flatMap { e ->
            e.leaves.filter { it.personId == v.id() }.map { o("instanceId" to e.id.toString(), "status" to it.status) }
        }))
        Op.PersonAttendedEvents -> o("person" to o("eventRegistrations" to nodes(attended { e ->
            e.leaves.any { it.personId == v.id() && it.status == "ATTENDED" } || v.id() in e.trainers
        })))
        Op.UpdatePerson -> {
            val id = v.id()
            personPatches[id] = JsonObject(personPatches[id].orEmpty() + (v["patch"] as? JsonObject).orEmpty())
            o("updatePerson" to o("clientMutationId" to null))
        }
        Op.CoupleDetail, Op.CoupleName -> o("couple" to db.coupleById[v.id()]?.let(::coupleDetail))
        Op.CoupleAttendedEvents -> o("couple" to o("eventRegistrations" to nodes(attended { e -> e.regs.any { it.coupleId == v.id() && !it.cancelled } })))
        Op.CohortDetail -> o("cohort" to db.cohorts.firstOrNull { it.id == v.id() }?.let { c ->
            JsonObject(cohort(c) + o("cohortMembershipsList" to db.members(c.id).map { o("person" to person(it)) }))
        })
        Op.Scoreboard -> o("scoreboardEntriesList" to scoreboard(v))
        Op.PaymentDebtors -> o("paymentDebtorsList" to debtors())

        Op.Federations -> o("federationsList" to listOf(o("code" to "csts", "name" to "Český svaz tanečního sportu")))
        Op.FederationEventYears -> o("federation" to o("code" to "csts", "name" to "ČSTS", "eventFacets" to o("years" to
            db.fedEvents.groupBy { it.date.year }.map { (y, l) -> o("year" to y, "eventCount" to l.size, "mappedEventCount" to l.size) })))
        Op.FederationEvents -> o("federationEvents" to nodes(page(
            db.fedEvents.filter { v.str("federation") == "csts" && inRange(it.date.toString(), v) }.sortedByDescending { it.date }, v).map(::fedEvent)))
        Op.PlanSuggestedEvents -> o("federationEvents" to nodes(page(db.fedEvents.filter { inRange(it.date.toString(), v) }, v).map(::fedEvent)))
        Op.FederationEventDetail, Op.FederationEventResults -> o("federationEvent" to db.fedEvents.firstOrNull { it.id == v.id() }?.let(::fedEvent))
        Op.FederationCompetitionResults, Op.FederationCompetitionRounds -> o("competition" to db.competitions.firstOrNull { it.id == v.id() }?.let { competition(it, null) })
        Op.FederationTeamRoster -> o("federationCompetitor" to null)
        Op.FederationHighlights -> o("competitionResults" to nodes(page(highlights(v), v)))
        Op.CompetitionsInRange -> v.ids("personIds").let { ids ->
            o("competitions" to nodes(page(competitionsOf(ids).filter { inRange(it.date.toString(), v) }.sortedBy { it.date }, v).map { competition(it, ids) }))
        }
        Op.CohortCompetitions -> v.ids("cohortIds").let { c ->
            val ids = db.people.filter { p -> p.cohorts.any { it in c } }.map { it.id }.toSet()
            o("competitions" to nodes(competitionsOf(ids).filter { inRange(it.date.toString(), v) }.sortedBy { it.date }.map { competition(it, ids) }))
        }
        Op.PlanCompetitionSuggestions -> o("competitionSuggestionsList" to page(suggestions(v), v))
        Op.PlanSztsCompetitions -> o("competitions" to nodes(emptyList<Any>()))
        else -> throw GraphQlException("Operation not available in the demo", null)
    }

    // ---- events ----

    private fun selectEvents(v: JsonObject): List<DemoEvent> {
        val cond = v.obj("condition")
        val range = cond?.obj("overlaps")
        val start = range?.str("start")?.let(::instant)
        val end = range?.str("end")?.let(::instant)
        val filter = v.obj("calendarFilter")
        val types = (cond?.obj("type")?.strings("eqIn") ?: filter?.strings("types"))?.toSet()
        val trainerIds = filter?.strings("trainerIds")?.mapNotNull { it.toLongOrNull() }?.toSet()
        val cohortId = filter?.str("cohortId")?.toLongOrNull()
        val onlyMine = filter?.str("onlyMine") == "true"
        val cancelled = cond?.str("isCancelled")?.toBooleanStrictOrNull()
        return db.events.values.filter { e ->
            (start == null || e.until > start) && (end == null || e.since < end) &&
                (types.isNullOrEmpty() || e.type in types) &&
                (trainerIds == null || e.trainers.any { it in trainerIds }) &&
                (cohortId == null || cohortId in e.cohorts) &&
                (cancelled == null || e.cancelled == cancelled) &&
                (!onlyMine || DemoData.ME in e.trainers || e.leaves.any { it.personId == DemoData.ME })
        }.sortedWith(compareBy({ it.since }, { it.id }))
    }

    private fun event(e: DemoEvent): JsonObject {
        val regs = e.regs.filter { !it.cancelled }.map { registration(it, e) }
        val trainers = e.trainers.map { id ->
            val taken = e.regs.sumOf { it.demands[id] ?: 0 }
            o("id" to "${e.id}$id", "personId" to id.toString(), "person" to personRef(db.person(id)),
                "lessonsOffered" to e.lessonsOffered, "lessonsRemaining" to (e.lessonsOffered - taken).coerceAtLeast(0))
        }
        val cohorts = e.cohorts.mapNotNull { id -> db.cohorts.firstOrNull { it.id == id } }
            .map { o("cohortId" to it.id.toString(), "cohort" to cohort(it)) }
        val leaves = e.leaves
        val registration = o("remainingCapacity" to e.capacity?.let { (it - leaves.size).coerceAtLeast(0) }, "registrationOpen" to e.open)
        return o(
            "id" to e.id.toString(), "type" to e.type, "name" to e.name, "description" to e.description, "disciplines" to e.disciplines,
            "since" to e.since.toString(), "until" to e.until.toString(), "updatedAt" to e.since.toString(), "isCancelled" to e.cancelled,
            "capacity" to e.capacity, "isVisible" to e.visible, "isPublic" to e.public, "enableNotes" to e.notes, "coverImage" to null,
            "remainingPersonSpots" to registration, "registrationInfo" to registration, "managerPersonIds" to emptyList<Any>(), "capacityUnit" to "PEOPLE", "hasPublicDetails" to false,
            "registrationPeriod" to if (e.open) o("empty" to false, "start" to null, "end" to null) else null,
            "locationId" to e.locationId?.toString(), "locationText" to e.locationText,
            "location" to e.locationId?.let { o("id" to it.toString(), "name" to db.locations[it]) },
            "eventTrainersList" to trainers, "trainersList" to trainers, "eventInstanceTrainersByInstanceIdList" to trainers,
            "eventInstancesList" to emptyList<Any>(), "eventTargetCohortsList" to cohorts, "targetCohortsList" to cohorts,
            "eventRegistrationsList" to regs, "registrationsList" to regs, "eventInstanceRegistrationsByInstanceIdList" to regs,
            "stats" to o("total" to leaves.size, "unknown" to leaves.count { it.status == "UNKNOWN" },
                "attended" to leaves.count { it.status == "ATTENDED" }, "notExcused" to leaves.count { it.status == "NOT_EXCUSED" }),
        )
    }

    private fun registration(r: DemoReg, e: DemoEvent) = o(
        "id" to r.id.toString(), "parentRegistrationId" to r.parentId?.toString(), "note" to r.note, "status" to r.status, "attendanceNote" to r.attendanceNote,
        "source" to if (r.personId != null && r.coupleId == null && e.type == "GROUP") "COHORT" else "SELF",
        "registrationStatus" to if (r.cancelled) "CANCELLED" else "ACTIVE", "createdAt" to db.at(db.monday, 8).toString(),
        "personId" to r.personId?.toString(), "person" to r.personId?.let { personRef(db.person(it)) },
        "coupleId" to r.coupleId?.toString(), "couple" to r.coupleId?.let { couple(db.coupleById.getValue(it)) },
        "eventLessonDemandsByRegistrationIdList" to r.demands.filterValues { it > 0 }.map { (t, n) ->
            o("id" to "${r.id}$t", "lessonCount" to n, "trainerId" to "${e.id}$t")
        },
    )

    private fun eventOrFail(id: Long) = db.events[id] ?: notFound()

    private fun attended(match: (DemoEvent) -> Boolean) =
        db.events.values.filter { it.until < db.now && !it.cancelled && match(it) }.sortedByDescending { it.since }.take(200)
            .map { o("id" to it.id.toString(), "event" to event(it)) }

    private fun trainerSummary(v: JsonObject): List<JsonObject> {
        val start = v.str("startRange")?.let(::instant)
        val end = v.str("endRange")?.let(::instant)
        val events = db.events.values.filter { !it.cancelled && (start == null || it.since >= start) && (end == null || it.since < end) }
        return db.trainers.map { t ->
            val mine = events.filter { t.id in it.trainers }
            val withPeople = mine.filter { it.leaves.isNotEmpty() }
            val pending = withPeople.associateWith { e -> e.leaves.count { it.status == "UNKNOWN" } }
            val filled = pending.count { it.value == 0 }
            val unfilled = pending.count { (e, n) -> n == e.leaves.size }
            o("personId" to t.id.toString(), "groupCount" to mine.count { it.type == "GROUP" }, "lessonCount" to mine.count { it.type == "LESSON" },
                "attendance" to o("totalEvents" to withPeople.size, "filledEvents" to filled, "unfilledEvents" to unfilled,
                    "partiallyFilledEvents" to withPeople.size - filled - unfilled,
                    "filledRatio" to if (withPeople.isEmpty()) 0.0 else filled.toDouble() / withPeople.size,
                    "totalAttendances" to withPeople.sumOf { it.leaves.size }, "pendingAttendances" to pending.values.sum()))
        }
    }

    private fun conflicts(v: JsonObject): List<JsonObject> {
        val start = v.str("start")?.let(::instant)
        val end = v.str("end")?.let(::instant)
        val events = db.events.values.filter { !it.cancelled && (start == null || it.until > start) && (end == null || it.since < end) }.sortedBy { it.since }
        val byPerson = mutableMapOf<Long, MutableList<DemoEvent>>()
        events.forEach { e -> (e.leaves.mapNotNull { it.personId } + e.trainers).distinct().forEach { byPerson.getOrPut(it) { mutableListOf() } += e } }
        return byPerson.flatMap { (pid, list) ->
            list.flatMapIndexed { i, a ->
                list.drop(i + 1).takeWhile { it.since < a.until }.map { b ->
                    o("personId" to pid.toString(), "personName" to db.person(pid).name,
                        "firstEventId" to a.id.toString(), "firstEventName" to title(a), "firstSince" to a.since.toString(), "firstUntil" to a.until.toString(),
                        "secondEventId" to b.id.toString(), "secondEventName" to title(b), "secondSince" to b.since.toString(), "secondUntil" to b.until.toString())
                }
            }
        }
    }

    private fun title(e: DemoEvent) = e.name ?: "Lekce: ${e.trainers.joinToString { db.person(it).name }}"

    private fun updateAttendance(input: JsonObject): JsonObject {
        val id = input.str("eirId")?.toLongOrNull()
        val reg = db.events.values.firstNotNullOfOrNull { e -> e.regs.firstOrNull { it.id == id } } ?: notFound()
        reg.status = input.str("status") ?: "UNKNOWN"
        reg.attendanceNote = input.str("note")
        return o("updateAttendance" to o("result" to o("id" to reg.id.toString(), "status" to reg.status)))
    }

    private fun setRegistration(input: JsonObject): JsonObject {
        val e = eventOrFail(input.id("eventId"))
        val personId = input.str("personId")?.toLongOrNull()
        val coupleId = input.str("coupleId")?.toLongOrNull()
        fun find() = e.regs.firstOrNull { it.parentId == null && !it.cancelled && it.personId == personId && it.coupleId == coupleId }
        var reg = find()
        if (input.str("isRegistered") == "true") {
            if (reg == null) { db.register(e, personId, coupleId); reg = find() ?: notFound() }
            input.str("note")?.let { reg.note = it }
            val counts = input.strings("lessonCounts").orEmpty()
            input.strings("lessonTrainerIds").orEmpty().forEachIndexed { i, t -> reg.demands[trainerPersonId(e, t)] = counts.getOrNull(i)?.toIntOrNull() ?: 0 }
        } else if (reg != null) {
            e.regs.filter { it.id == reg.id || it.parentId == reg.id }.forEach { it.cancelled = true }
        }
        return o("setEventInstanceRegistration" to o("eventInstanceRegistration" to
            o("id" to (reg?.id ?: 0).toString(), "registrationStatus" to if (reg == null || reg.cancelled) "CANCELLED" else "ACTIVE")))
    }

    private fun setDemand(input: JsonObject): JsonObject {
        val id = input.id("registrationId")
        val e = db.events.values.firstOrNull { ev -> ev.regs.any { it.id == id } } ?: notFound()
        val trainer = trainerPersonId(e, input.str("trainerId").orEmpty())
        e.regs.first { it.id == id }.demands[trainer] = input.str("lessonCount")?.toIntOrNull() ?: 0
        return o("setLessonDemand" to o("eventLessonDemand" to o("id" to "$id$trainer")))
    }

    /** Lesson demands name the event-trainer row ("<event><person>"), not the person. */
    private fun trainerPersonId(e: DemoEvent, raw: String): Long =
        e.trainers.firstOrNull { "${e.id}$it" == raw } ?: raw.toLongOrNull() ?: notFound()

    private fun createEvent(input: JsonObject): JsonObject {
        val d = input.obj("details") ?: notFound()
        val seriesId = if (input.obj("series") != null) db.newId() else null
        val ids = (input["events"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.map { inst ->
            val e = DemoEvent(
                db.newId(), d.str("type") ?: "LESSON", null, Instant.parse(inst.str("since")!!), Instant.parse(inst.str("until")!!),
                trainers = (input["trainers"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.str("personId")?.toLongOrNull() },
                cohorts = input.strings("cohortIds").orEmpty().mapNotNull { it.toLongOrNull() }, locationId = null, seriesId = seriesId,
            )
            patch(e, d)
            e.cancelled = inst.str("isCancelled") == "true"
            // Like the club's server, a group training signs up the members of its groups.
            if (e.type == "GROUP") e.cohorts.flatMap(db::members).distinct().filter { !it.trainer }.forEach { db.register(e, it.id, null) }
            db.events[e.id] = e
            e.id.toString()
        }
        return o("saveEvents" to o("eventInstances" to ids.map { o("id" to it) }))
    }

    /** Like the club's server: the event and its registrations end up as sent, everyone left out is signed out. */
    private fun replaceEvent(e: DemoEvent, input: JsonObject): JsonObject {
        input.obj("details")?.let { patch(e, it) }
        e.trainers = (input["trainers"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.str("personId")?.toLongOrNull() }
        e.cohorts = input.strings("cohortIds").orEmpty().mapNotNull { it.toLongOrNull() }
        val rows = ((input["events"] as JsonArray).first() as JsonObject)["registrations"] as? JsonArray
        val wanted = rows.orEmpty().mapNotNull { it as? JsonObject }.map { it.str("personId")?.toLongOrNull() to it.str("coupleId")?.toLongOrNull() }.toSet()
        val top = e.regs.filter { it.parentId == null && !it.cancelled }
        val gone = top.filter { (it.personId to it.coupleId) !in wanted }.map { it.id }.toSet()
        e.regs.filter { it.id in gone || it.parentId in gone }.forEach { it.cancelled = true }
        (wanted - top.map { it.personId to it.coupleId }.toSet()).forEach { (person, couple) -> db.register(e, person, couple) }
        return o("saveEvents" to o("eventInstances" to listOf(o("id" to e.id.toString()))))
    }

    private val files = mutableMapOf<Long, Pair<String, String>>()

    /** Nothing leaves the device: only the name is kept, so the attachment can be listed. */
    override suspend fun upload(bytes: ByteArray, contentType: String, fileName: String): String =
        mutex.withLock { db.newId().also { files[it] = fileName to contentType }.toString() }

    private fun updateEvent(input: JsonObject): JsonObject {
        val e = eventOrFail(input.id())
        input.obj("patch")?.let { patch(e, it) }
        return o("updateEventInstance" to o("eventInstance" to o("id" to e.id.toString())))
    }

    private fun patch(e: DemoEvent, p: JsonObject) {
        fun flag(key: String, set: (Boolean) -> Unit) { p.str(key)?.toBooleanStrictOrNull()?.let(set) }
        if ("name" in p) e.name = p.str("name")?.takeIf { it.isNotBlank() }
        p.str("type")?.let { e.type = it }
        p.str("since")?.let { e.since = Instant.parse(it) }
        p.str("until")?.let { e.until = Instant.parse(it) }
        if ("locationId" in p) e.locationId = p.str("locationId")?.toLongOrNull()
        p.str("locationText")?.let { e.locationText = it }
        if ("capacity" in p) e.capacity = p.str("capacity")?.toIntOrNull()
        p.str("description")?.let { e.description = it }
        p.strings("disciplines")?.let { e.disciplines = it }
        if ("registrationPeriod" in p) e.open = p["registrationPeriod"] !is JsonNull
        flag("isVisible") { e.visible = it }
        flag("isPublic") { e.public = it }
        flag("enableNotes") { e.notes = it }
        flag("isCancelled") { e.cancelled = it }
    }

    // ---- announcements ----

    private fun announcement(a: DemoAnnouncement): JsonObject {
        val author = db.person(a.authorPersonId)
        return o(
            "id" to a.id.toString(), "title" to a.title, "body" to a.body, "isSticky" to a.sticky, "status" to a.status,
            "createdAt" to a.createdAt.toString(), "updatedAt" to a.updatedAt.toString(), "authorName" to author.name, "authorId" to author.id.toString(),
            "author" to o("id" to author.id.toString(), "uJmeno" to author.first, "uPrijmeni" to author.last, "userProxiesList" to emptyList<Any>()),
            "scheduledSince" to a.scheduledSince, "scheduledUntil" to a.scheduledUntil,
            "attachments" to nodes(a.files.mapNotNull { id ->
                files[id]?.let { (name, type) -> o("inline" to false, "file" to o("id" to id.toString(), "name" to name, "contentType" to type, "url" to "https://demo.invalid/f/$id")) }
            }),
            "announcementAudiences" to nodes(a.cohorts.map { o("id" to "${a.id}$it", "cohortId" to it.toString()) }),
        )
    }

    private fun createAnnouncement(input: JsonObject): JsonObject {
        val info = input.obj("info") ?: notFound()
        val cohorts = (input["audiences"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.str("cohortId")?.toLongOrNull() }
        val a = info.str("id")?.toLongOrNull()?.let { db.announcements[it] ?: notFound() }
            ?: DemoAnnouncement(db.newId(), "", "", false, "PUBLISHED", DemoData.ME, db.now, db.now, cohorts)
        a.files = input.strings("attachments").orEmpty().mapNotNull { it.toLongOrNull() }
        patch(a, info)
        db.announcements[a.id] = a
        return o("upsertAnnouncement" to o("announcement" to o("id" to a.id.toString())))
    }

    private fun updateAnnouncement(input: JsonObject): JsonObject {
        val a = db.announcements[input.id()] ?: notFound()
        input.obj("patch")?.let { patch(a, it) }
        a.updatedAt = db.now
        return o("updateAnnouncement" to o("announcement" to o("id" to a.id.toString())))
    }

    private fun patch(a: DemoAnnouncement, p: JsonObject) {
        p.str("title")?.let { a.title = it }
        p.str("body")?.let { a.body = it }
        p.str("isSticky")?.let { a.sticky = it == "true" }
        if ("scheduledSince" in p) a.scheduledSince = p.str("scheduledSince")
        if ("scheduledUntil" in p) a.scheduledUntil = p.str("scheduledUntil")
        p.str("status")?.let { a.status = it }
        // Published with a future start means scheduled, as on the club's server.
        if (a.status == "PUBLISHED" && a.scheduledSince?.let(::instant)?.let { it > db.now } == true) a.status = "SCHEDULED"
    }

    // ---- people and club ----

    private fun user() = db.person(DemoData.ME).let { me ->
        o("id" to DemoData.MY_USER_ID, "uEmail" to "trener@example.com", "uJmeno" to me.first, "uPrijmeni" to me.last, "uLogin" to "trener", "tenantId" to "1",
            "createdAt" to "2020-09-01T08:00:00Z", "updatedAt" to "2020-09-01T08:00:00Z", "lastLogin" to db.now.toString(), "lastActiveAt" to db.now.toString(),
            "userProxiesList" to listOf(o("status" to "ACTIVE", "person" to person(me))))
    }

    private fun tenant() = o(
        "lockEventsByDefault" to false, "enableRegistration" to false, "useTrainerInitials" to false, "accentLight" to null, "accentDark" to null,
        // No account on purpose: a demo payment QR code must not be payable.
        "bankAccount" to null,
        "tenantTrainersList" to db.trainers.map { t ->
            o("personId" to t.id.toString(), "status" to "ACTIVE", "person" to personRef(t), "isVisible" to true, "disciplines" to listOf("STANDARD", "LATIN"),
                "guestPrice45Min" to o("amount" to "700.00", "currency" to "CZK"), "guestPayout45Min" to null)
        },
        "tenantAdministratorsList" to emptyList<Any>(),
        "tenantLocationsList" to db.locations.map { (id, name) -> o("id" to id.toString(), "name" to name) },
        "cohortsList" to db.cohorts.sortedBy { it.name }.map(::cohort),
    )

    private fun cohort(c: DemoCohort) = o("id" to c.id.toString(), "name" to c.name, "colorRgb" to c.color, "description" to c.description,
        "location" to c.location, "image" to null, "isVisible" to true, "isArchived" to false, "cohortGroup" to null)

    private fun personRef(p: DemoPerson) = o("id" to p.id.toString(), "name" to p.name, "firstName" to p.first, "lastName" to p.last,
        "prefixTitle" to "", "suffixTitle" to "", "image" to null)

    private fun couple(c: DemoCouple) = o("id" to c.id.toString(), "name" to c.name, "manId" to c.man.id.toString(), "womanId" to c.woman.id.toString(),
        "man" to personRef(c.man), "woman" to personRef(c.woman), "since" to c.since, "until" to null, "status" to "ACTIVE", "image" to null)

    private fun person(p: DemoPerson): JsonObject {
        val couples = listOfNotNull(db.coupleOf(p.id)?.let(::couple))
        val base = o(
            "id" to p.id.toString(), "name" to p.name, "firstName" to p.first, "lastName" to p.last, "prefixTitle" to "", "suffixTitle" to "", "image" to null,
            "birthDate" to p.birth, "gender" to if (p.man) "MAN" else "WOMAN", "roles" to if (p.trainer) listOf("MEMBER", "TRAINER") else listOf("MEMBER"),
            "email" to "osoba${p.id}@example.com", "phone" to null, "nationality" to "203", "cstsId" to if (p.stt != null || p.lat != null) (10_000_000 + p.id).toString() else null,
            "wdsfId" to null, "ageGroup" to p.ageGroup, "ageGroupNextYear" to p.ageGroup, "note" to null,
            "address" to o("street" to "Ukázková", "conscriptionNumber" to "1", "orientationNumber" to "", "city" to "Vzorov", "district" to "", "region" to "", "postalCode" to "00000"),
            "activeCouplesList" to couples, "allCouplesList" to couples, "couplesList" to couples,
            "cohortMembershipsList" to p.cohorts.mapNotNull { id -> db.cohorts.firstOrNull { it.id == id } }
                .map { o("cohort" to cohort(it), "since" to "2025-09-01T00:00:00Z", "until" to null) },
            "cstsProgressList" to nodes(progress(p)), "federationCategoryProgresses" to nodes(emptyList<Any>()),
            "federationPeople" to nodes(if (p.stt == null && p.lat == null || p.trainer) emptyList() else listOf(
                o("federation" to "csts", "externalId" to (10_000_000 + p.id).toString(), "canonicalName" to p.name, "dob" to p.birth, "ageGroup" to p.ageGroup,
                    "medicalCheckupExpiration" to db.today.plus(120, DateTimeUnit.DAY).toString(), "licenses" to nodes(emptyList<Any>()),
                    "competitorComponents" to o("totalCount" to 1)))),
            "federationRanklistEntries" to nodes(emptyList<Any>()),
            "lastActivity" to o("lessonAt" to db.events.values.filter { e -> e.type == "LESSON" && e.until < db.now && e.leaves.any { it.personId == p.id } }.maxOfOrNull { it.since }?.toString()),
        )
        return JsonObject(base + personPatches[p.id].orEmpty())
    }

    private fun progress(p: DemoPerson): List<JsonObject> = listOfNotNull(p.stt?.let { "Standard" to it }, p.lat?.let { "Latin" to it }).map { (d, cls) ->
        o("points" to (40 + p.id % 97).toString(), "finals" to (p.id % 5).toInt(), "domesticFinals" to (p.id % 5).toInt(), "foreignFinals" to 0,
            "competitor" to o("name" to (db.coupleOf(p.id)?.name ?: p.name), "federation" to "csts"), "category" to category(d, cls, p.ageGroup))
    }

    private fun category(discipline: String, cls: String, age: String, name: String? = null) = o(
        "id" to "${discipline.first().code}${cls.first().code}", "name" to (name ?: "$cls $discipline"), "series" to "Amateur", "discipline" to discipline,
        "ageGroup" to age, "genderGroup" to "MIXED", "class" to cls, "competitorType" to "COUPLE", "baseDanceProgramId" to null)

    private fun coupleDetail(c: DemoCouple): JsonObject = JsonObject(couple(c) + o(
        "ageGroup" to c.man.ageGroup, "ageGroupNextYear" to c.man.ageGroup,
        "federationCompetitors" to nodes(if (c.man.stt == null) emptyList() else listOf(o(
            "federation" to "csts", "externalId" to (60_000 + c.id).toString(), "name" to c.name, "ageGroup" to c.man.ageGroup, "latestResultAt" to null,
            "categoryProgressesList" to progress(c.man), "ranklistEntries" to nodes(emptyList<Any>()),
            "competitionResultsList" to db.competitions.filter { it.entries[c.id] != null }.sortedByDescending { it.date }
                .map { k -> JsonObject(result(k, c, k.entries.getValue(c.id)!!) + o("competition" to competition(k, null))) })))))

    private fun scoreboard(v: JsonObject): List<JsonObject> {
        val cohort = v.str("cohortId")?.toLongOrNull()
        val since = v.str("since")
        val until = v.str("until")
        val counts = mutableMapOf<Long, IntArray>()
        db.events.values.forEach { e ->
            val d = e.since.toString().take(10)
            if (since != null && d < since.take(10) || until != null && d >= until.take(10)) return@forEach
            e.leaves.forEach { r -> if (r.status == "ATTENDED" && r.personId != null) counts.getOrPut(r.personId) { IntArray(3) }[if (e.type == "LESSON") 0 else if (e.type == "GROUP") 1 else 2]++ }
        }
        return counts.map { (id, n) -> db.person(id) to n }.filter { (p, _) -> cohort == null || cohort in p.cohorts }
            .sortedByDescending { (_, n) -> n[0] + n[1] * 2 + n[2] * 3 }
            .mapIndexed { i, (p, n) ->
                o("ranking" to i + 1, "personId" to p.id.toString(), "person" to personRef(p), "totalScore" to n[0] + n[1] * 2 + n[2] * 3,
                    "lessonTotalScore" to n[0], "groupTotalScore" to n[1] * 2, "eventTotalScore" to n[2] * 3, "manualTotalScore" to 0, "competitionTotalScore" to 0)
            }
    }

    private fun debtors(): List<JsonObject> = listOf(Triple(DemoData.ME, "450.00", 12), Triple(105L, "1800.00", -4), Triple(203L, "1500.00", 6), Triple(403L, "2200.00", 14))
        .mapIndexed { i, (pid, amount, due) ->
            val id = (9001 + i).toString()
            o("id" to id, "paymentId" to id, "personId" to pid.toString(), "person" to personRef(db.person(pid)), "price" to o("amount" to amount, "currency" to "CZK"),
                "payment" to o("id" to id, "variableSymbol" to "00000$id", "specificSymbol" to null, "status" to "UNPAID", "dueAt" to db.at(db.today.plus(due, DateTimeUnit.DAY), 12).toString()))
        }

    // ---- competitions ----

    private fun hasPerson(coupleId: Long, ids: Set<Long>) = db.coupleById.getValue(coupleId).let { it.man.id in ids || it.woman.id in ids }
    private fun competitionsOf(ids: Set<Long>) = db.competitions.filter { c -> c.entries.keys.any { hasPerson(it, ids) } }
    private fun competitor(c: DemoCouple) = o("id" to c.id.toString(), "name" to c.name, "competitorType" to "COUPLE", "peopleList" to listOf(personRef(c.man), personRef(c.woman)))
    private fun result(k: DemoCompetition, c: DemoCouple, rank: Int) = o("competitorId" to c.id.toString(), "ranking" to rank, "rankingTo" to rank,
        "pointGain" to ((k.participants - rank) * 5).toString(), "isFinal" to (rank <= 6), "competitor" to competitor(c))

    private fun competition(k: DemoCompetition, ids: Set<Long>?): JsonObject {
        val entries = k.entries.filterKeys { ids == null || hasPerson(it, ids) }
        val results = entries.mapNotNull { (cid, rank) -> rank?.let { result(k, db.coupleById.getValue(cid), it) to it } }.sortedBy { it.second }.map { it.first }
        return o(
            "id" to k.id.toString(), "federation" to "csts", "startDate" to k.date.toString(), "checkInEnd" to "09:30:00", "competitionType" to k.type,
            "status" to if (k.date < db.today) "COMPLETED" else "PLANNED", "participantsTotal" to if (k.date < db.today) k.participants else null,
            "category" to category(k.discipline, k.cls, k.ageGroup, k.category), "event" to fedEventRef(k.fedEvent), "officials" to nodes(emptyList<Any>()),
            "entriesList" to entries.keys.map { cid -> o("competitorId" to cid.toString(), "cancelled" to false, "competitor" to competitor(db.coupleById.getValue(cid))) },
            "resultsList" to results, "roundsList" to emptyList<Any>(),
        )
    }

    private fun fedEventRef(e: DemoFedEvent) = o("id" to e.id.toString(), "federation" to "csts", "externalId" to e.id.toString(), "name" to e.name, "city" to e.city,
        "location" to e.location, "country" to "CZ", "startDate" to e.date.toString(), "endDate" to e.date.toString(),
        "status" to if (e.date < db.today) "COMPLETED" else "PLANNED", "officials" to nodes(emptyList<Any>()))

    private fun fedEvent(e: DemoFedEvent): JsonObject {
        val list = db.competitions.filter { it.fedEvent === e }
        fun total(n: Int) = o("totalCount" to n)
        val types = listOf("CUP", "RANKING", "LEAGUE", "CHAMPIONSHIP", "TOP_LEVEL", "SUPER_LEAGUE", "G_CUP").associate { t -> "type$t" to total(list.count { it.type == t }) }
        return JsonObject(fedEventRef(e) + types + o(
            "competitions" to o("totalCount" to list.size, "nodes" to list.map { competition(it, null) }),
            "completedCompetitions" to total(if (e.date < db.today) list.size else 0)))
    }

    private fun highlights(v: JsonObject): List<JsonObject> {
        val ids = v.ids("personIds")
        val max = v.str("maxRanking")?.toIntOrNull()
        val types = v.strings("types")
        return db.competitions.filter { inRange(it.date.toString(), v) && (types == null || it.type in types) }.sortedByDescending { it.id }.flatMap { k ->
            k.entries.filter { (cid, rank) -> rank != null && hasPerson(cid, ids) && (max == null || rank <= max) }
                .map { (cid, rank) -> JsonObject(result(k, db.coupleById.getValue(cid), rank!!) + o("competition" to competition(k, null))) }
        }
    }

    private fun suggestions(v: JsonObject): List<JsonObject> {
        val events = v.ids("eventIds")
        val people = v.ids("personIds")
        val coupleId = v.str("coupleId")?.toLongOrNull()
        val cohortId = v.str("cohortId")?.toLongOrNull()
        val everyone = people.isEmpty() && coupleId == null && cohortId == null
        return db.competitions.filter { it.fedEvent.id in events && it.date >= db.today }.flatMap { k ->
            k.entries.keys.map(db.coupleById::getValue)
                .filter { c -> everyone || c.id == coupleId || c.man.id in people || c.woman.id in people || cohortId != null && cohortId in c.man.cohorts }
                .map { c -> o("status" to if (c.id % 2 == 1L) "registered" else "suggested", "competition" to competition(k, null), "person" to null, "couple" to couple(c)) }
        }
    }

    // ---- JSON helpers ----

    private fun notFound(): Nothing = throw GraphQlException("Not found in the demo data", null)
    private fun nodes(list: List<Any?>) = o("nodes" to list)
    private fun <T> page(list: List<T>, v: JsonObject): List<T> =
        list.drop(v.str("offset")?.toIntOrNull() ?: 0).take(v.str("first")?.toIntOrNull() ?: Int.MAX_VALUE)

    private fun o(vararg pairs: Pair<String, Any?>): JsonObject = JsonObject(pairs.associate { (k, x) -> k to json(x) })
    private fun json(x: Any?): JsonElement = when (x) {
        null -> JsonNull
        is JsonElement -> x
        is String -> JsonPrimitive(x)
        is Number -> JsonPrimitive(x)
        is Boolean -> JsonPrimitive(x)
        is Iterable<*> -> JsonArray(x.map(::json))
        else -> error("Unsupported demo value: $x")
    }

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.strings(key: String): List<String>? = (this[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    private fun JsonObject.ids(key: String): Set<Long> = strings(key).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
    private fun JsonObject.id(key: String = "id"): Long = str(key)?.toLongOrNull() ?: -1L
    private fun JsonObject.input(): JsonObject = obj("input") ?: notFound()

    /** `since` inclusive, `until` exclusive, both plain dates. */
    private fun inRange(date: String, v: JsonObject): Boolean =
        (v.str("since")?.let { date >= it.take(10) } ?: true) && (v.str("until")?.let { date < it.take(10) } ?: true)

    private fun instant(raw: String): Instant? =
        runCatching { Instant.parse(raw) }.getOrNull() ?: runCatching { Instant.parse(raw.take(10) + "T00:00:00Z") }.getOrNull()

    companion object {
        /** A structurally valid, unsigned JWT that expires in 2100; worthless anywhere but in this client. */
        @OptIn(ExperimentalEncodingApi::class)
        val TOKEN: String = listOf("""{"alg":"none"}""", """{"exp":4102444800,"demo":true}""", "demo")
            .joinToString(".") { Base64.UrlSafe.encode(it.encodeToByteArray()) }
    }
}
