package com.tkolymp.tkolympapp.components.platform

import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.tkolymp.tkolympapp.components.ComposeSegmentedToggle

@Composable
actual fun PlatformSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier, enabled: Boolean) =
    Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled)

@Composable
actual fun PlatformSegmentedControl(labels: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier, fillWidth: Boolean) =
    ComposeSegmentedToggle(labels, selectedIndex, onSelect, modifier, fillWidth)
