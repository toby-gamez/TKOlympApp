package com.tkolymp.tkolympapp

import com.tkolymp.shared.widget.WidgetSnapshotBuilder
import kotlin.test.Test
import kotlin.test.assertFalse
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
}
