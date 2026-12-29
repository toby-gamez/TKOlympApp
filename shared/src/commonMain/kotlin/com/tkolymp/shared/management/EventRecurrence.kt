package com.tkolymp.shared.management

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant

/** How often a newly created event repeats; [weeks] is the gap between two dates. */
enum class EventRepeat(val weeks: Int) { NONE(0), WEEKLY(1), BIWEEKLY(2) }

/** One date of a (repeated) event. */
data class EventOccurrence(val date: LocalDate, val sinceIso: String, val untilIso: String)

/**
 * The server knows no "every week" rule: a series is a plain list of events, so their dates are worked out here.
 */
object EventRecurrence {
    /** Latest end of a repetition starting on [start]; keeps one save at 53 events at most. */
    fun latestUntil(start: LocalDate): LocalDate = start.plus(1, DateTimeUnit.YEAR)

    /** Offered when repetition is switched on. */
    fun defaultUntil(start: LocalDate): LocalDate = start.plus(3, DateTimeUnit.MONTH)

    /** All dates from [start] to [until] inclusive. Local times stay the same across a daylight saving change. */
    fun occurrences(start: LocalDateTime, end: LocalDateTime, repeat: EventRepeat, until: LocalDate, timeZone: TimeZone): List<EventOccurrence> {
        if (repeat == EventRepeat.NONE) return emptyList()
        val last = minOf(until, latestUntil(start.date))
        val lengthDays = start.date.daysUntil(end.date)
        return generateSequence(start.date) { it.plus(repeat.weeks, DateTimeUnit.WEEK) }
            .takeWhile { it <= last }
            .map { day ->
                EventOccurrence(
                    date = day,
                    sinceIso = LocalDateTime(day, start.time).toInstant(timeZone).toString(),
                    untilIso = LocalDateTime(day.plus(lengthDays, DateTimeUnit.DAY), end.time).toInstant(timeZone).toString(),
                )
            }
            .toList()
    }
}
