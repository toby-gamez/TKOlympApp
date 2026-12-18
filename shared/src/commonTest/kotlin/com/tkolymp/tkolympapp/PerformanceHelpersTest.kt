package com.tkolymp.tkolympapp

import com.tkolymp.shared.utils.safeInt
import com.tkolymp.shared.utils.safeLong
import com.tkolymp.shared.utils.systemTimeZone
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class PerformanceHelpersTest {

    @Test
    fun systemTimeZoneMatchesTheSystemDefault() {
        assertEquals(TimeZone.currentSystemDefault().id, systemTimeZone().id)
    }

    @Test
    fun systemTimeZoneIsCachedBetweenCalls() {
        assertSame(systemTimeZone(), systemTimeZone())
    }

    @Test
    fun safeLongAgreesWithKotlinxLongOrNull() {
        val cases = listOf(
            JsonPrimitive(42), JsonPrimitive("42"), JsonPrimitive(-7L), JsonPrimitive(Long.MAX_VALUE),
            JsonNull, JsonPrimitive("abc"), JsonPrimitive(""), JsonPrimitive(1.5), JsonPrimitive(true),
        )
        for (p in cases) assertEquals(p.longOrNull, p.safeLong, "for $p")
    }

    @Test
    fun safeIntAgreesWithKotlinxIntOrNull() {
        val cases = listOf(
            JsonPrimitive(42), JsonPrimitive("42"), JsonNull, JsonPrimitive("x"),
            JsonPrimitive(Int.MAX_VALUE.toLong() + 1), JsonPrimitive(Int.MIN_VALUE),
        )
        for (p in cases) assertEquals(p.intOrNull, p.safeInt, "for $p")
    }
}
