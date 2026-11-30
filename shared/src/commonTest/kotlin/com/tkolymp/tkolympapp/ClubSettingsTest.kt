package com.tkolymp.tkolympapp

import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.club.ClubService
import com.tkolymp.shared.club.ClubSettings
import com.tkolymp.shared.club.trainerInitials
import com.tkolymp.shared.management.ManagementGraphQl
import com.tkolymp.shared.management.ManagementService
import com.tkolymp.shared.network.IGraphQlClient
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ClubSettingsTest {
    private fun obj(json: String) = Json.parseToJsonElement(json).jsonObject

    private class FixedClient(private val body: String) : IGraphQlClient {
        val calls = mutableListOf<JsonObject?>()
        override suspend fun post(query: String, variables: JsonObject?): JsonElement {
            calls += variables
            return Json.parseToJsonElement(body)
        }
    }

    @Test
    fun hslIsConverted() {
        assertEquals(0xFFFF0000L, ClubSettings.parseHsl("hsl(0deg 100% 50%)"))
        assertEquals(0xFF00FF00L, ClubSettings.parseHsl("hsl(120, 100%, 50%)"))
        assertEquals(0xFF0000FFL, ClubSettings.parseHsl("hsl(240deg 100% 50%)"))
        assertEquals(0xFFFFFFFFL, ClubSettings.parseHsl("hsl(7deg 0% 100%)"))
        assertNull(ClubSettings.parseHsl("red"))
    }

    @Test
    fun incompleteOrBrokenScaleIsIgnored() {
        val step = "\"hsl(0deg 100% 50%)\""
        val full = List(12) { step }.joinToString(",")
        val broken = (List(11) { step } + "null").joinToString(",")
        val s = ClubSettings.parse(obj("""{"accentLight":[$full],"accentDark":[$broken],"enableRegistration":true}"""))
        assertEquals(12, s.accentLight?.size)
        assertNull(s.accentDark)
        assertTrue(s.enableRegistration)
        assertFalse(s.useTrainerInitials)
    }

    @Test
    fun initials() {
        assertEquals("JN", trainerInitials("Mgr. Jan Novák"))
        assertEquals("", trainerInitials(""))
    }

    @Test
    fun lockEventsByDefaultIsParsed() {
        assertTrue(ManagementGraphQl.parseOptions(obj("""{"lockEventsByDefault":true}""")).lockEventsByDefault)
        assertFalse(ManagementGraphQl.parseOptions(obj("{}")).lockEventsByDefault)
    }

    @Test
    fun conflictsAreParsedAndSorted() = runTest {
        fun row(id: Int, since: String) = """{"personId":"1","personName":"A","firstEventId":"$id","firstSince":"$since","secondEventId":"9"}"""
        val client = FixedClient("""{"data":{"eventConflictsList":[${row(5, "2026-12-02")},${row(4, "2026-12-01")},{"personId":"1"}]}}""")
        val list = ManagementService(client, CacheService()).getEventConflicts("a", "b")
        assertEquals(listOf(4L, 5L), list.map { it.first.id })
        assertEquals(1, client.calls.size)
    }

    @Test
    fun missingConflictsAreAnErrorNotAnEmptyList() = runTest {
        assertFailsWith<IllegalStateException> {
            ManagementService(FixedClient("""{"data":{"eventConflictsList":null}}"""), CacheService()).getEventConflicts("a", "b")
        }
    }

    @Test
    fun cohortCompetitionsAreGroupedAndWithdrawnOnesDropped() = runTest {
        val body = """{"data":{"competitions":{"nodes":[
            {"startDate":"2026-12-05","event":{"id":"1","name":"Liga"},"entriesList":[{"cancelled":false,"competitor":{"name":"","peopleList":[{"name":"A"},{"name":"B"}]}}]},
            {"startDate":"2026-12-05","event":{"id":"1","name":"Liga"},"entriesList":[{"cancelled":false,"competitor":{"name":"C"}},{"cancelled":true,"competitor":{"name":"D"}}]},
            {"startDate":"2026-12-06","event":{"id":"2"},"entriesList":[{"cancelled":true,"competitor":{"name":"E"}}]}
        ]}}}"""
        val list = ClubService(FixedClient(body), CacheService()).fetchCohortCompetitions("7", "2026-12-01", "2027-01-01")
        assertEquals(1, list.size)
        assertEquals(listOf("A - B", "C"), list.single().competitors)
    }
}
