package com.tkolymp.tkolympapp.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import com.tkolymp.tkolympapp.util.FadeVisibility
import com.tkolymp.tkolympapp.util.Motion
import com.tkolymp.tkolympapp.util.cozyContentSize
import com.tkolymp.tkolympapp.util.cozyPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import com.tkolymp.tkolympapp.ui.theme.isAppleStyle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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

/** Where a piece of a split card sits: the attendance list draws each event as one card built from lazy items. */
enum class CardSegment { Top, Middle, Bottom }

/**
 * Draws this item as one slice of a rounded, bordered surface card (the look of [surfaceCardColors] +
 * [cardLineBorder]), so header, person rows and footer of an event can be separate lazy items and still read as one
 * card. The rounded outline is drawn past the item's open edges and clipped, which leaves only the side lines there.
 */
@Composable
fun Modifier.cardSegment(segment: CardSegment, radius: Dp = 16.dp): Modifier {
    val fill = surfaceCardColors().containerColor
    val line = cardLineBorder()
    return drawBehind {
        val r = radius.toPx()
        val w = line.width.toPx()
        val top = if (segment == CardSegment.Top) 0f else -(r + w)
        val bottom = if (segment == CardSegment.Bottom) size.height else size.height + r + w
        clipRect {
            drawRoundRect(color = fill, topLeft = Offset(0f, top), size = Size(size.width, bottom - top), cornerRadius = CornerRadius(r))
            drawRoundRect(
                brush = line.brush,
                topLeft = Offset(w / 2, top + w / 2),
                size = Size(size.width - w, bottom - top - w),
                cornerRadius = CornerRadius(r - w / 2),
                style = Stroke(w)
            )
        }
    }
}

/**
 * Top of an event's card: name, time and place (opens the event), and the bulk action. Lessons mark everyone
 * attended straight away; other events say "rest attended" and [onMarkAttended] is expected to confirm first.
 */
@Composable
fun AttendanceEventHeader(
    event: PendingAttendanceEvent,
    onMarkAttended: () -> Unit,
    onOpenEvent: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = AppStrings.current.attendanceFill
    Row(
        modifier = modifier
            .fillMaxWidth()
            .cardSegment(CardSegment.Top)
            .cozyContentSize()
            .padding(top = Spacing.small, start = Spacing.default, end = Spacing.small),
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
        FadeVisibility(event.pendingCount > 0) {
            TextButton(onClick = onMarkAttended, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Filled.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    if (event.isLesson) s.markEventAttended else s.markRestAttended,
                    modifier = Modifier.padding(start = Spacing.xs)
                )
            }
        }
    }
}

/** "Show all (N)" / "Show less" inside a big event's card. */
@Composable
fun AttendanceShowAllRow(total: Int, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val actions = AppStrings.current.commonActions
    Row(
        modifier = modifier.fillMaxWidth().cardSegment(CardSegment.Middle).padding(horizontal = Spacing.small),
        horizontalArrangement = Arrangement.Center
    ) {
        TextButton(onClick = onToggle, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(if (expanded) actions.showLess else "${actions.showAll} ($total)")
        }
    }
}

/** Closes an event's card. */
@Composable
fun AttendanceEventFooter(modifier: Modifier = Modifier) {
    Spacer(modifier.fillMaxWidth().cardSegment(CardSegment.Bottom).height(Spacing.small))
}

/** From this width the name and the labelled chips fit on one line; narrower rows use icon toggles. */
private val PersonRowChipsMinWidth = 520.dp

/**
 * One person in an event's card, always one line: on phones the name plus two icon toggles (48 dp targets), on wide
 * screens the name plus the labelled chips. A 50-person group stays about two and a half phone screens long.
 */
@Composable
fun AttendancePersonRow(
    row: AttendanceRow,
    isSaving: Boolean,
    onSetStatus: (AttendanceStatus) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth().cardSegment(CardSegment.Middle).cozyContentSize()) {
        val wide = maxWidth >= PersonRowChipsMinWidth
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(start = Spacing.default, end = if (wide) Spacing.default else Spacing.xs),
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
            AnimatedVisibility(
                visible = isSaving,
                enter = fadeIn(tween(Motion.FadeMs)),
                exit = fadeOut(tween(Motion.FadeOutMs))
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            }
            if (wide) {
                AttendanceStatusChips(row.status, onSetStatus)
            } else {
                AttendanceStatusToggles(row, onSetStatus)
            }
        }
    }
}

/** The two icon toggles (present / absent) of one person, 48 dp targets each. */
@Composable
fun AttendanceStatusToggles(row: AttendanceRow, onSetStatus: (AttendanceStatus) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier) {
        AttendanceStatusToggle(
            selected = row.status == AttendanceStatus.ATTENDED,
            icon = Icons.Filled.Check,
            label = "${row.name}: ${AppStrings.current.attendanceFill.attended}",
            selectedFill = successColor(),
            onClick = { onSetStatus(AttendanceStatus.ATTENDED) }
        )
        AttendanceStatusToggle(
            selected = row.status == AttendanceStatus.NOT_EXCUSED,
            icon = Icons.Filled.Close,
            label = "${row.name}: ${AppStrings.current.stats.attendanceNotExcused}",
            selectedFill = if (isAppleStyle) BrandPrimary() else MaterialTheme.colorScheme.errorContainer,
            onClick = { onSetStatus(AttendanceStatus.NOT_EXCUSED) }
        )
    }
}

/** Icon-only status button: a 48 dp target around a small capsule, filled while selected. */
@Composable
private fun AttendanceStatusToggle(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    selectedFill: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val target = if (!selected) {
        if (isAppleStyle) appleFill() else MaterialTheme.colorScheme.surfaceVariant
    } else selectedFill
    val fill by animateColorAsState(target, tween(Motion.FadeMs), label = "attendanceFill")
    val tint = when {
        !selected -> MaterialTheme.colorScheme.onSurfaceVariant
        target.luminance() > 0.4f -> Color.Black
        else -> Color.White
    }
    Box(
        modifier = modifier
            .cozyPress()
            .size(48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.size(width = 40.dp, height = 32.dp).clip(CircleShape).background(fill),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun AttendanceStatusChips(
    status: AttendanceStatus,
    onSetStatus: (AttendanceStatus) -> Unit,
    chipModifier: Modifier = Modifier
) {
    FilterChip(
        selected = status == AttendanceStatus.ATTENDED,
        onClick = { onSetStatus(AttendanceStatus.ATTENDED) },
        label = { Text(AppStrings.current.attendanceFill.attended) },
        leadingIcon = { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) },
        modifier = chipModifier,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = successContainerColor(),
            selectedLabelColor = successColor(),
            selectedLeadingIconColor = successColor()
        ),
        appleSelectedColor = successColor()
    )
    FilterChip(
        selected = status == AttendanceStatus.NOT_EXCUSED,
        onClick = { onSetStatus(AttendanceStatus.NOT_EXCUSED) },
        label = { Text(AppStrings.current.stats.attendanceNotExcused) },
        leadingIcon = { Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp)) },
        modifier = chipModifier,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onErrorContainer
        )
    )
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

/** The pieces of one event's card as the attendance list stacks them. */
@Composable
private fun AttendanceEventPreview() {
    Column(Modifier.padding(Spacing.default)) {
        AttendanceEventHeader(previewEvent, onMarkAttended = {}, onOpenEvent = {})
        previewEvent.rows.forEach { AttendancePersonRow(it, isSaving = it.registrationId == "1", onSetStatus = {}) }
        AttendanceShowAllRow(total = 48, expanded = false, onToggle = {})
        AttendanceEventFooter()
    }
}

@Preview(name = "AttendanceEvent — Light")
@Composable
private fun AttendanceEventPreviewLight() {
    AppTheme(darkTheme = false) { AttendanceEventPreview() }
}

@Preview(name = "AttendanceEvent — Dark")
@Composable
private fun AttendanceEventPreviewDark() {
    AppTheme(darkTheme = true) { AttendanceEventPreview() }
}

@Preview(name = "AttendanceEvent — phone width, Light", widthDp = 360)
@Composable
private fun AttendanceEventNarrowPreviewLight() {
    AppTheme(darkTheme = false) { AttendanceEventPreview() }
}

@Preview(name = "AttendanceEvent — phone width, Dark", widthDp = 360)
@Composable
private fun AttendanceEventNarrowPreviewDark() {
    AppTheme(darkTheme = true) { AttendanceEventPreview() }
}
