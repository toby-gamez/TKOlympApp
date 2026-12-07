package com.tkolymp.shared.personalevents

import com.tkolymp.shared.notification.WeeklyRecurrence
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
enum class TrainingType { GENERAL, STT, LAT }

@Serializable
data class PersonalEvent(
    val id: String,
    val title: String,
    val description: String? = null,
    val startIso: String,
    val endIso: String,
    val type: TrainingType = TrainingType.GENERAL,
    // weekly recurrence: day of week (1=Monday .. 7=Sunday)
    val recurrenceDayOfWeek: Int? = null,
    // recurrence interval (optional) - ISO instants representing first/last allowed occurrence
    val recurrenceStartIso: String? = null,
    val recurrenceEndIso: String? = null,
    val location: String? = null,
    val colorHex: String? = null,
    val reminderMinutesBefore: List<Int> = emptyList()
)

/** The weekly series of this training, or null for a one-off. */
fun PersonalEvent.weeklyRecurrence(timeZone: TimeZone): WeeklyRecurrence? {
    val day = recurrenceDayOfWeek ?: return null
    fun parse(iso: String?) = iso?.let { runCatching { Instant.parse(it) }.getOrNull() }
    val first = parse(startIso) ?: return null
    return WeeklyRecurrence(day, first.toLocalDateTime(timeZone).time, parse(recurrenceStartIso), parse(recurrenceEndIso))
}
