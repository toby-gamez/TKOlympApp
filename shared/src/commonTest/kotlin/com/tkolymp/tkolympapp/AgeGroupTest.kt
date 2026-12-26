package com.tkolymp.tkolympapp

import com.tkolymp.shared.people.upcomingAgeGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AgeGroupTest {
    @Test
    fun `next year's age group is returned only when it changes`() {
        assertEquals("Adult", upcomingAgeGroup("Youth", "Adult"))
        assertEquals("Adult", upcomingAgeGroup(null, "Adult"))
        assertNull(upcomingAgeGroup("Adult", "ADULT"))
        assertNull(upcomingAgeGroup("Adult", null))
        assertNull(upcomingAgeGroup("Adult", " "))
    }
}
