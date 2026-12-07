package com.tkolymp.tkolympapp

import com.tkolymp.shared.notification.WEEKLY_ONE_SHOT_LIMIT
import com.tkolymp.shared.notification.WeeklyPlan
import com.tkolymp.shared.notification.WeeklyRecurrence
import com.tkolymp.shared.notification.planWeekly
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Instant

class WeeklyRecurrenceTest {
    private val prague = TimeZone.of("Europe/Prague")
    private val utc = TimeZone.UTC

    // 2026-12-07 is a Monday.
    private val now = Instant.parse("2026-12-07T12:00:00Z")
    private val mondayEvening = WeeklyRecurrence(isoDayOfWeek = 1, time = LocalTime(18, 0))

    @Test
    fun firstDateIsTodayWhileTheReminderIsStillAhead() {
        assertEquals(Instant.parse("2026-12-07T18:00:00Z"), mondayEvening.upcoming(15, now, utc).first())
    }

    @Test
    fun movesToNextWeekOnceTheReminderTimeHasPassed() {
        val atReminder = Instant.parse("2026-12-07T17:45:00Z")
        assertEquals(Instant.parse("2026-12-14T18:00:00Z"), mondayEvening.upcoming(15, atReminder, utc).first())
    }

    @Test
    fun keepsWallClockTimeAcrossDaylightSaving() {
        val beforeChange = Instant.parse("2027-03-22T00:00:00Z")
        assertEquals(
            listOf(Instant.parse("2027-03-22T17:00:00Z"), Instant.parse("2027-03-29T16:00:00Z")),
            mondayEvening.upcoming(0, beforeChange, prague).take(2).toList()
        )
    }

    @Test
    fun staysWithinStartAndEnd() {
        val bounded = mondayEvening.copy(
            start = Instant.parse("2026-12-21T00:00:00Z"),
            end = Instant.parse("2027-01-04T00:00:00Z")
        )
        assertEquals(
            listOf(Instant.parse("2026-12-21T18:00:00Z"), Instant.parse("2026-12-28T18:00:00Z")),
            bounded.upcoming(15, now, utc).toList()
        )
    }

    @Test
    fun runningSeriesUsesOneRepeatingTrigger() {
        val plan = planWeekly(mondayEvening.copy(end = Instant.parse("2027-06-28T00:00:00Z")), 15, now, utc)
        assertEquals(WeeklyPlan.Repeating(Instant.parse("2026-12-07T18:00:00Z")), plan)
    }

    @Test
    fun endingSeriesIsScheduledDateByDate() {
        val plan = planWeekly(mondayEvening.copy(end = Instant.parse("2026-12-15T00:00:00Z")), 15, now, utc)
        assertEquals(2, assertIs<WeeklyPlan.OneShots>(plan).occurrences.size)
    }

    @Test
    fun seriesStartingLaterDoesNotRepeatYet() {
        val plan = planWeekly(mondayEvening.copy(start = Instant.parse("2027-01-01T00:00:00Z")), 15, now, utc)
        val occurrences = assertIs<WeeklyPlan.OneShots>(plan).occurrences
        assertEquals(WEEKLY_ONE_SHOT_LIMIT, occurrences.size)
        assertEquals(Instant.parse("2027-01-04T18:00:00Z"), occurrences.first())
    }

    @Test
    fun finishedSeriesSchedulesNothing() {
        val plan = planWeekly(mondayEvening.copy(end = Instant.parse("2026-12-01T00:00:00Z")), 15, now, utc)
        assertEquals(WeeklyPlan.OneShots(emptyList()), plan)
    }
}
