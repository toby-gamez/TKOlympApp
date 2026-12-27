package com.tkolymp.tkolympapp.platform

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.memory.MemoryCache
import coil3.compose.LocalPlatformContext
import coil3.compose.SubcomposeAsyncImage
import coil3.compose.SubcomposeAsyncImageContent
import coil3.decode.DataSource
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.ImageRequest
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.pinnedDarwinHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import okio.Path.Companion.toPath
import platform.Foundation.NSDate
import platform.Foundation.NSURLCache
import platform.Foundation.distantPast
import platform.WebKit.WKWebsiteDataStore
import platform.WebKit.WKWebsiteDataTypeDiskCache
import platform.WebKit.WKWebsiteDataTypeMemoryCache
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

private var pinnedLoader: ImageLoader? = null

/**
 * Last login token seen by [RemoteImage]. Authenticated images start from it instead of waiting a frame for the
 * token lookup, which drew the fallback first and made every authenticated picture flash as it scrolled in, even
 * when it was already in the memory cache. Still re-read per image, so a changed login replaces it.
 */
private var lastToken: String? = null
private var plainLoader: ImageLoader? = null

/**
 * Decoded images for both loaders. Coil's default sizes each loader's cache as a share of the device RAM (so two
 * loaders could hold gigabytes); one bounded cache is plenty for avatars and announcement pictures.
 */
private var memoryCache: MemoryCache? = null
private const val IMAGE_MEMORY_CACHE_BYTES = 64L * 1024 * 1024

private fun sharedMemoryCache(): MemoryCache =
    memoryCache ?: MemoryCache.Builder().maxSizeBytes(IMAGE_MEMORY_CACHE_BYTES).build().also { memoryCache = it }

/**
 * Gives decoded images back to the system: all of them on a memory warning ([all]), half when the app goes to
 * the background, so returning to the app still shows the most recent pictures at once. Main thread only.
 */
internal fun trimImageMemory(all: Boolean) {
    val cache = memoryCache ?: return
    if (all) cache.clear() else cache.trimToSize(cache.maxSize / 2)
}

/**
 * One loader per kind for the whole app, so images share Coil's memory and disk cache (same split as
 * Android). Authenticated requests go through the certificate-pinned client that never follows redirects.
 * Only touched from composition, i.e. the main thread.
 */
private fun sharedLoader(context: PlatformContext, pinned: Boolean): ImageLoader =
    (if (pinned) pinnedLoader else plainLoader) ?: ImageLoader.Builder(context)
        // Created here, on the main thread: Coil may call the factory lazily from a background thread.
        .memoryCache(sharedMemoryCache())
        .components {
            add(KtorNetworkFetcherFactory(httpClient = { if (pinned) pinnedDarwinHttpClient() else HttpClient(Darwin) }))
        }
        .build()
        .also { if (pinned) pinnedLoader = it else plainLoader = it }

/**
 * Logout: authenticated images must not stay on the device. Both loaders use Coil's single default disk
 * cache, which can also hold images from an earlier launch, hence the fresh loader to reach it.
 */
internal fun clearImageCaches() {
    lastToken = null
    memoryCache?.clear()
    ImageLoader.Builder(PlatformContext.INSTANCE).build().diskCache?.clear()
    // HTTP caches: NSURLSession (Ktor) and WebKit (full-screen viewer, also sends the login).
    NSURLCache.sharedURLCache.removeAllCachedResponses()
    // The account's own photo kept for offline use goes too.
    OfflineAvatarStore.clear()
    dispatch_async(dispatch_get_main_queue()) {
        WKWebsiteDataStore.defaultDataStore().removeDataOfTypes(
            setOf(WKWebsiteDataTypeDiskCache, WKWebsiteDataTypeMemoryCache),
            modifiedSince = NSDate.distantPast,
        ) {}
    }
}

/** Uploaded files on our own host (/f/...) need the user's login, like on Android. */
private fun needsAuth(url: String): Boolean =
    url.startsWith("https://tkolymp.cz/f/")

@Composable
actual fun RemoteImage(url: String?, modifier: Modifier, keepAspectRatio: Boolean, fadeIn: Boolean, fallback: @Composable () -> Unit) {
    if (url == null) {
        Box(modifier) { fallback() }
        return
    }
    val context = LocalPlatformContext.current
    // The account's own photo is kept on the device so it also shows offline.
    val offlineFile = remember(url) { OfflineAvatarStore.fileFor(url) }
    if (offlineFile != null) {
        val loader = remember { sharedLoader(context, false) }
        SubcomposeAsyncImage(
            model = remember(offlineFile) { ImageRequest.Builder(context).data(offlineFile.toPath()).build() },
            imageLoader = loader,
            contentDescription = null,
            contentScale = if (keepAspectRatio) ContentScale.Fit else ContentScale.Crop,
            modifier = modifier,
            loading = { fallback() },
            error = { fallback() },
        )
        return
    }
    val auth = remember(url) { needsAuth(url) }
    // null = still looking up the token, so the first request isn't fired unauthenticated; "" = no token.
    val token by produceState<String?>(initialValue = if (auth) lastToken else "", url) {
        if (!auth) { value = ""; return@produceState }
        // The token may be stored a moment after the first composition (login, cold start):
        // keep looking for it, otherwise the first request goes out unauthenticated, fails,
        // and the placeholder stays until the composable is rebuilt.
        var attempt = 0
        while (true) {
            val t = try { ServiceLocator.tokenStorage.getToken() ?: "" } catch (_: Exception) { "" }
            value = t
            lastToken = t
            if (t.isNotEmpty() || ++attempt >= 10) break
            kotlinx.coroutines.delay(500L)
        }
    }
    val state = token
    if (state == null) {
        Box(modifier) { fallback() }
        return
    }
    val loader = remember(auth) { sharedLoader(context, auth) }
    val request = remember(url, state) {
        ImageRequest.Builder(context)
            .data(url)
            .apply {
                if (auth && state.isNotEmpty()) {
                    httpHeaders(
                        NetworkHeaders.Builder()
                            .set("Authorization", "Bearer $state")
                            .set("Cookie", "rozpisovnik=$state")
                            .build()
                    )
                }
            }
            .build()
    }
    SubcomposeAsyncImage(
        model = request,
        imageLoader = loader,
        contentDescription = null,
        contentScale = if (keepAspectRatio) ContentScale.Fit else ContentScale.Crop,
        modifier = modifier,
        loading = { fallback() },
        error = { fallback() },
        // A picture already in memory (scrolled back into view, screen revisited) shows at once: fading it in
        // again on every recomposition made lists flicker.
        success = { SubcomposeAsyncImageContent(fadeInModifier(fadeIn && it.result.dataSource != DataSource.MEMORY_CACHE)) },
    )
}
