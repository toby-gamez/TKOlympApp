package com.tkolymp.tkolympapp.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.tkolymp.tkolympapp.components.platform.PlatformSwitch
import com.tkolymp.tkolympapp.ui.theme.AppTheme
import com.tkolymp.tkolympapp.ui.theme.Spacing
import com.tkolymp.tkolympapp.ui.theme.isAppleStyle

/*
 * Settings-style grouped lists in the app's own (prototype) language, the same pieces ProfileScreen uses:
 * [SectionLabel] header, one [ScheduleCard] per section, [RowDivider] between rows, 14/12dp row padding,
 * 36dp rounded icon box. Same look on both platforms; only the controls inside are native
 * (PlatformSwitch, SF Symbol chevron on iOS).
 */

/** Collects the rows of one [GroupedSection]; each [item] is one row. */
class GroupedSectionScope internal constructor() {
    internal val rows = mutableListOf<@Composable () -> Unit>()

    fun item(content: @Composable () -> Unit) {
        rows += content
    }
}

/**
 * One section: optional [header] ([SectionLabel]) above, rows built in [content] inside a single
 * [ScheduleCard], optional muted [footer] below.
 */
@Composable
fun GroupedSection(
    modifier: Modifier = Modifier,
    header: String? = null,
    footer: String? = null,
    content: GroupedSectionScope.() -> Unit,
) {
    val rows = GroupedSectionScope().apply(content).rows
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.default)) {
        if (header != null) SectionLabel(header, horizontalPadding = 0.dp)
        ScheduleCard {
            rows.forEachIndexed { i, row ->
                if (i > 0) RowDivider()
                row()
            }
        }
        if (footer != null) {
            Text(
                text = footer,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 6.dp)
            )
        }
    }
}

/**
 * Standard row: icon box, title (+ optional subtitle), optional trailing [value] and a chevron when
 * [onClick] navigates. [below] adds content under the title line (e.g. a segmented control).
 * [titleColor] lets an action row read as a tinted text button. [leading] replaces the icon box with
 * custom content of the same 36dp footprint (e.g. a flag emoji).
 */
@Composable
fun GroupedRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String? = null,
    value: String? = null,
    titleColor: Color = Color.Unspecified,
    showChevron: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val clickModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    GroupedRowFrame(modifier.then(clickModifier), icon, title, subtitle, value, titleColor, below, leading) {
        when {
            trailing != null -> trailing()
            onClick != null && showChevron -> GroupedChevron()
        }
    }
}

/** Row with a trailing switch; the whole row toggles (one accessible switch node). */
@Composable
fun GroupedSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String? = null,
) {
    GroupedRowFrame(
        modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        icon, title, subtitle, null, Color.Unspecified, null,
    ) {
        PlatformSwitch(checked = checked, onCheckedChange = null)
    }
}

/**
 * Multi-select row: checkmark on the right while [checked] (UIKit `.checkmark` accessory, Settings-style
 * pick lists), the whole row toggles. Replaces leading checkboxes in grouped lists.
 */
@Composable
fun GroupedCheckRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String? = null,
    /** Draws a circle that fills when checked, for a lone choice that must look tappable while unchecked. */
    showUnchecked: Boolean = false,
) {
    GroupedRowFrame(
        modifier.toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange),
        icon, title, subtitle, null, Color.Unspecified, null,
    ) {
        if (showUnchecked) {
            Icon(
                imageVector = if (checked) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (checked) accentColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
        } else if (checked) GroupedCheckmark()
    }
}

/** Single-choice row: checkmark on the selected option of a group (replaces radio buttons). */
@Composable
fun GroupedChoiceRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String? = null,
) {
    GroupedRowFrame(
        modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        icon, title, subtitle, null, Color.Unspecified, null,
    ) {
        if (selected) GroupedCheckmark()
    }
}

@Composable
private fun GroupedRowFrame(
    modifier: Modifier,
    icon: ImageVector?,
    title: String,
    subtitle: String?,
    value: String?,
    titleColor: Color,
    below: (@Composable () -> Unit)?,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            when {
                leading != null -> Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { leading() }
                icon != null -> GroupedIconBox(icon)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = if (titleColor != Color.Unspecified) titleColor else MaterialTheme.colorScheme.onSurface,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (value != null) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            trailing()
        }
        if (below != null) {
            Spacer(Modifier.height(10.dp))
            below()
        }
    }
}

/** 36dp rounded box with the accent-tinted glyph (same size/shape as ProfileScreen's group swatch). */
@Composable
private fun GroupedIconBox(icon: ImageVector) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.tertiaryContainer)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = accentColor(), modifier = Modifier.size(20.dp))
    }
}

/** Selected-option checkmark for single-choice lists (UIKit `.checkmark` accessory). */
@Composable
fun GroupedCheckmark(contentDescription: String? = null) {
    Icon(
        imageVector = Icons.Default.Check,
        contentDescription = contentDescription,
        tint = accentColor(),
        modifier = Modifier.size(if (isAppleStyle) 18.dp else 22.dp)
    )
}

/** Disclosure indicator; on iOS a smaller, lighter SF chevron like a UIKit disclosure. */
@Composable
fun GroupedChevron() {
    Icon(
        imageVector = Icons.Default.ChevronRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isAppleStyle) 0.6f else 1f),
        modifier = Modifier.size(if (isAppleStyle) 14.dp else 24.dp)
    )
}

@Composable
private fun GroupedSectionSample() {
    Column(Modifier.background(MaterialTheme.colorScheme.background).padding(bottom = Spacing.default)) {
        GroupedSection(header = "Soukromí", footer = "Technické záznamy o chybách se odesílají vývojáři.") {
            item { GroupedSwitchRow(title = "Odesílat hlášení o chybách", checked = true, onCheckedChange = {}, icon = Icons.Filled.BugReport) }
            item { GroupedRow(title = "O aplikaci", icon = Icons.Filled.Info, value = "3.0", onClick = {}) }
        }
    }
}

@Preview(name = "GroupedSection — Light")
@Composable
private fun GroupedSectionPreviewLight() {
    AppTheme(darkTheme = false) { GroupedSectionSample() }
}

@Preview(name = "GroupedSection — Dark")
@Composable
private fun GroupedSectionPreviewDark() {
    AppTheme(darkTheme = true) { GroupedSectionSample() }
}
