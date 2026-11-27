package com.tkolymp.shared.storage

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFDictionarySetValue
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.Security.SecItemCopyMatching
import platform.Security.kSecReturnData
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSDictionary

/**
 * Toll-free bridges this dictionary to a retained [CFDictionaryRef] for the duration of [block].
 *
 * A plain `as CFDictionaryRef` cast does not work in Kotlin/Native: an NSDictionary is exposed as a
 * Kotlin Map and fails with "NSDictionaryAsKMap cannot be cast to CPointer".
 */
@OptIn(ExperimentalForeignApi::class)
internal inline fun <T> NSDictionary.asCFDictionary(block: (CFDictionaryRef?) -> T): T {
    @Suppress("UNCHECKED_CAST")
    val cf = CFBridgingRetain(this) as CFDictionaryRef?
    try {
        return block(cf)
    } finally {
        if (cf != null) CFRelease(cf)
    }
}

/** Takes ownership of a +1 CF result (e.g. from SecItemCopyMatching) and returns it as NSData. */
@OptIn(ExperimentalForeignApi::class)
internal fun CFTypeRef?.takeNSData(): NSData? = this?.let { CFBridgingRelease(it) as? NSData }

/**
 * Runs SecItemCopyMatching for [query] with kSecReturnData = true and returns the item's data, or null when
 * there is no match or the lookup fails.
 *
 * kSecReturnData is set on the bridged CF dictionary directly. Putting `kCFBooleanTrue` into the
 * NSMutableDictionary from Kotlin goes through Kotlin/Native's value bridging, which stores it as the
 * number 1 instead of a CFBoolean; securityd then rejects every lookup with errSecParam (-50,
 * "add_return: value 1 is not CFBoolean"), so nothing stored in the keychain could be read back.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun keychainCopyData(query: NSDictionary): NSData? = memScoped {
    val result = alloc<CFTypeRefVar>()
    val status = query.asCFDictionary { cf ->
        CFDictionarySetValue(cf, kSecReturnData, kCFBooleanTrue)
        SecItemCopyMatching(cf, result.ptr)
    }
    if (status != 0) return@memScoped null
    result.value.takeNSData()
}
