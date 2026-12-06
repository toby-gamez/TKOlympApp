package com.tkolymp.tkolympapp

import com.tkolymp.shared.calendar.groupByTrainer
import com.tkolymp.shared.calendar.isTrainerLesson
import com.tkolymp.shared.event.Event
import com.tkolymp.shared.event.EventInstance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TrainerScheduleTest {
    private fun inst(id: Long, since: String, until: String, type: String, trainer: String?, place: String? = null) =
        EventInstance(id, false, since, until, event = Event(id, "E$id", type = type, locationText = place, eventTrainersList = listOfNotNull(trainer)))

    @Test
    fun lessonsWithoutTrainerGoWithOtherEvents() {
        assertTrue(isTrainerLesson(inst(1, "2026-06-15T10:00:00", "2026-06-15T10:45:00", "LESSON", "Jana")))
        assertFalse(isTrainerLesson(inst(2, "2026-06-15T10:00:00", "2026-06-15T10:45:00", "lesson", " ")))
        assertFalse(isTrainerLesson(inst(3, "2026-06-15T10:00:00", "2026-06-15T10:45:00", "group", "Jana")))
    }

    @Test
    fun groupsByTrainerWithPlaceAndFullSpan() {
        val day = listOf(
            // Not in time order: the span must still be earliest start .. latest end.
            inst(1, "2026-06-15T17:00:00", "2026-06-15T17:45:00", "lesson", "Jana"),
            inst(2, "2026-06-15T15:00:00", "2026-06-15T18:30:00", "lesson", "Jana", place = "Sál A"),
            inst(3, "2026-06-15T09:00:00", "2026-06-15T09:45:00", "lesson", null),
            inst(4, "2026-06-15T12:00:00", "2026-06-15T13:00:00", "group", "Petr")
        )
        val schedule = groupByTrainer(day)
        assertEquals(listOf(3L, 4L), schedule.others.map { it.id })
        val jana = schedule.trainers.single()
        assertEquals("Jana", jana.trainer)
        assertEquals(listOf(1L, 2L), jana.instances.map { it.id })
        assertEquals("Sál A", jana.place)
        assertEquals("2026-06-15T15:00:00", jana.firstSince)
        assertEquals("2026-06-15T18:30:00", jana.lastUntil)
    }
}
