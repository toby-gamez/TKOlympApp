package com.tkolymp.tkolympapp

import com.tkolymp.shared.attendance.AttendanceRow
import com.tkolymp.shared.attendance.AttendanceStatus
import com.tkolymp.shared.attendance.PendingAttendanceEvent
import com.tkolymp.shared.attendance.TrainerAttendanceParser
import com.tkolymp.shared.attendance.TrainerAttendanceService
import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.json.AppJson
import com.tkolymp.shared.network.IGraphQlClient
import com.tkolymp.shared.viewmodels.TrainerAttendanceLogic
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Instant

class TrainerAttendanceTest {

    private val now = Instant.parse("2026-12-05T12:00:00Z")

    private fun event(
        id: Int,
        since: String,
        until: String,
        regs: String,
        cancelled: Boolean = false,
        unknown: Int? = null,
    ): String = """{"id":"$id","name":"E$id","type":"LESSON","since":"$since","until":"$until","isCancelled":$cancelled,
        "locationText":"Hall","location":null,
        ${if (unknown != null) "\"stats\":{\"total\":3,\"unknown\":$unknown,\"attended\":0,\"notExcused\":0}," else ""}
        "registrationsList":[$regs]}"""

    private fun person(id: Int, first: String, status: String = "UNKNOWN", parent: Int? = null, reg: String = "ACTIVE") =
        """{"id":"$id","parentRegistrationId":${parent?.let { "\"$it\"" } ?: "null"},"status":"$status","registrationStatus":"$reg",
        "person":{"id":"p$id","firstName":"$first","lastName":"X"},"couple":null}"""

    private fun couple(id: Int) =
        """{"id":"$id","parentRegistrationId":null,"status":"UNKNOWN","registrationStatus":"ACTIVE","person":null,
        "couple":{"id":"c$id","man":{"firstName":"Adam","lastName":"M"},"woman":{"firstName":"Eva","lastName":"W"}}}"""

    private fun response(vararg events: String): JsonElement =
        AppJson.parseToJsonElement("""{"data":{"eventsList":[${events.joinToString(",")}]}}""")

    @Test
    fun rowsOf_usesLeafRegistrationsAndSkipsCancelled() {
        val e = AppJson.parseToJsonElement(
            event(1, "2026-12-01T10:00:00Z", "2026-12-01T11:00:00Z",
                listOf(couple(10), person(11, "Adam", parent = 10), person(12, "Eva", parent = 10), person(13, "Zed", reg = "CANCELLED")).joinToString(","))
        ).jsonObject
        val rows = TrainerAttendanceParser.rowsOf(e)
        assertEquals(listOf("11", "12"), rows.map { it.registrationId })
        assertEquals("Adam X", rows[0].name)
    }

    @Test
    fun rowsOf_coupleWithoutChildrenIsNamedAfterBothPartners() {
        val e = AppJson.parseToJsonElement(event(1, "2026-12-01T10:00:00Z", "2026-12-01T11:00:00Z", couple(10))).jsonObject
        assertEquals("Adam M – Eva W", TrainerAttendanceParser.rowsOf(e).single().name)
    }

    @Test
    fun parsePending_keepsStartedEventsWithUnknownAttendance() {
        val events = TrainerAttendanceParser.eventObjects(
            response(
                event(1, "2026-12-01T10:00:00Z", "2026-12-01T11:00:00Z", person(11, "A")),
                event(2, "2026-12-05T11:30:00Z", "2026-12-05T13:00:00Z", person(21, "B")), // running: filled during training
                event(7, "2026-12-05T13:00:00Z", "2026-12-05T14:00:00Z", person(71, "H")), // not started yet
                event(3, "2026-11-20T10:00:00Z", "2026-11-20T11:00:00Z", person(31, "C", status = "ATTENDED")), // filled
                event(4, "2026-11-21T10:00:00Z", "2026-11-21T11:00:00Z", person(41, "D"), cancelled = true),
                event(5, "2026-11-22T10:00:00Z", "2026-11-22T11:00:00Z", person(51, "E"), unknown = 0), // server says none
                event(6, "2026-11-23T10:00:00Z", "2026-11-23T11:00:00Z", person(61, "F", status = "NOT_EXCUSED") + "," + person(62, "G")),
            )
        )
        val pending = TrainerAttendanceParser.parsePending(events, now)
        assertEquals(listOf(2L, 1L, 6L), pending.map { it.id })
        assertEquals(1, pending[2].pendingCount)
        assertEquals("Hall", pending[1].location)
    }

    @Test
    fun overviewBannerCountsOnlyEndedEvents() {
        val running = pe(1, "2026-12-05T11:30:00Z", "a" to AttendanceStatus.UNKNOWN).copy(until = "2026-12-05T13:00:00Z")
        val ended = pe(2, "2026-12-01T16:00:00Z", "b" to AttendanceStatus.UNKNOWN, "c" to AttendanceStatus.UNKNOWN)
            .copy(until = "2026-12-01T17:00:00Z")
        val state = com.tkolymp.shared.viewmodels.TrainerAttendanceState(events = listOf(running, ended), loadedAt = now)
        assertEquals(1, state.pendingEventCount)
        assertEquals(2, state.pendingPeopleCount)
    }

    @Test
    fun service_pagesWithTrainerFilterAndSendsMutation() = runTest {
        val sent = mutableListOf<Pair<String, JsonObject?>>()
        val client = object : IGraphQlClient {
            override suspend fun post(query: String, variables: JsonObject?): JsonElement {
                sent += query to variables
                return if (query.contains("updateAttendance")) {
                    AppJson.parseToJsonElement("""{"data":{"updateAttendance":{"result":{"id":"11","status":"ATTENDED"}}}}""")
                } else response(event(1, "2026-12-01T10:00:00Z", "2026-12-01T11:00:00Z", person(11, "A")))
            }
        }
        val service = TrainerAttendanceService(client, CacheService())
        val list = service.fetchPendingEvents(listOf("42"), "2026-09-01T00:00:00Z", now.toString(), now)
        assertEquals(1, list.size)
        val vars = sent.single().second!!
        assertEquals("42", vars["calendarFilter"]!!.jsonObject["trainerIds"]!!.jsonArray.single().jsonPrimitive.content)
        assertEquals("false", vars["condition"]!!.jsonObject["isCancelled"]!!.jsonPrimitive.content)

        // second call is served from cache
        service.fetchPendingEvents(listOf("42"), "2026-09-01T00:00:00Z", now.toString(), now)
        assertEquals(1, sent.size)

        service.setAttendance("11", AttendanceStatus.ATTENDED, null)
        val input = sent.last().second!!["input"]!!.jsonObject
        assertEquals("11", input["eirId"]!!.jsonPrimitive.content)
        assertEquals("ATTENDED", input["status"]!!.jsonPrimitive.content)

        // the mutation invalidates the cache, so the next fetch hits the network again
        service.fetchPendingEvents(listOf("42"), "2026-09-01T00:00:00Z", now.toString(), now)
        assertEquals(3, sent.size)
    }

    @Test
    fun service_setAttendanceThrowsWhenServerReturnsNoResult() = runTest {
        val client = object : IGraphQlClient {
            override suspend fun post(query: String, variables: JsonObject?): JsonElement =
                AppJson.parseToJsonElement("""{"data":{"updateAttendance":null}}""")
        }
        assertFailsWith<IllegalStateException> {
            TrainerAttendanceService(client, CacheService()).setAttendance("1", AttendanceStatus.ATTENDED, null)
        }
    }

    @Test
    fun service_noTrainerIdsMeansNoRequest() = runTest {
        val client = object : IGraphQlClient {
            override suspend fun post(query: String, variables: JsonObject?): JsonElement = error("should not be called")
        }
        assertTrue(TrainerAttendanceService(client, CacheService()).fetchPendingEvents(emptyList(), "a", "b", now).isEmpty())
    }

    private fun pe(id: Long, since: String, vararg rows: Pair<String, AttendanceStatus>) =
        PendingAttendanceEvent(id, "E$id", "LESSON", since, since, null, rows.map { (rid, s) -> AttendanceRow(rid, "N$rid", s) })

    @Test
    fun groupByDay_newestDayFirstAndEventsChronological() {
        val events = listOf(
            pe(1, "2026-12-01T16:00:00Z", "a" to AttendanceStatus.UNKNOWN),
            pe(2, "2026-12-03T09:00:00Z", "b" to AttendanceStatus.UNKNOWN),
            pe(3, "2026-12-01T08:00:00Z", "c" to AttendanceStatus.UNKNOWN, "d" to AttendanceStatus.ATTENDED),
        )
        val days = TrainerAttendanceLogic.groupByDay(events, TimeZone.UTC)
        assertEquals(listOf(LocalDate(2026, 12, 3), LocalDate(2026, 12, 1)), days.map { it.date })
        assertEquals(listOf(3L, 1L), days[1].events.map { it.id })
        assertEquals(2, days[1].pendingCount)
    }

    @Test
    fun withStatusAndPendingIds() {
        val events = listOf(
            pe(1, "2026-12-01T16:00:00Z", "a" to AttendanceStatus.UNKNOWN, "b" to AttendanceStatus.UNKNOWN),
            pe(2, "2026-12-01T18:00:00Z", "c" to AttendanceStatus.ATTENDED),
        )
        assertEquals(listOf("a", "b"), TrainerAttendanceLogic.pendingIds(events))
        val updated = TrainerAttendanceLogic.withStatus(events, mapOf("a" to AttendanceStatus.NOT_EXCUSED))
        assertEquals(AttendanceStatus.NOT_EXCUSED, updated[0].rows[0].status)
        assertEquals(1, updated[0].pendingCount)
        assertTrue(updated[1] === events[1])
    }

    @Test
    fun bulkAttendedCountsOnlyLessons() {
        val lesson = pe(1, "2026-12-01T16:00:00Z", "a" to AttendanceStatus.UNKNOWN)
        val group = pe(2, "2026-12-01T18:00:00Z", "b" to AttendanceStatus.UNKNOWN, "c" to AttendanceStatus.UNKNOWN).copy(type = "GROUP")
        assertTrue(lesson.isLesson)
        assertTrue(!group.isLesson)
        val day = TrainerAttendanceLogic.groupByDay(listOf(lesson, group), TimeZone.UTC).single()
        assertEquals(3, day.pendingCount)
        assertEquals(1, day.pendingLessonCount)
    }

    @Test
    fun pendingFirstMovesUnfilledUpAndKeepsOrderWithinParts() {
        val group = pe(
            1, "2026-12-01T18:00:00Z",
            "a" to AttendanceStatus.ATTENDED, "b" to AttendanceStatus.UNKNOWN,
            "c" to AttendanceStatus.NOT_EXCUSED, "d" to AttendanceStatus.UNKNOWN,
        ).copy(type = "GROUP")
        val sorted = TrainerAttendanceLogic.pendingFirst(listOf(group)).single()
        assertEquals(listOf("b", "d", "a", "c"), sorted.rows.map { it.registrationId })
    }

    @Test
    fun pendingFirstLeavesAlreadyOrderedEventsUntouched() {
        val lesson = pe(1, "2026-12-01T16:00:00Z", "a" to AttendanceStatus.UNKNOWN, "b" to AttendanceStatus.ATTENDED)
        assertTrue(TrainerAttendanceLogic.pendingFirst(listOf(lesson)).single() === lesson)
    }
}
