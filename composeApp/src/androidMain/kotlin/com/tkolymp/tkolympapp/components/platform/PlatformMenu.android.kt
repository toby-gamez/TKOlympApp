package com.tkolymp.tkolympapp.components.platform

import androidx.compose.runtime.Composable

@Composable
actual fun PlatformDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    items: List<MenuItem>,
    title: String?,
    material: @Composable () -> Unit
) = material()
