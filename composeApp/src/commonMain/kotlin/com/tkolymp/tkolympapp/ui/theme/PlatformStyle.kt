package com.tkolymp.tkolympapp.ui.theme

import androidx.compose.runtime.Composable

/**
 * `true` on iOS: shared components switch to Apple styling (capsule buttons, system fills,
 * no checkmark chips) while Android keeps the Material look. Layout and colours stay shared.
 */
expect val isAppleStyle: Boolean

/**
 * Platform touch feedback installed inside [AppTheme]. Android: Material ripples (unchanged).
 * iOS: no ripples; pressed rows/buttons get UIKit's soft grey highlight instead.
 */
@Composable
internal expect fun PlatformThemeLayer(content: @Composable () -> Unit)
