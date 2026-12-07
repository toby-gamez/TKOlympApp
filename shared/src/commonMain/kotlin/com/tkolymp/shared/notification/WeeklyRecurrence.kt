package com.tkolymp.shared.notification

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * A weekly series at a fixed local wall-clock time. [start] and [end] bound the occurrence
 * instants (inclusive), matching how the calendar expands personal trainings.
 */
data class WeeklyRecurrence(
    val isoDayOfWeek: Int,
    val time: LocalTime,
    val start: Instant? = null,
    val end: Instant? = null
) {
    /** Occurrences whose reminder (occurrence - [minutesBefore]) is still in the future. */
    fun upcoming(minutesBefore: Int, now: Instant, timeZone: TimeZone): Sequence<Instant> {
        if (isoDayOfWeek !in 1..7) return emptySequence()
        val earliest = now + minutesBefore.minutes
        val from = maxOf(earliest, start ?: earliest).toLocalDateTime(timeZone).date
        val firstDate = from.plus((isoDayOfWeek - from.dayOfWeek.isoDayNumber + 7) % 7, DateTimeUnit.DAY)
        // Step by calendar weeks, not 168 hours, so the wall-clock time survives DST changes.
        return generateSequence(firstDate) { it.plus(1, DateTimeUnit.WEEK) }
            .map { LocalDateTime(it, time).toInstant(timeZone) }
            .dropWhile { it <= earliest || (start != null && it < start) }
            .takeWhile { end == null || it <= end }
    }
}

/** How a weekly series is handed to a platform whose repeating trigger has no start or end date. */
sealed interface WeeklyPlan {
    /** One repeating trigger, first firing for [firstOccurrence]. */
    data class Repeating(val firstOccurrence: Instant) : WeeklyPlan

    /** Individual notifications; empty when the series is over. */
    data class OneShots(val occurrences: List<Instant>) : WeeklyPlan
}

/** Near the start or end of a series, at most this many notifications are scheduled one by one. */
const val WEEKLY_ONE_SHOT_LIMIT = 4

/**
 * Repeating while the series is running and has more than [WEEKLY_ONE_SHOT_LIMIT] dates left.
 * Otherwise one-shots, so nothing fires before the start or after the end. The app re-plans
 * every time it comes to the foreground.
 */
fun planWeekly(recurrence: WeeklyRecurrence, minutesBefore: Int, now: Instant, timeZone: TimeZone): WeeklyPlan {
    val next = recurrence.upcoming(minutesBefore, now, timeZone).take(WEEKLY_ONE_SHOT_LIMIT + 1).toList()
    val unbounded = recurrence.copy(start = null, end = null).upcoming(minutesBefore, now, timeZone).first()
    return if (next.size > WEEKLY_ONE_SHOT_LIMIT && next.first() == unbounded) {
        WeeklyPlan.Repeating(next.first())
    } else {
        WeeklyPlan.OneShots(next.take(WEEKLY_ONE_SHOT_LIMIT))
    }
}
