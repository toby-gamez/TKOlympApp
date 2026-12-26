package com.tkolymp.tkolympapp.platform

actual val siriShortcutsAvailable: Boolean = false
actual fun isSiriTipDone(): Boolean = true
actual fun hideSiriTip() = Unit
actual fun enableSiriShortcuts() = Unit
actual fun openShortcutsApp() = Unit
actual fun donateSiriActivity(route: String) = Unit
