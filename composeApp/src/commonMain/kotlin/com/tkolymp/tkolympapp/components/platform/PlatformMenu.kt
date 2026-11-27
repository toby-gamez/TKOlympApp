package com.tkolymp.tkolympapp.components.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable

/** One choice in a [PlatformDropdownMenu]. [destructive] renders red on iOS (Android keeps the call site's styling). */
@Immutable
data class MenuItem(
    val label: String,
    val destructive: Boolean = false,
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
