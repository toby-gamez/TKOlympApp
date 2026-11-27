package com.tkolymp.tkolympapp.components.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp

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
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    enabled: Boolean,
    glass: Boolean,
    material: (@Composable () -> Unit)?,
) {
    if (material != null) {
        androidx.compose.foundation.layout.Box(modifier) { material() }
        return
    }
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.foundation.layout.Box(modifier) {
        if (icon != null && label.isBlank()) {
            com.tkolymp.tkolympapp.components.IconButton(onClick = { open = true }, enabled = enabled) {
                com.tkolymp.tkolympapp.components.Icon(icon, contentDescription = title)
            }
        } else {
            androidx.compose.material3.OutlinedButton(onClick = { open = true }, enabled = enabled) { androidx.compose.material3.Text(label) }
        }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items.forEach { item ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { androidx.compose.material3.Text(item.label) },
                    leadingIcon = item.icon?.let { ic -> { com.tkolymp.tkolympapp.components.Icon(ic, contentDescription = null) } },
                    onClick = { open = false; item.onClick() }
                )
            }
        }
    }
}

@Composable
actual fun PlatformGlassIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: androidx.compose.ui.Modifier,
) {
    // 48dp touch target around a 36dp visual button.
    com.tkolymp.tkolympapp.components.IconButton(onClick = onClick, modifier = modifier.then(androidx.compose.ui.Modifier.size(48.dp))) {
        androidx.compose.material3.Surface(
            shape = androidx.compose.foundation.shape.CircleShape,
            color = androidx.compose.material3.MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            shadowElevation = 2.dp,
            modifier = androidx.compose.ui.Modifier.size(36.dp)
        ) {
            androidx.compose.foundation.layout.Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                com.tkolymp.tkolympapp.components.Icon(icon, contentDescription = contentDescription, modifier = androidx.compose.ui.Modifier.size(20.dp))
            }
        }
    }
}
