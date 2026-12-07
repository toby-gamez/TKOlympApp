package com.tkolymp.tkolympapp

import com.tkolymp.shared.people.Cohort
import com.tkolymp.shared.people.CohortMembership
import com.tkolymp.shared.people.Person
import com.tkolymp.shared.people.ScoreboardEntry
import com.tkolymp.shared.viewmodels.LeaderboardGroup
import com.tkolymp.shared.viewmodels.LeaderboardLogic
import com.tkolymp.shared.viewmodels.LeaderboardScoreCategory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LeaderboardLogicTest {

    private fun person(id: String, vararg cohorts: Cohort) =
        Person(id, "F$id", "L$id", birthDate = null, cohortMembershipsList = cohorts.map { CohortMembership(it) })

    private fun entry(id: String, rank: Int, total: Double) =
        ScoreboardEntry(rank, id, "F$id", "L$id", total)

    private val hobby = Cohort("10", "Hobby", "#ff0000", true)
    private val pro = Cohort("20", "Pro", null, true)
    private val hidden = Cohort("30", "Hidden", null, false)

    @Test
    fun parseScoreboardJson_keepsBreakdownAndDropsPlaceholderValues() {
        val raw = """[{"ranking":-1,"personId":"","personFirstName":"A","personLastName":"B","totalScore":10.0,
            "lessonTotalScore":6.0,"groupTotalScore":3.0,"eventTotalScore":1.0,"manualTotalScore":0.0},
            {"ranking":2,"personId":"7","totalScore":5}]"""
        val list = LeaderboardLogic.parseScoreboardJson(raw)
        assertEquals(2, list.size)
        assertNull(list[0].ranking)
        assertNull(list[0].personId)
        assertEquals(6.0, list[0].lessonTotalScore)
        assertEquals(3.0, list[0].groupTotalScore)
        assertEquals(1.0, list[0].eventTotalScore)
        assertEquals(0.0, list[0].manualTotalScore)
        assertEquals(2, list[1].ranking)
        assertEquals(5.0, list[1].totalScore)
    }

    @Test
    fun parseScoreboardJson_invalidInputIsEmpty() {
        assertTrue(LeaderboardLogic.parseScoreboardJson(null).isEmpty())
        assertTrue(LeaderboardLogic.parseScoreboardJson("not json").isEmpty())
        assertTrue(LeaderboardLogic.parseScoreboardJson("{}").isEmpty())
    }

    @Test
    fun parsePeopleJson_readsCohorts() {
        val raw = """[{"id":"1","firstName":"A","lastName":"B","cohortMembershipsList":[
            {"cohort":{"id":"10","name":"Hobby","colorRgb":"#fff","isVisible":true},"since":"2024-01-01"}]},
            {"firstName":"no id"}]"""
        val people = LeaderboardLogic.parsePeopleJson(raw)
        assertEquals(1, people.size)
        val c = people[0].cohortMembershipsList.single().cohort!!
        assertEquals("10", c.id)
        assertEquals(true, c.isVisible)
    }

    @Test
    fun groupsFor_skipsHiddenCohortsAndDeduplicates() {
        val people = mapOf("1" to person("1", hobby, hidden), "2" to person("2", hobby, pro))
        val groups = LeaderboardLogic.groupsFor(listOf(entry("1", 1, 10.0), entry("2", 2, 5.0)), people)
        assertEquals(listOf(LeaderboardGroup("10", "Hobby", "#ff0000"), LeaderboardGroup("20", "Pro", null)), groups)
    }

    @Test
    fun filter_emptyOrFullSelectionShowsEveryone() {
        val people = mapOf("1" to person("1", hobby), "2" to person("2", pro))
        val rankings = listOf(entry("1", 1, 10.0), entry("2", 2, 5.0), entry("3", 3, 1.0))
        val groups = LeaderboardLogic.groupsFor(rankings, people)
        assertEquals(rankings, LeaderboardLogic.filter(rankings, people, emptySet(), groups))
        assertEquals(rankings, LeaderboardLogic.filter(rankings, people, setOf("10", "20"), groups))
        assertEquals(listOf(rankings[1]), LeaderboardLogic.filter(rankings, people, setOf("20"), groups))
    }

    @Test
    fun breakdown_sortsByPointsAndComputesShareOfTotal() {
        val e = ScoreboardEntry(1, "1", "A", "B", 100.0, lessonTotalScore = 20.0, groupTotalScore = 70.0, eventTotalScore = 0.0, manualTotalScore = 10.0)
        val parts = LeaderboardLogic.breakdown(e)
        assertEquals(listOf(LeaderboardScoreCategory.GROUP, LeaderboardScoreCategory.LESSON, LeaderboardScoreCategory.MANUAL), parts.map { it.category })
        assertEquals(0.7, parts[0].share, 1e-9)
        assertEquals(0.1, parts[2].share, 1e-9)
    }

    @Test
    fun groupsOf_keepsOnlyActiveVisibleCohorts() {
        fun cohort(id: String, visible: Boolean = true) = Cohort(id, "C$id", null, visible)
        val p = Person("1", "A", "B", birthDate = null, cohortMembershipsList = listOf(
            CohortMembership(cohort("current"), since = "2020-09-01T00:00:00+00:00"),
            CohortMembership(cohort("ended"), since = "2020-09-01", until = "2021-06-30"),
            CohortMembership(cohort("future"), since = "2999-09-01"),
            CohortMembership(cohort("hidden", visible = false), since = "2020-09-01"),
        ))
        assertEquals(listOf("current"), LeaderboardLogic.groupsOf(p).map { it.id })
    }

    @Test
    fun breakdown_includesCompetitionPoints() {
        val e = ScoreboardEntry(1, "1", "A", "B", 22.0, lessonTotalScore = 12.0, competitionTotalScore = 10.0)
        val parts = LeaderboardLogic.breakdown(e)
        assertEquals(listOf(LeaderboardScoreCategory.LESSON, LeaderboardScoreCategory.COMPETITION), parts.map { it.category })
        assertEquals(10.0, parts[1].points)
    }

    @Test
    fun breakdown_withoutTotalUsesSumOfParts() {
        val e = ScoreboardEntry(1, "1", "A", "B", null, lessonTotalScore = 3.0, groupTotalScore = 1.0)
        val parts = LeaderboardLogic.breakdown(e)
        assertEquals(0.75, parts[0].share, 1e-9)
        assertTrue(LeaderboardLogic.breakdown(ScoreboardEntry(1, "1", "A", "B", 0.0)).isEmpty())
    }

    @Test
    fun detail_fallsBackToPositionWhenRankingMissing() {
        val a = entry("1", 1, 10.0)
        val b = ScoreboardEntry(null, "2", "F2", "L2", 5.0)
        val people = mapOf("2" to person("2", pro, hidden))
        val d = LeaderboardLogic.detail(b, listOf(a, b), people)
        assertEquals(2, d.rank)
        assertEquals(2, d.totalPeople)
        assertEquals(listOf("20"), d.groups.map { it.id })
    }
}
