package com.tkolymp.tkolympapp

import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.competitivedata.CompetitiveDataService
import com.tkolymp.shared.competitivedata.FederationCompetitionResults
import com.tkolymp.shared.competitivedata.TeamRoster
import com.tkolymp.shared.network.IGraphQlClient
import com.tkolymp.shared.viewmodels.FederationEventDetailViewModel
import com.tkolymp.tkolympapp.fakes.FakeOfflineDataStorage
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class JsonClient(var response: String?) : IGraphQlClient {
    var requests = 0
    override suspend fun post(query: String, variables: JsonObject?): JsonElement {
        requests++
        return Json.parseToJsonElement(response ?: error("no network"))
    }
}

private fun person(role: String, first: String, last: String) =
    """{"role":"$role","person":{"canonicalName":"$first $last","lastName":"$last"}}"""

private fun roster(vararg people: String) =
    """{"data":{"federationCompetitor":{"id":"csts:1","components":{"nodes":[${people.joinToString(",")}]}}}}"""

class TeamRosterTest {
    private val storage = FakeOfflineDataStorage()
    private fun service(client: IGraphQlClient) = CompetitiveDataService(client, CacheService(), storage)

    private val full = roster(
        person("MEMBER", "Jan", "Novák"), person("SUBSTITUTE", "Eva", "Malá"), person("MEMBER", "Petr", "Dvořák"),
        """{"role":"MEMBER","person":null}"""
    )

    @Test fun splitsMembersAndSubstitutesSortedBySurname() = runTest {
        assertEquals(TeamRoster(listOf("Petr Dvořák", "Jan Novák"), listOf("Eva Malá")), service(JsonClient(full)).getTeamRoster("csts:1"))
    }

    @Test fun savedRosterSurvivesAnEmptyAnswerAndServesOffline() = runTest {
        val client = JsonClient(full)
        service(client).getTeamRoster("csts:1")
        client.response = roster()
        assertTrue(service(client).getTeamRoster("csts:1")!!.isEmpty)
        client.response = null
        assertEquals(listOf("Eva Malá"), service(client).getTeamRoster("csts:1")!!.substitutes)
    }

    @Test fun onlyTeamsOfferARoster() = runTest {
        fun entry(id: String, name: String, type: String, cancelled: Boolean = false) =
            """{"cancelled":$cancelled,"competitor":{"id":"$id","name":"$name","competitorType":"$type","peopleList":[]}}"""
        val client = JsonClient(
            """{"data":{"competition":{"id":"7","startDate":"2026-05-01","status":"PLANNED","entriesList":[
                ${entry("csts:2", "Tým B", "TEAM")},${entry("csts:1", "Pár A", "COUPLE")},${entry("csts:3", "Tým C", "TEAM", true)}],
                "resultsList":[{"ranking":1,"competitor":{"id":"csts:4","name":"Skupina","competitorType":"GROUP"}}]}}}"""
        )
        val r = service(client).getCompetitionResults(7)!!
        assertEquals(listOf("Pár A" to false, "Tým B" to true), r.entryRowsOrNames().map { it.name to it.hasRoster })
        assertTrue(r.results.single().hasRoster)
    }

    @Test fun olderSavedResultsStillListTheirEntries() {
        val old = Json.decodeFromString<FederationCompetitionResults>(
            """{"id":7,"startDate":"2026-05-01","competitionType":null,"status":"PLANNED","participants":null,"categoryName":null,
                "results":[],"entries":["A","B"],"clubEntries":["B"]}"""
        )
        assertEquals(listOf("A" to false, "B" to true), old.entryRowsOrNames().map { it.name to it.isClub })
        assertFalse(old.entryRowsOrNames().any { it.hasRoster })
    }

    @Test fun viewModelRetriesAFailedRosterAndLoadsItOnce() = runTest {
        val client = JsonClient(null)
        val vm = FederationEventDetailViewModel(service(client))
        vm.loadRoster("csts:1")
        assertEquals(setOf("csts:1"), vm.state.value.rostersFailed)

        client.response = full
        vm.loadRoster("csts:1")
        vm.loadRoster("csts:1")
        assertEquals(2, client.requests)
        assertTrue(vm.state.value.rostersFailed.isEmpty() && vm.state.value.loadingRosters.isEmpty())
        assertEquals(2, vm.state.value.rosters.getValue("csts:1").members.size)
    }
}
