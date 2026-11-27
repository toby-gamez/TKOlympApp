package com.tkolymp.tkolympapp.platform

import platform.Foundation.NSBundle

/** Reads CFBundleShortVersionString / CFBundleVersion (MARKETING_VERSION / CURRENT_PROJECT_VERSION). */
actual fun getAppVersion(): Pair<String?, Long?> {
    val info = NSBundle.mainBundle.infoDictionary
    val versionName = (info?.get("CFBundleShortVersionString") as? String)?.takeIf { it.isNotBlank() }
    val build = (info?.get("CFBundleVersion") as? String)?.trim()?.toLongOrNull()
    return Pair(versionName, build)
}

actual val supportsStoreUpdateCheck: Boolean = false
