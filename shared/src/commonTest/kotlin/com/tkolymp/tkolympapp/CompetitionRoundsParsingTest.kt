package com.tkolymp.tkolympapp

import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.competitivedata.CompetitiveDataService
import com.tkolymp.shared.network.IGraphQlClient
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Trimmed from a real API answer: a mark (cross) round followed by a placement final, three judges. */
private val ROUNDS_JSON = """
{"data":{"competition":{"id":"1","roundsList":[
 {"roundLabel":"Finále","roundKey":"F","roundIndex":2,"scoringMethod":"SKATING_PLACES",
  "dancesList":[{"danceCode":"BA","danceOrder":2,"danceProgramDanceByDanceProgramIdAndDanceCode":{"danceByDanceCode":{"name":"Bachata"}}},
                {"danceCode":"SL","danceOrder":1,"danceProgramDanceByDanceProgramIdAndDanceCode":{"danceByDanceCode":{"name":"Salsa"}}}],
  "judgesList":[{"judgeIndex":2,"judgeLabel":"B","personJudgeId":"csts:20"},{"judgeIndex":1,"judgeLabel":"A","personJudgeId":"csts:10"}],
  "resultsList":[{"competitorId":"csts:2495","overallRanking":4,"overallRankingTo":4,"qualifiedNext":false,"overallScore":"13.000","danceResults":[4,5]}],
  "judgeScoresList":[
   {"danceCode":"SL","danceOrder":1,"judgePersonId":"20","competitorId":"2495","component":"PLACES","score":"3.000"},
   {"danceCode":"SL","danceOrder":1,"judgePersonId":"10","competitorId":"2495","component":"PLACES","score":"5.000"}]},
 {"roundLabel":"Semifinále","roundKey":"SF","roundIndex":1,"scoringMethod":"SKATING_MARKS",
  "dancesList":[{"danceCode":"SL","danceOrder":1}],
  "judgesList":[{"judgeIndex":1,"judgeLabel":"A","personJudgeId":"csts:10"}],
  "resultsList":[{"competitorId":"csts:2495","overallRanking":3,"overallRankingTo":3,"qualifiedNext":true,"overallScore":"17.000","danceResults":[6]}],
  "judgeScoresList":[{"danceCode":"SL","danceOrder":1,"judgePersonId":"10","competitorId":"2495","component":"MARK","score":"1.000"}]}
]}}}
"""

private class RoundsClient(private val body: String) : IGraphQlClient {
    override suspend fun post(query: String, variables: JsonObject?): JsonElement = Json.parseToJsonElement(body)
}

class CompetitionRoundsParsingTest {
    private fun service(body: String) = CompetitiveDataService(RoundsClient(body), CacheService(), null)

    @Test fun roundsAreOrderedAndMarksFollowJudgeLabels() = runTest {
        val rounds = service(ROUNDS_JSON).getCompetitionRounds(1)!!
        assertEquals(listOf("Semifinále", "Finále"), rounds.rounds.map { it.label })
        val (final, result) = rounds.forCompetitor("csts:2495").last()
        assertEquals(listOf("Salsa", "Bachata"), final.dances.map { it.name })
        // judge ids 10 and 20 are labelled A and B; marks come out A first although B was listed first
        assertEquals(listOf("A" to 5, "B" to 3), result.marks["SL"]!!.map { it.judgeLabel to it.value })
        assertEquals(listOf(4.0, 5.0), result.danceResults)
        assertEquals(4, result.overallRanking)
    }

    @Test fun crossRoundKeepsZeroOneMarks() = runTest {
        val (round, result) = service(ROUNDS_JSON).getCompetitionRounds(1)!!.forCompetitor("2495").first()
        assertEquals("SKATING_MARKS", round.method)
        assertEquals(listOf(1), result.marks["SL"]!!.map { it.value })
        assertEquals(true, result.qualifiedNext)
        assertEquals("SL", round.dances.single().name) // no dance name in the API -> falls back to the code
    }

    @Test fun unknownCompetitorHasNoRounds() = runTest {
        assertTrue(service(ROUNDS_JSON).getCompetitionRounds(1)!!.forCompetitor("999").isEmpty())
        assertTrue(service(ROUNDS_JSON).getCompetitionRounds(1)!!.forCompetitor(null).isEmpty())
    }

    @Test fun missingCompetitionIsNull() = runTest {
        assertNull(service("""{"data":{"competition":null}}""").getCompetitionRounds(1))
    }
}
