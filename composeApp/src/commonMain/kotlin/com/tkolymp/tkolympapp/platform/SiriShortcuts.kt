package com.tkolymp.tkolympapp.platform

// Siri / App Shortcuts (iOS only: iosApp/iosApp/SiriShortcuts.swift). On Android siriShortcutsAvailable is
// false and the Profile tip that explains them is not shown.

expect val siriShortcutsAvailable: Boolean

/** True once the user turned the shortcuts on from the Profile tip or hid the tip. */
expect fun isSiriTipDone(): Boolean

expect fun hideSiriTip()

/** Refreshes the shortcuts registered with Siri and remembers that the tip is done. */
expect fun enableSiriShortcuts()

/** Opens the Shortcuts app, where the app's shortcuts are listed. */
expect fun openShortcutsApp()

/**
 * Tells iOS the user opened [route], so Siri learns habits (e.g. the schedule before trainings, the ČSTS ID at
 * competitions) and suggests the matching shortcut on the Lock Screen and in Spotlight.
 */
expect fun donateSiriActivity(route: String)
