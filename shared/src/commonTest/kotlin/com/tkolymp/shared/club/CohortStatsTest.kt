package com.tkolymp.shared.club

import com.tkolymp.shared.competitions.DanceClasses
import kotlin.test.Test
import kotlin.test.assertEquals

class CohortStatsTest {
    private fun m(id: String, birthYear: Int?, classes: DanceClasses? = null, trainer: Boolean = false) =
        CohortMember(id, id, trainer, null, birthYear, classes)

    @Test fun ageCategoryBoundaries() {
        assertEquals("D1", CohortStats.ageCategory(2020, 2026))
        assertEquals("D2", CohortStats.ageCategory(2016, 2026))
        assertEquals("MI", CohortStats.ageCategory(2010, 2026))
        assertEquals("U21", CohortStats.ageCategory(2007, 2026))
        assertEquals("Do", CohortStats.ageCategory(2005, 2026))
        assertEquals("S1", CohortStats.ageCategory(1991, 2026))
        assertEquals("S5", CohortStats.ageCategory(1950, 2026))
    }

    @Test fun trainersAreExcluded() {
        val stats = CohortStats.compute(listOf(m("t", 1980, trainer = true)), 2026)
        assertEquals(CohortStats.Empty, stats)
    }

    @Test fun gapsBetweenOccurringAgesShowAsZero() {
        val stats = CohortStats.compute(listOf(m("a", 2016), m("b", 2012), m("c", null)), 2026)
        assertEquals(listOf("?" to 1, "D2" to 1, "J1" to 0, "J2" to 1), stats.age.map { it.label to it.count })
    }

    @Test fun classesCountedPerDiscipline() {
        val stats = CohortStats.compute(
            listOf(m("a", 2012, DanceClasses("B", "C")), m("b", 2012, DanceClasses("D", null)), m("c", 2012)), 2026
        )
        assertEquals(listOf("?" to 1, "D" to 1, "C" to 0, "B" to 1), stats.standard.map { it.label to it.count })
        assertEquals(listOf("?" to 2, "C" to 1), stats.latin.map { it.label to it.count })
    }

    @Test fun fullAxesKeepEveryBucketForComparison() {
        val stats = CohortStats.compute(listOf(m("a", 2012, DanceClasses("B", "C"))), 2026, fullAxes = true)
        assertEquals(listOf("?", "D1", "D2", "J1", "J2", "MI", "U21", "Do", "S1", "S2", "S3", "S4", "S5"), stats.age.map { it.label })
        assertEquals(listOf("?", "H", "D", "C", "B", "A", "M"), stats.standard.map { it.label })
        assertEquals(1, stats.dancers)
    }
}
