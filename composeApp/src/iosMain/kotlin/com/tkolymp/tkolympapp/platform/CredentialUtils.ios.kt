package com.tkolymp.tkolympapp.platform

import androidx.compose.runtime.Composable

/*
 * Intentionally no-ops on iOS. Password filling is done by the system: LoginScreen marks its fields
 * with ContentType.Username / ContentType.Password, so the QuickType bar offers iCloud Keychain and
 * Passwords app entries. There is no iOS equivalent of Android's explicit "save" / "sign in as" calls
 * without an Associated Domain: the save prompt and domain-matched suggestions need
 * `webcredentials:tkolymp.cz` in the entitlements AND an apple-app-site-association file served by
 * tkolymp.cz (absent as of 2026-11-27). Add both together if the club site ever publishes one.
 */

@Composable
actual fun rememberSaveCredentialsCallback(): suspend (username: String, password: String) -> Unit {
    return { _, _ -> }
}

@Composable
actual fun rememberGetSavedCredentialCallback(): suspend () -> Pair<String, String>? {
    return { null }
}
