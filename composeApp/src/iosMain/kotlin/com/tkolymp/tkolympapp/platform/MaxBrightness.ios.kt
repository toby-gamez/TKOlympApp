package com.tkolymp.tkolympapp.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import platform.UIKit.UIScreen

/**
 * Turns the screen to full brightness while composed (barcode scanning at the reception desk) and restores
 * the previous level on dispose. iOS itself restores the user's brightness when the app leaves the foreground.
 */
@Composable
actual fun MaxScreenBrightness() {
    DisposableEffect(Unit) {
        val screen = UIScreen.mainScreen
        val original = screen.brightness
        screen.brightness = 1.0
        onDispose { screen.brightness = original }
    }
}
