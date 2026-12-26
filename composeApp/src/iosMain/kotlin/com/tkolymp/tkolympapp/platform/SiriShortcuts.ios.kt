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
