package com.tkolymp.tkolympapp.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CardElevation
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.MenuItemColors
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SegmentedButtonColors
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.PopupProperties
import com.tkolymp.tkolympapp.ui.theme.isAppleStyle
import androidx.compose.material3.AlertDialog as M3AlertDialog
import androidx.compose.material3.Card as M3Card
import androidx.compose.material3.DropdownMenu as M3DropdownMenu
import androidx.compose.material3.DropdownMenuItem as M3DropdownMenuItem
import androidx.compose.material3.ListItem as M3ListItem
import androidx.compose.material3.SegmentedButton as M3SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow as M3SingleChoiceSegmentedButtonRow

/*
 * More drop-in replacements (see PlatformMaterial.kt): containers and pop-ups. Same names and
 * parameters as material3; Android forwards untouched, iOS draws the UIKit counterpart.
 */

private fun isDark(background: Color) = background.luminance() < 0.5f

// ---------------------------------------------------------------- Card

/**
 * iOS: flat (no elevation, no tonal tint). Cards left on Material's default colours get the app's
 * own card look (surface fill + hairline border, as ScheduleCard); explicit colours are kept.
 */
@Composable
private fun appleCardStyle(colors: CardColors, border: BorderStroke?): Pair<CardColors, BorderStroke?> {
    val isDefault = colors == CardDefaults.cardColors()
    return if (isDefault) surfaceCardColors() to (border ?: cardLineBorder()) else colors to border
}

@Composable
fun Card(
    modifier: Modifier = Modifier,
    shape: Shape = CardDefaults.shape,
    colors: CardColors = CardDefaults.cardColors(),
    elevation: CardElevation = CardDefaults.cardElevation(),
    border: BorderStroke? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    if (!isAppleStyle) {
        M3Card(modifier = modifier, shape = shape, colors = colors, elevation = elevation, border = border, content = content)
        return
    }
    val (c, b) = appleCardStyle(colors, border)
    M3Card(modifier = modifier, shape = shape, colors = c, elevation = CardDefaults.cardElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp, 0.dp), border = b, content = content)
}

@Composable
fun Card(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CardDefaults.shape,
    colors: CardColors = CardDefaults.cardColors(),
    elevation: CardElevation = CardDefaults.cardElevation(),
    border: BorderStroke? = null,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    if (!isAppleStyle) {
        M3Card(onClick = onClick, modifier = modifier, enabled = enabled, shape = shape, colors = colors, elevation = elevation, border = border, interactionSource = interactionSource, content = content)
        return
    }
    val (c, b) = appleCardStyle(colors, border)
    M3Card(onClick = onClick, modifier = modifier, enabled = enabled, shape = shape, colors = c, elevation = CardDefaults.cardElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp, 0.dp), border = b, interactionSource = interactionSource, content = content)
}

// ---------------------------------------------------------------- AlertDialog

/** Which action slot of an iOS alert a button sits in; null everywhere else. */
internal enum class AlertActionRole { Cancel, Preferred }

/** Set by [AlertDialog] around its button slots so the app's buttons draw as UIAlertController actions. */
internal val LocalAlertActionRole = androidx.compose.runtime.staticCompositionLocalOf<AlertActionRole?> { null }

/** UIKit alert background (the opaque fallback of its blur material). */
@Composable
private fun appleAlertBackground(): Color =
    if (isDark(MaterialTheme.colorScheme.background)) Color(0xFF2C2C2E) else Color(0xFFF2F2F7)

/**
 * Dialog with composable slots. iOS: UIAlertController's layout — 14 pt corners, centred bold title
 * and footnote message, buttons side by side under a hairline (stacked when there is only one).
 * Plain title/message alerts should use PlatformAlertDialog, which shows the real UIAlertController.
 */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    properties: DialogProperties = DialogProperties()
) {
    if (!isAppleStyle) {
        M3AlertDialog(onDismissRequest = onDismissRequest, confirmButton = confirmButton, modifier = modifier, dismissButton = dismissButton, icon = icon, title = title, text = text, properties = properties)
        return
    }
    val separator = appleSeparator()
    Dialog(onDismissRequest = onDismissRequest, properties = DialogProperties(dismissOnBackPress = properties.dismissOnBackPress, dismissOnClickOutside = false, usePlatformDefaultWidth = false)) {
        Column(
            modifier
                .widthIn(min = 270.dp, max = 320.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(appleAlertBackground())
        ) {
            Column(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface, LocalOverlayBounds provides null) {
                    if (icon != null) {
                        icon()
                        Spacer(Modifier.height(8.dp))
                    }
                    if (title != null) {
                        ProvideTextStyle(MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)) { title() }
                    }
                    if (text != null) {
                        if (title != null) Spacer(Modifier.height(6.dp))
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center)) { text() }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(separator))
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                if (dismissButton != null) {
                    Box(Modifier.weight(1f).fillMaxHeight().heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                        CompositionLocalProvider(LocalAlertActionRole provides AlertActionRole.Cancel) { dismissButton() }
                    }
                    Box(Modifier.width(0.5.dp).fillMaxHeight().background(separator))
                }
                Box(Modifier.weight(1f).fillMaxHeight().heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                    CompositionLocalProvider(LocalAlertActionRole provides AlertActionRole.Preferred) { confirmButton() }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Menus

/** UIMenu: 13 pt corners, no tonal tint, soft shadow. Pass these to ExposedDropdownMenu too. */
@Composable
fun menuShape(): Shape = if (isAppleStyle) RoundedCornerShape(13.dp) else MenuDefaults.shape

@Composable
fun menuContainerColor(): Color =
    if (!isAppleStyle) MenuDefaults.containerColor
    else if (isDark(MaterialTheme.colorScheme.background)) Color(0xFF252525) else Color(0xFFF7F7F7)

fun menuTonalElevation(): Dp = if (isAppleStyle) 0.dp else MenuDefaults.TonalElevation

fun menuShadowElevation(): Dp = if (isAppleStyle) 16.dp else MenuDefaults.ShadowElevation

@Composable
fun DropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    scrollState: ScrollState = rememberScrollState(),
    properties: PopupProperties = PopupProperties(focusable = true),
    content: @Composable ColumnScope.() -> Unit
) {
    if (!isAppleStyle) {
        M3DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest, modifier = modifier, offset = offset, scrollState = scrollState, properties = properties, content = content)
        return
    }
    M3DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.widthIn(min = 250.dp),
        offset = offset,
        scrollState = scrollState,
        properties = properties,
        shape = menuShape(),
        containerColor = menuContainerColor(),
        tonalElevation = menuTonalElevation(),
        shadowElevation = menuShadowElevation(),
        content = content
    )
}

/** Menu row. iOS: 44 pt row, 17 pt label, the icon on the trailing side as in UIMenu. */
@Composable
fun DropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
    colors: MenuItemColors = MenuDefaults.itemColors(),
    contentPadding: PaddingValues = MenuDefaults.DropdownMenuItemContentPadding,
    interactionSource: MutableInteractionSource? = null
) {
    if (!isAppleStyle) {
        M3DropdownMenuItem(text = text, onClick = onClick, modifier = modifier, leadingIcon = leadingIcon, trailingIcon = trailingIcon, enabled = enabled, colors = colors, contentPadding = contentPadding, interactionSource = interactionSource)
        return
    }
    val content = MaterialTheme.colorScheme.onSurface
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CompositionLocalProvider(LocalContentColor provides content) {
            Box(Modifier.weight(1f)) { ProvideTextStyle(MaterialTheme.typography.bodyLarge) { text() } }
            trailingIcon?.invoke()
            leadingIcon?.let { Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { it() } }
        }
    }
}

// ---------------------------------------------------------------- Segmented buttons

/** iOS: UISegmentedControl track (grey capsule, 2 pt inset) around the segments. */
@Composable
fun SingleChoiceSegmentedButtonRow(
    modifier: Modifier = Modifier,
    space: Dp = SegmentedButtonDefaults.BorderWidth,
    content: @Composable SingleChoiceSegmentedButtonRowScope.() -> Unit
) {
    if (!isAppleStyle) {
        M3SingleChoiceSegmentedButtonRow(modifier = modifier, space = space, content = content)
        return
    }
    M3SingleChoiceSegmentedButtonRow(
        modifier = modifier.clip(RoundedCornerShape(9.dp)).background(appleFill()).padding(2.dp),
        space = 0.dp,
        content = content
    )
}

/** iOS: a segment; the selected one is a raised white (dark: grey) pill. Material's check icon is dropped. */
@Composable
fun SingleChoiceSegmentedButtonRowScope.SegmentedButton(
    selected: Boolean,
    onClick: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: SegmentedButtonColors = SegmentedButtonDefaults.colors(),
    icon: @Composable () -> Unit = { SegmentedButtonDefaults.Icon(selected) },
    label: @Composable () -> Unit
) {
    if (!isAppleStyle) {
        M3SegmentedButton(selected = selected, onClick = onClick, shape = shape, modifier = modifier, enabled = enabled, colors = colors, icon = icon, label = label)
        return
    }
    val dark = isDark(MaterialTheme.colorScheme.background)
    val pill = if (dark) Color(0xFF636366) else Color.White
    Box(
        modifier
            .weight(1f)
            .heightIn(min = 32.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .then(if (selected) Modifier.shadow(2.dp, RoundedCornerShape(7.dp)).background(pill, RoundedCornerShape(7.dp)) else Modifier)
            .clip(RoundedCornerShape(7.dp))
            .clickable(enabled = enabled, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)) { label() }
        }
    }
}

// ---------------------------------------------------------------- List item

/**
 * iOS: the app's own prototype row (as GroupedRow / ProfileScreen) — 14/12 dp padding, the leading
 * icon in a 36 dp rounded tinted box, medium-weight title — instead of a Material ListItem surface.
 */
@Composable
fun ListItem(
    headlineContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    overlineContent: @Composable (() -> Unit)? = null,
    supportingContent: @Composable (() -> Unit)? = null,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    colors: ListItemColors = ListItemDefaults.colors()
) {
    if (!isAppleStyle) {
        M3ListItem(headlineContent = headlineContent, modifier = modifier, overlineContent = overlineContent, supportingContent = supportingContent, leadingContent = leadingContent, trailingContent = trailingContent, colors = colors)
        return
    }
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        leadingContent?.let {
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.tertiaryContainer),
                contentAlignment = Alignment.Center
            ) {
                CompositionLocalProvider(LocalContentColor provides accentColor()) {
                    Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) { it() }
                }
            }
        }
        Column(Modifier.weight(1f)) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                overlineContent?.let { ProvideTextStyle(MaterialTheme.typography.labelSmall) { it() } }
            }
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                ProvideTextStyle(MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)) { headlineContent() }
            }
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                supportingContent?.let { ProvideTextStyle(MaterialTheme.typography.bodySmall) { it() } }
            }
        }
        trailingContent?.invoke()
    }
}
