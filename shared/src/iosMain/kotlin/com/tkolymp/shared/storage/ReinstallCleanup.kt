package com.tkolymp.shared.storage

import com.tkolymp.shared.Logger
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.interpretObjCPointerOrNull
import platform.CoreFoundation.CFStringRef
import platform.Foundation.NSFileManager
import platform.Foundation.NSMutableDictionary
import platform.Foundation.NSString
import platform.Foundation.NSUserDefaults
import platform.Security.SecItemDelete
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword

internal const val INSTALL_MARKER = "keychain_install_marker"

/**
 * Keys that earlier versions wrote on their first launches. The language is saved on every first launch, before
 * anyone can log in; onboarding alone is not enough, because a logged-in user may never have seen it.
 */
private val EARLIER_LAUNCH_KEYS = listOf("language_code", "onboarding_completed", "privacy_consent_accepted")

/**
 * Keychain items outlive the app, so a reinstalled app would still be logged in. Deletes them on the first launch
 * after an install. Must run before anything reads the keychain, saves the language or opens the offline storage.
 *
 * The marker is new, so its absence alone may just mean an update from a version without it. Such an install has
 * traces of earlier launches in its container, which an uninstall removes: those users must stay logged in.
 * A backup restored to another phone brings the marker along and keeps its keychain items too.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun clearKeychainAfterReinstall(
    defaults: NSUserDefaults = NSUserDefaults.standardUserDefaults,
    offlineDirectory: String = defaultOfflineDirectory(),
    clearKeychain: () -> Boolean = ::deleteAppKeychainItems,
) {
    if (defaults.boolForKey(INSTALL_MARKER)) return
    val launchedBefore = EARLIER_LAUNCH_KEYS.any { defaults.objectForKey(it) != null } ||
        NSFileManager.defaultManager.fileExistsAtPath(offlineDirectory)
    if (!launchedBefore && !clearKeychain()) {
        Logger.w("ReinstallCleanup", "keychain cleanup failed")
        return
    }
    defaults.setBool(true, INSTALL_MARKER)
}

/** Every item of TokenStorage, UserStorage and NotificationStorage: they share one service name. */
@OptIn(ExperimentalForeignApi::class)
private fun deleteAppKeychainItems(): Boolean {
    fun string(ref: CFStringRef?): NSString? = ref?.let { interpretObjCPointerOrNull<NSString>(it.rawValue) }
    val query = NSMutableDictionary().apply {
        string(kSecClass)?.let { setObject(string(kSecClassGenericPassword), forKey = it) }
        string(kSecAttrService)?.let { setObject("com.tkolymp.tkolympapp", forKey = it) }
    }
    val status = query.asCFDictionary { SecItemDelete(it) }
    return status == errSecSuccess || status == errSecItemNotFound
}
