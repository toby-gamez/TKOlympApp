package com.tkolymp.tkolympapp.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.tkolymp.shared.attendance.AttendanceRow
import com.tkolymp.shared.attendance.AttendanceStatus
import com.tkolymp.shared.attendance.PendingAttendanceEvent
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.utils.formatTimes
import com.tkolymp.tkolympapp.ui.theme.AppTheme
import com.tkolymp.tkolympapp.ui.theme.Spacing

/**
 * Big, hard-to-ignore overview card for trainers: how many of their past events still lack attendance.
 * Tapping it opens the attendance screen.
 */
@Composable
fun AttendancePendingBanner(
    pendingEvents: Int,
    pendingPeople: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = AppStrings.current.attendanceFill
    val description = "$pendingEvents ${s.bannerTitle}"
    Card(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .pressClickable(0.98f, onClick)
            .semantics(mergeDescendants = true) { contentDescription = description },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.large, vertical = Spacing.default),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.default)
        ) {
            Text(
                pendingEvents.toString(),
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.error
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    s.bannerTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    s.bannerSubtitle.replace("{n}", pendingPeople.toString()),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

/** One event on the attendance screen: header with time and "all attended", then one row per person. */
@Composable
fun AttendanceEventCard(
    event: PendingAttendanceEvent,
    saving: Set<String>,
    onSetStatus: (registrationId: String, status: AttendanceStatus) -> Unit,
    onAllAttended: () -> Unit,
    onOpenEvent: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = AppStrings.current.attendanceFill
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = surfaceCardColors(),
        border = cardLineBorder()
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.small)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = Spacing.default, end = Spacing.small),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).pressClickable(0.99f, onOpenEvent),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        event.name.ifBlank { s.untitledEvent },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        listOfNotNull(formatTimes(event.since, event.until).ifBlank { null }, event.location).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (event.isLesson && event.pendingCount > 0) {
                    TextButton(onClick = onAllAttended, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Filled.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(s.markEventAttended, modifier = Modifier.padding(start = Spacing.xs))
                    }
                }
            }
            event.rows.forEach { row ->
                AttendancePersonRow(
                    row = row,
                    isSaving = row.registrationId in saving,
                    onSetStatus = { onSetStatus(row.registrationId, it) }
                )
            }
        }
    }
}

@Composable
private fun AttendancePersonRow(
    row: AttendanceRow,
    isSaving: Boolean,
    onSetStatus: (AttendanceStatus) -> Unit,
    modifier: Modifier = Modifier
) {
    val stats = AppStrings.current.stats
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = Spacing.default),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.small)
    ) {
        Text(
            row.name,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (row.status == AttendanceStatus.UNKNOWN) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (isSaving) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        FilterChip(
            selected = row.status == AttendanceStatus.ATTENDED,
            onClick = { onSetStatus(AttendanceStatus.ATTENDED) },
            label = { Text(stats.attendanceAttended) },
            leadingIcon = { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        )
        FilterChip(
            selected = row.status == AttendanceStatus.NOT_EXCUSED,
            onClick = { onSetStatus(AttendanceStatus.NOT_EXCUSED) },
            label = { Text(stats.attendanceNotExcused) },
            leadingIcon = { Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp)) },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer,
                selectedLeadingIconColor = MaterialTheme.colorScheme.onErrorContainer
            )
        )
    }
}

private val previewEvent = PendingAttendanceEvent(
    id = 1, name = "", type = "LESSON", since = "2026-12-01T16:00:00Z", until = "2026-12-01T16:45:00Z", location = "Sál 1",
    rows = listOf(
        AttendanceRow("1", "Adam Novák", AttendanceStatus.UNKNOWN),
        AttendanceRow("2", "Eva Nováková", AttendanceStatus.ATTENDED),
        AttendanceRow("3", "Jan Dvořák", AttendanceStatus.NOT_EXCUSED),
    )
)

@Preview(name = "AttendancePendingBanner — Light")
@Composable
private fun AttendancePendingBannerPreviewLight() {
    AppTheme(darkTheme = false) { AttendancePendingBanner(pendingEvents = 126, pendingPeople = 311, onClick = {}) }
}

@Preview(name = "AttendancePendingBanner — Dark")
@Composable
private fun AttendancePendingBannerPreviewDark() {
    AppTheme(darkTheme = true) { AttendancePendingBanner(pendingEvents = 126, pendingPeople = 311, onClick = {}) }
}

@Preview(name = "AttendanceEventCard — Light")
@Composable
private fun AttendanceEventCardPreviewLight() {
    AppTheme(darkTheme = false) { AttendanceEventCard(previewEvent, setOf("1"), { _, _ -> }, {}, {}) }
}

@Preview(name = "AttendanceEventCard — Dark")
@Composable
private fun AttendanceEventCardPreviewDark() {
    AppTheme(darkTheme = true) { AttendanceEventCard(previewEvent, emptySet(), { _, _ -> }, {}, {}) }
}
