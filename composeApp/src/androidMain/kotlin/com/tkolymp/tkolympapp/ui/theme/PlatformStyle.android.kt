package com.tkolymp.tkolympapp.ui.theme

import androidx.compose.runtime.Composable

actual val isAppleStyle: Boolean = false

@Composable
internal actual fun PlatformThemeLayer(content: @Composable () -> Unit) = content()
