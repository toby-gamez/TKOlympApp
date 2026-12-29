package com.tkolymp.tkolympapp.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.people.AttendedEvent
import com.tkolymp.shared.utils.formatFullCalendarDate
import com.tkolymp.shared.utils.formatTimes
import com.tkolymp.shared.utils.parseToLocal
import com.tkolymp.tkolympapp.ui.theme.AppTheme

/**
 * "Attended trainings" section of a person or couple profile: the first three trainings, ten more per
 * "show more" tap. Stateless apart from the visible count, which resets when [ownerKey] changes.
 */
@Composable
fun AttendedTrainingsSection(
    events: List<AttendedEvent>,
    ownerKey: String?,
    onOpenEvent: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** Title an unnamed lesson by its attendees; off on the couple screen, where that is the couple itself. */
    showAttendees: Boolean = false
) {
    var visibleCount by remember(ownerKey) { mutableStateOf(3) }
    val shown = events.take(visibleCount)
    Column(modifier) {
        SectionLabel(AppStrings.current.events.attendedTrainings, horizontalPadding = 0.dp)
        ScheduleCard {
            shown.forEachIndexed { i, ev ->
                if (i > 0) RowDivider()
                val dateText = parseToLocal(ev.since)?.date?.let { formatFullCalendarDate(it, AppStrings.currentLanguage.code, true) }
                val isLesson = ev.type.equals("lesson", ignoreCase = true)
                val attendees = ev.attendees?.takeIf { showAttendees }
                // Lessons are titled by their trainers, except ones the viewed person trained themselves.
                val trainerTitle = ev.trainer?.takeIf { isLesson && attendees == null }
                ScheduleRow(
                    time = formatTimes(ev.since, null),
                    mark = if (isLesson || ev.cohortColor == null) MaterialTheme.colorScheme.primary
                        else try { parseColorOrDefault(ev.cohortColor) } catch (_: Exception) { MaterialTheme.colorScheme.primary },
                    title = trainerTitle
                        ?: ev.name?.takeIf { it.isNotBlank() }
                        ?: attendees?.let { "${AppStrings.current.events.lessonWithPrefix}: $it" }
                        ?: "-",
                    subtitle = listOfNotNull(dateText, ev.trainer.takeIf { trainerTitle == null }, ev.place).joinToString(" · ").ifBlank { null },
                    tag = ScheduleTag.None,
                    onClick = { onOpenEvent(ev.eventId) }
                )
            }
            if (visibleCount < events.size) {
                RowDivider()
                Text(
                    AppStrings.current.events.showMoreTrainings,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().clickable { visibleCount += 10 }.padding(horizontal = 14.dp, vertical = 14.dp)
                )
            }
        }
    }
}

private val previewEvents = listOf(
    AttendedEvent("1", "Lekce standard", "LESSON", "2026-12-10T17:00:00Z", trainer = "Jan Novák", place = "Sál A"),
    AttendedEvent("2", "Skupinový trénink", "GROUP", "2026-12-08T18:00:00Z", cohortColor = "#3F51B5"),
    AttendedEvent("3", "Lekce latina", "LESSON", "2026-12-05T16:00:00Z", trainer = "Eva Malá"),
    AttendedEvent("4", "Lekce standard", "LESSON", "2026-12-01T17:00:00Z")
)

@Preview(name = "AttendedTrainingsSection — Light")
@Composable
private fun AttendedTrainingsSectionPreviewLight() {
    AppTheme(darkTheme = false) {
        AttendedTrainingsSection(previewEvents, "p", {}, Modifier.background(MaterialTheme.colorScheme.background).padding(12.dp))
    }
}

@Preview(name = "AttendedTrainingsSection — Dark")
@Composable
private fun AttendedTrainingsSectionPreviewDark() {
    AppTheme(darkTheme = true) {
        AttendedTrainingsSection(previewEvents, "p", {}, Modifier.background(MaterialTheme.colorScheme.background).padding(12.dp))
    }
}
