package com.tkolymp.tkolympapp

import com.tkolymp.shared.event.Event
import com.tkolymp.shared.event.EventInstance
import com.tkolymp.shared.notification.LiveTraining
import com.tkolymp.shared.widget.WidgetSnapshotBuilder
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class LiveTrainingTest {
    private val now = Instant.parse("2026-03-02T12:00:00Z")

    private fun instance(id: Long, since: String, until: String, type: String = "lesson", cancelled: Boolean = false) =
        EventInstance(id, cancelled, since, until, null, Event(id = id, name = "T$id", type = type))

    private fun training() = LiveTraining.merge(
        emptyList(), listOf(instance(1, "2026-03-02T15:00:00Z", "2026-03-02T15:45:00Z")), now
    ).single()

    private fun ms(iso: String) = Instant.parse(iso).toEpochMilliseconds()

    @Test
    fun keepsOnlyUpcomingTrainings() {
        val result = LiveTraining.merge(
            emptyList(),
            listOf(
                instance(1, "2026-03-02T15:00:00Z", "2026-03-02T16:00:00Z"),
                instance(2, "2026-03-02T09:00:00Z", "2026-03-02T10:00:00Z"),
                instance(3, "2026-03-03T09:00:00Z", "2026-03-03T10:00:00Z", cancelled = true),
                instance(4, "2026-03-03T09:00:00Z", "2026-03-05T10:00:00Z", type = "CAMP"),
                instance(5, "2026-04-03T09:00:00Z", "2026-04-03T10:00:00Z"),
                instance(6, "2026-03-02T11:30:00Z", "2026-03-02T12:30:00Z", type = "group")
            ),
            now
        )
        assertEquals(listOf(1L), result.map { it.instanceId })
    }

    @Test
    fun narrowFetchKeepsTrainingsOutsideItsRange() {
        val stored = LiveTraining.merge(
            emptyList(),
            listOf(
                instance(1, "2026-03-03T15:00:00Z", "2026-03-03T16:00:00Z"),
                instance(2, "2026-03-05T15:00:00Z", "2026-03-05T16:00:00Z")
            ),
            now
        )
        val cancelled = instance(1, "2026-03-03T15:00:00Z", "2026-03-03T16:00:00Z", cancelled = true)
        assertEquals(listOf(2L), LiveTraining.merge(stored, listOf(cancelled), now).map { it.instanceId })
        assertEquals(stored, LiveTraining.merge(stored, emptyList(), now))
    }

    @Test
    fun updatesFromShowTimeUntilTheStart() {
        val t = training()
        assertEquals(ms("2026-03-02T14:55:00Z"), t.nextUpdateEpochMs(now.toEpochMilliseconds()))
        assertEquals(ms("2026-03-02T14:55:15Z"), t.nextUpdateEpochMs(ms("2026-03-02T14:55:00Z")))
        assertEquals(t.startEpochMs, t.nextUpdateEpochMs(ms("2026-03-02T14:59:45Z")))
        assertNull(t.nextUpdateEpochMs(t.startEpochMs))
    }

    @Test
    fun progressFillsDuringTheCountdown() {
        val t = training()
        assertEquals(0, t.progressPercent(ms("2026-03-02T14:55:00Z")))
        assertEquals(60, t.progressPercent(ms("2026-03-02T14:58:00Z")))
        assertEquals(100, t.progressPercent(t.startEpochMs))
    }

    @Test
    fun widgetCountdownsAreTheSoonestUpcomingTrainings() {
        val instances = listOf(
            instance(3, "2026-03-04T09:00:00Z", "2026-03-04T10:00:00Z", type = "group"),
            instance(1, "2026-03-02T15:00:00Z", "2026-03-02T15:45:00Z"),
            instance(2, "2026-03-03T09:00:00Z", "2026-03-05T10:00:00Z", type = "CAMP"),
            instance(4, "2026-03-02T09:00:00Z", "2026-03-02T10:00:00Z")
        )
        val result = WidgetSnapshotBuilder.countdowns(instances, now)
        assertEquals(listOf(1L, 3L), result.map { it.instanceId })
        assertEquals(ms("2026-03-02T15:00:00Z"), result.first().startEpochMs)
        assertEquals(listOf(1L), WidgetSnapshotBuilder.countdowns(instances, now, limit = 1).map { it.instanceId })
    }

    @Test
    fun startsAtLabelUsesTheGivenZone() {
        assertTrue("15:00" in training().startsAtLabel(TimeZone.UTC))
    }
}
