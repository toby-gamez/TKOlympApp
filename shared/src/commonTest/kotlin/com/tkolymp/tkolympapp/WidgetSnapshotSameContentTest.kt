package com.tkolymp.tkolympapp

import com.tkolymp.shared.widget.WidgetSnapshotBuilder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WidgetSnapshotSameContentTest {

    private val base = WidgetSnapshotBuilder.loggedOut("#112233", "#445566")

    @Test
    fun `snapshots that differ only in generation time have the same content`() {
        assertTrue(WidgetSnapshotBuilder.sameContent(base, base.copy(generatedAtEpochMs = base.generatedAtEpochMs + 60_000)))
    }

    @Test
    fun `a changed section is different content`() {
        assertFalse(WidgetSnapshotBuilder.sameContent(base, base.copy(accentLight = "#000000")))
        assertFalse(WidgetSnapshotBuilder.sameContent(base, base.copy(loggedIn = true)))
    }

    @Test
    fun `a missing previous snapshot is never the same`() {
        assertFalse(WidgetSnapshotBuilder.sameContent(null, base))
    }

    @Test
    fun `a snapshot from before the widget buttons still decodes`() {
        val new = setOf("countdowns", "startCountdown", "stopCountdown", "previousTrainings", "nextTrainings")
        val full = Json.parseToJsonElement(WidgetSnapshotBuilder.encode(base)).jsonObject
        val old = JsonObject(full.filterKeys { it !in new } +
            ("strings" to JsonObject(full.getValue("strings").jsonObject.filterKeys { it !in new })))
        val decoded = assertNotNull(WidgetSnapshotBuilder.decode(old.toString()))
        assertTrue(decoded.countdowns.isEmpty())
    }
}
