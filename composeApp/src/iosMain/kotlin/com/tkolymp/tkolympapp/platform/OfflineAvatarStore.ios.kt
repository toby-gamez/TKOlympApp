package com.tkolymp.tkolympapp.platform

import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.pinnedDarwinHttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.readRawBytes
import io.ktor.http.isSuccess
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CancellationException
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithBytes
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile

/**
 * Single on-device copy of the logged-in account's photo (Application Support, not the evictable
 * Coil cache), mirroring Android's OfflineAvatarStore. Keyed by the URL without its query, so any
 * size variant (`?w=96`) maps to it. State is only touched from the main thread (composition and
 * its effects); the download suspends without blocking it.
 */
@OptIn(ExperimentalForeignApi::class)
internal object OfflineAvatarStore {
    private const val IMAGE_FILE = "offline_avatar.img"
    private const val URL_FILE = "offline_avatar.url"

    private var loaded = false
    private var savedBase: String? = null

    private fun base(url: String) = url.substringBefore('?')

    private val dir: String? by lazy {
        val path = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true)
            .firstOrNull() as? String ?: return@lazy null
        NSFileManager.defaultManager.createDirectoryAtPath(path, true, null, null)
        path
    }

    private fun path(name: String): String? = dir?.let { "$it/$name" }

    private fun ensureLoaded() {
        if (loaded) return
        savedBase = path(URL_FILE)?.let { NSString.stringWithContentsOfFile(it, NSUTF8StringEncoding, null) }
        loaded = true
    }

    /** Absolute path of the saved copy when it belongs to [url], else null. */
    fun fileFor(url: String): String? {
        ensureLoaded()
        if (savedBase != base(url)) return null
        return path(IMAGE_FILE)?.takeIf { NSFileManager.defaultManager.fileExistsAtPath(it) }
    }

    fun clear() {
        listOfNotNull(path(IMAGE_FILE), path(URL_FILE)).forEach { NSFileManager.defaultManager.removeItemAtPath(it, null) }
        savedBase = null
        loaded = true
    }

    /** Downloads the full-size photo; on any failure the previous copy is kept. */
    suspend fun save(url: String) {
        val full = base(url)
        if (!full.startsWith("https://tkolymp.cz/f/")) return
        val imagePath = path(IMAGE_FILE) ?: return
        val urlPath = path(URL_FILE) ?: return
        try {
            val token = try { ServiceLocator.tokenStorage.getToken() } catch (_: Exception) { null }
            val client = pinnedDarwinHttpClient()
            val bytes = try {
                val resp = client.get(full) {
                    if (!token.isNullOrEmpty()) {
                        header("Authorization", "Bearer $token")
                        header("Cookie", "rozpisovnik=$token")
                    }
                }
                if (!resp.status.isSuccess()) return
                resp.readRawBytes()
            } finally {
                client.close()
            }
            if (bytes.isEmpty()) return
            val data = bytes.usePinned { NSData.dataWithBytes(it.addressOf(0), bytes.size.toULong()) }
            // atomically = temp file + rename, so a failed write keeps the previous copy
            if (!data.writeToFile(imagePath, true)) return
            NSURL.fileURLWithPath(imagePath).setResourceValue(true, NSURLIsExcludedFromBackupKey, null)
            if (!NSString.create(string = full).writeToFile(urlPath, true, NSUTF8StringEncoding, null)) return
            savedBase = full
            loaded = true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // offline or server error: keep whatever copy we already have
        }
    }
}
