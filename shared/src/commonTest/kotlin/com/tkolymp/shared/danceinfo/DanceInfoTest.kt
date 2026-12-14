package com.tkolymp.shared.danceinfo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DanceInfoTest {
    private fun cat(id: AgeCategoryId) = DanceInfo.ageCategories.first { it.id == id }

    @Test fun under8() {
        val c = cat(AgeCategoryId.UNDER_8)
        assertEquals("<8", c.older.label)
        assertEquals(BirthYears(2019, null), c.older.birthYears(2026))
    }

    @Test fun childrenII() {
        val c = cat(AgeCategoryId.CHILDREN_II)
        assertEquals("10–11", c.older.label)
        assertEquals(listOf(2015, 2016), c.older.birthYears(2026).list)
        assertEquals("<12", c.younger.label)
    }

    @Test fun under21() {
        assertEquals(listOf(2006, 2007, 2008, 2009, 2010), cat(AgeCategoryId.UNDER_21).older.birthYears(2026).list)
    }

    @Test fun adultsAndSeniors() {
        val adults = cat(AgeCategoryId.ADULTS)
        assertEquals("19+", adults.older.label)
        assertEquals(BirthYears(null, 2007), adults.older.birthYears(2026))
        assertEquals("<35", adults.younger.label)
        assertEquals(BirthYears(1992, null), adults.younger.birthYears(2026))
        assertEquals(BirthYears(null, 1956), cat(AgeCategoryId.SENIORS_V).older.birthYears(2026))
        assertNull(cat(AgeCategoryId.SENIORS_I).older.birthYears(2026).list)
    }

    @Test fun yearsShiftWithCompetitionYear() {
        assertEquals(listOf(2016, 2017), cat(AgeCategoryId.CHILDREN_II).older.birthYears(2027).list)
    }
}
