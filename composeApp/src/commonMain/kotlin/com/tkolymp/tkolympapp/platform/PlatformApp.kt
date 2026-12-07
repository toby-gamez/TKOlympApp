package com.tkolymp.tkolympapp.platform

/** Returns (versionName, versionCode) for the About screen. Returns nulls when unavailable. */
expect fun getAppVersion(): Pair<String?, Long?>

/**
 * Whether the update check applies here: Android compares GitHub releases and links the Play Store,
 * iOS compares the App Store listing (set up in initNetworking) and links that.
 */
expect val supportsStoreUpdateCheck: Boolean
