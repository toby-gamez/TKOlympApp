package com.tkolymp.tkolympapp.components.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * On/off switch: Material `Switch` on Android, stock `UISwitch` on iOS.
 * With [onCheckedChange] `null` the switch is display-only and an enclosing row handles the toggle
 * (one accessible node), same as Material's convention.
 */
@Composable
expect fun PlatformSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
)

/** Segmented control: the Compose segmented toggle on Android, stock `UISegmentedControl` on iOS. */
@Composable
expect fun PlatformSegmentedControl(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false
)
