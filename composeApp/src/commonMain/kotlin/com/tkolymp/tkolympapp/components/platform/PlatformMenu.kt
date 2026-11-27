package com.tkolymp.tkolympapp.components.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable

/**
 * One choice in a [PlatformDropdownMenu] / [PlatformMenuButton]. [destructive] renders red on iOS and
 * [icon] becomes the item's SF Symbol (Android keeps the call site's styling).
 */
@Immutable
data class MenuItem(
    val label: String,
    val destructive: Boolean = false,
    val icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    /** Colour dot shown as the item's image (e.g. text-colour pickers); wins over [icon] on iOS. */
    val swatch: androidx.compose.ui.graphics.Color? = null,
    val onClick: () -> Unit
)

/**
 * A menu anchored to some trigger. Android renders [material] (the call site's existing DropdownMenu or
 * ExposedDropdownMenu, unchanged); iOS ignores it and, while [expanded], presents a stock action sheet
 * listing [items] plus Cancel. Picking an item calls its onClick, Cancel calls [onDismissRequest]; the
 * caller collapses [expanded] in both, exactly as with DropdownMenu.
 */
@Composable
expect fun PlatformDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    items: List<MenuItem>,
    title: String? = null,
    material: @Composable () -> Unit
)

/**
 * A button that opens a menu of [items] anchored to itself.
 * iOS: a native UIButton (Liquid Glass on iOS 26+, grey capsule before) whose tap opens a stock UIMenu
 * pull-down, checkmark on [selectedIndex]. With [icon] and a blank [label] it is a round icon-only
 * glass button (e.g. "⋯"); otherwise it shows [label] with the pop-up chevron.
 * Android: [material] when given (the call site's existing Material trigger + DropdownMenu, unchanged),
 * else OutlinedButton/IconButton + DropdownMenu.
 * Items' onClick runs on selection; there is no expanded state for the caller to manage on iOS.
 */
@Composable
expect fun PlatformMenuButton(
    label: String,
    items: List<MenuItem>,
    modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
    selectedIndex: Int? = null,
    title: String? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    enabled: Boolean = true,
    /** false: plain (borderless) UIButton, for toolbars where the neighbours are plain icons too. */
    glass: Boolean = true,
    material: (@Composable () -> Unit)? = null,
)

/**
 * Round floating icon button over content (map controls…). iOS: native UIButton with the Liquid Glass
 * configuration (refracts what is beneath it; grey capsule before iOS 26). Android: translucent
 * surface circle with a small shadow. 48dp touch target either way.
 */
@Composable
expect fun PlatformGlassIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
)
