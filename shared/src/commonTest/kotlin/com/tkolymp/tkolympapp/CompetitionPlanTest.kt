package com.tkolymp.tkolympapp

import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.competitionplan.AthleteLicense
import com.tkolymp.shared.competitionplan.CompetitionPlanService
import com.tkolymp.shared.competitionplan.PlanStatus
import com.tkolymp.shared.competitionplan.PlanTarget
import com.tkolymp.shared.competitionplan.SztsCategory
import com.tkolymp.shared.competitionplan.SztsProfile
import com.tkolymp.shared.competitionplan.activeWdsfDivisions
import com.tkolymp.shared.competitionplan.licenseDivision
import com.tkolymp.shared.competitionplan.sztsMatches
import com.tkolymp.shared.competitionplan.wdsfLicensesAllow
import com.tkolymp.shared.graphql.GraphQlOperations
import com.tkolymp.shared.network.IGraphQlClient
import com.tkolymp.shared.viewmodels.planRange
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CompetitionPlanTest {

    // ---- WDSF licenses ----

    @Test
    fun `license disciplines map to server divisions`() {
        assertEquals("General", licenseDivision("LATIN"))
        assertEquals("General", licenseDivision("TEN_DANCE"))
        assertEquals("Professional", licenseDivision("PD_LATIN"))
        assertEquals("Breaking", licenseDivision("BREAKING"))
        assertEquals("HipHop", licenseDivision("HIPHOP"))
        assertEquals(null, licenseDivision("UNKNOWN"))
    }

    @Test
    fun `expired or outdated licenses open nothing`() {
        val licenses = listOf(
            AthleteLicense("STANDARD", "EXPIRED", null),
            AthleteLicense("LATIN", "ACTIVE", "2026-12-31")
        )
        assertEquals(setOf("General"), activeWdsfDivisions(licenses, "2026-12-20"))
        assertEquals(emptySet(), activeWdsfDivisions(licenses, "2027-01-10"))
    }

    @Test
    fun `couple needs both partners licensed for the division`() {
        val ok = listOf(AthleteLicense("LATIN", "ACTIVE", null))
        val expired = listOf(AthleteLicense("LATIN", "EXPIRED", "2025-12-31"))
        assertTrue(wdsfLicensesAllow("General", listOf(ok, ok), "2027-01-10"))
        assertFalse(wdsfLicensesAllow("General", listOf(ok, expired), "2027-01-10"))
        assertFalse(wdsfLicensesAllow("Professional", listOf(ok, ok), "2027-01-10"))
        assertTrue(wdsfLicensesAllow("Any", listOf(ok), "2027-01-10"))
        assertFalse(wdsfLicensesAllow("General", emptyList(), "2027-01-10"))
    }

    // ---- SZTŠ matching ----

    private val couple = SztsProfile(
        competitorId = "szts:1", competitorName = "A – B", competitorType = "COUPLE",
        series = "Open", discipline = "Latin", competitorClass = "C",
        ageGroup = "Youth", allowedAgeGroups = listOf("Adult")
    )

    private fun cat(cls: String? = "C", age: String? = "Youth", discipline: String = "Latin", type: String = "COUPLE", gender: String? = "mixed") =
        SztsCategory("Open", discipline, cls, type, age, gender)

    @Test
    fun `szts matches class and class range and open and allowed age groups`() {
        assertTrue(sztsMatches(couple, cat()))
        assertTrue(sztsMatches(couple, cat(cls = "Open")))
        assertTrue(sztsMatches(couple, cat(cls = "D-B")))
        assertTrue(sztsMatches(couple, cat(age = "Adult")))
        assertFalse(sztsMatches(couple, cat(cls = "B")))
        assertFalse(sztsMatches(couple, cat(cls = "A-S")))
        assertFalse(sztsMatches(couple, cat(age = "Senior I")))
        assertFalse(sztsMatches(couple, cat(discipline = "Standard")))
        assertFalse(sztsMatches(couple, cat(type = "SOLO")))
    }

    @Test
    fun `solo gender categories follow the person's gender`() {
        val solo = couple.copy(competitorType = "SOLO", gender = "WOMAN")
        assertTrue(sztsMatches(solo, cat(type = "SOLO", gender = "female")))
        assertFalse(sztsMatches(solo, cat(type = "SOLO", gender = "male")))
    }

    @Test
    fun `range runs months ahead with exclusive end`() {
        assertEquals("2026-12-14" to "2027-03-14", planRange(LocalDate(2026, 12, 14), 3))
    }

    // ---- service ----

    private class FakeClient(private val answer: (String, JsonObject?) -> String) : IGraphQlClient {
        val queries = mutableListOf<String>()
        override suspend fun post(query: String, variables: JsonObject?): JsonElement {
            queries += query
            return Json.parseToJsonElement(answer(query, variables))
        }
    }

    private fun suggestion(id: Int, federation: String, status: String, series: String = "General") = """
        {"status":"$status","competition":{"id":"$id","federation":"${federation.uppercase()}","startDate":"2027-01-16","checkInEnd":"09:30:00",
          "competitionType":"CUP","status":"PLANNED","category":{"name":"Adult Latin","series":"$series","discipline":"Latin"},
          "event":{"id":"7","name":"Cup","city":"Brno","location":"Hala","status":"PLANNED"}},
         "person":null,
         "couple":{"id":"3","name":"","man":{"id":"1","name":"Jan"},"woman":{"id":"2","name":"Eva"}}}
    """

    @Test
    fun `wdsf suggestions without a valid license are dropped but entries are kept`() = runTest {
        val client = FakeClient { q, vars ->
            when (q) {
                GraphQlOperations.PlanSuggestedEvents -> """{"data":{"federationEvents":{"nodes":[{"id":"7"}]}}}"""
                GraphQlOperations.PlanCompetitionSuggestions -> """{"data":{"competitionSuggestionsList":[
                    ${suggestion(1, "csts", "suggested")},
                    ${suggestion(2, "wdsf", "suggested")},
                    ${suggestion(3, "wdsf", "registered")}
                ]}}"""
                GraphQlOperations.PlanWdsfLicenses -> {
                    val status = if (vars.toString().contains("\"1\"")) "ACTIVE" else "EXPIRED"
                    """{"data":{"person":{"id":"x","federationPeople":{"nodes":[{"licenses":{"nodes":[
                        {"discipline":"LATIN","status":"$status","validUntil":null}]}}]}}}}"""
                }
                GraphQlOperations.PlanSztsProfile -> """{"data":{"person":{"id":"3","name":"Jan","gender":"MAN","federationCategoryProgresses":{"nodes":[]}}}}"""
                else -> error("unexpected query")
            }
        }
        val service = CompetitionPlanService(client, CacheService(), activePersonId = { "1" })

        val plan = service.getPlan(PlanTarget.Mine, "2027-01-01", "2027-04-01")

        assertEquals(listOf(1L, 3L), plan.map { it.competitionId })
        assertEquals("Jan – Eva", plan.first().competitorName)
        assertEquals("csts", plan.first().federation)
        assertEquals(PlanStatus.REGISTERED, plan.last().status)
    }

    @Test
    fun `mine plan is empty without an active person`() = runTest {
        val client = FakeClient { _, _ -> error("must not query") }
        val service = CompetitionPlanService(client, CacheService(), activePersonId = { null })

        assertEquals(emptyList(), service.getPlan(PlanTarget.Mine, "2027-01-01", "2027-04-01"))
    }
}
