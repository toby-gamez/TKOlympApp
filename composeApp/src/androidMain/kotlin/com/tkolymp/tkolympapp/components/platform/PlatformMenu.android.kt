package com.tkolymp.tkolympapp.components.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

@Composable
actual fun PlatformDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    items: List<MenuItem>,
    title: String?,
    material: @Composable () -> Unit
) = material()

@Composable
actual fun PlatformMenuButton(
    label: String,
    items: List<MenuItem>,
    modifier: androidx.compose.ui.Modifier,
    selectedIndex: Int?,
    title: String?,
) {
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.foundation.layout.Box(modifier) {
        androidx.compose.material3.OutlinedButton(onClick = { open = true }) { androidx.compose.material3.Text(label) }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items.forEach { item ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { androidx.compose.material3.Text(item.label) },
                    onClick = { open = false; item.onClick() }
                )
            }
        }
    }
}
