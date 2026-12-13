package com.tkolymp.tkolympapp

import com.tkolymp.shared.event.parseDisciplines
import com.tkolymp.shared.management.EventDraft
import com.tkolymp.shared.management.ManagementGraphQl
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DisciplinesTest {
    @Test
    fun parsesDistinctNonBlankNames() {
        val el = JsonArray(listOf(JsonPrimitive("LATIN"), JsonNull, JsonPrimitive(" "), JsonPrimitive("LATIN"), JsonPrimitive("STANDARD")))
        assertEquals(listOf("LATIN", "STANDARD"), parseDisciplines(el))
        assertTrue(parseDisciplines(null).isEmpty())
        assertTrue(parseDisciplines(JsonNull).isEmpty())
    }

    @Test
    fun patchAlwaysCarriesDisciplinesCreateOnlyWhenSet() {
        val draft = EventDraft(name = "x", disciplines = listOf("LATIN"))
        assertEquals(JsonArray(listOf(JsonPrimitive("LATIN"))), ManagementGraphQl.eventPatch(draft)["disciplines"])
        assertEquals(JsonArray(emptyList()), ManagementGraphQl.eventPatch(EventDraft(name = "x"))["disciplines"])
        val create = ManagementGraphQl.saveEventsVariables(EventDraft(name = "x"))
        assertFalse(create.toString().contains("disciplines"))
    }
}
