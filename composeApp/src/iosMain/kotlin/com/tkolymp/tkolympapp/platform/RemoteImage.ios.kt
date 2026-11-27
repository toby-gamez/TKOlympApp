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
import coil3.compose.LocalPlatformContext
import coil3.compose.SubcomposeAsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.ImageRequest
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.pinnedDarwinHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin

private var pinnedLoader: ImageLoader? = null
private var plainLoader: ImageLoader? = null

/**
 * One loader per kind for the whole app, so images share Coil's memory and disk cache (same split as
 * Android). Authenticated requests go through the certificate-pinned client that never follows redirects.
 * Only touched from composition, i.e. the main thread.
 */
private fun sharedLoader(context: PlatformContext, pinned: Boolean): ImageLoader =
    (if (pinned) pinnedLoader else plainLoader) ?: ImageLoader.Builder(context)
        .components {
            add(KtorNetworkFetcherFactory(httpClient = { if (pinned) pinnedDarwinHttpClient() else HttpClient(Darwin) }))
        }
        .build()
        .also { if (pinned) pinnedLoader = it else plainLoader = it }

/** Uploaded files on our own host (/f/...) need the user's login, like on Android. */
private fun needsAuth(url: String): Boolean =
    url.startsWith("https://tkolymp.cz/f/")

@Composable
actual fun RemoteImage(url: String?, modifier: Modifier, keepAspectRatio: Boolean, fallback: @Composable () -> Unit) {
    if (url == null) {
        Box(modifier) { fallback() }
        return
    }
    val context = LocalPlatformContext.current
    val auth = remember(url) { needsAuth(url) }
    // null = still looking up the token, so the first request isn't fired unauthenticated; "" = no token.
    val token by produceState<String?>(initialValue = if (auth) null else "", url) {
        value = if (auth) try { ServiceLocator.tokenStorage.getToken() ?: "" } catch (_: Exception) { "" } else ""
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
    )
}
