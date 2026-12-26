package com.tkolymp.tkolympapp.platform

import platform.Foundation.NSURL
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIApplication

/** The Swift side of the Siri shortcuts; iOSApp.init installs [updateParameters]. */
object SiriShortcutsBridge {
    /**
     * `TKOlympShortcuts.updateAppShortcutParameters()`. App Shortcuts are registered at install time; this
     * makes Siri re-read them, the only switch the app itself has.
     */
    var updateParameters: (() -> Unit)? = null

    /** Donates the Siri shortcut of one kind ("today", "next", "competition", "cstsId", …); see SiriShortcuts.swift. */
    var donate: ((String) -> Unit)? = null

    /** Kinds donated in this run: once per app session is enough for Siri to learn the habit. */
    internal val donated = mutableSetOf<String>()
}

private const val TIP_DONE_KEY = "siri_tip_done"

actual val siriShortcutsAvailable: Boolean = true

actual fun isSiriTipDone(): Boolean = NSUserDefaults.standardUserDefaults.boolForKey(TIP_DONE_KEY)

actual fun hideSiriTip() = NSUserDefaults.standardUserDefaults.setBool(true, TIP_DONE_KEY)

actual fun enableSiriShortcuts() {
    SiriShortcutsBridge.updateParameters?.invoke()
    hideSiriTip()
}

actual fun openShortcutsApp() {
    val url = NSURL.URLWithString("shortcuts://") ?: return
    UIApplication.sharedApplication.openURL(url, emptyMap<Any?, Any?>(), null)
}

/** App route (pattern, as in AppContent.kt) to the shortcut kind SiriShortcuts.swift donates. */
private fun siriKindFor(route: String): String? = when (route.substringBefore('?')) {
    "overview" -> "next"
    "calendar" -> "today"
    "barcode" -> "cstsId"
    "competition_plan", "organization/{code}" -> "competition"
    "board" -> "board"
    "payments" -> "payments"
    "personal_event_edit" -> "newTraining"
    else -> null
}

actual fun donateSiriActivity(route: String) {
    val kind = siriKindFor(route) ?: return
    if (!SiriShortcutsBridge.donated.add(kind)) return
    SiriShortcutsBridge.donate?.invoke(kind)
}
