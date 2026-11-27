package com.tkolymp.tkolympapp.platform

/** Returns (versionName, versionCode) for the About screen. Returns nulls when unavailable. */
expect fun getAppVersion(): Pair<String?, Long?>

/**
 * Whether the GitHub-release update check (which points users to the Play Store) applies here.
 * iOS releases ship through the App Store on their own version track, so it is off there.
 */
expect val supportsStoreUpdateCheck: Boolean
