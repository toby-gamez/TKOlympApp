package com.tkolymp.shared.payments

import com.tkolymp.shared.Logger
import com.tkolymp.shared.cache.CacheService
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.URLBuilder
import io.ktor.http.isSuccess
import io.ktor.http.takeFrom
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/**
 * Decodes every QR code found in an encoded image (PNG, JPEG, GIF, WebP…). Returns the decoded texts,
 * or an empty list when the image cannot be read or holds no QR code. Blocking; call off the main thread.
 */
expect fun decodeQrCodes(imageBytes: ByteArray): List<String>

/** Payment QR codes drawn as images in event text; see [PaymentQrImageService]. */
interface IPaymentQrImageService {
    /** Payments from QR images in [html]; images from untrusted hosts are downloaded only with [allowDownload]. */
    suspend fun findPayments(html: String, allowDownload: Boolean = false): List<QrPayment>

    /** Payments from images read before (cache only, never a request). */
    suspend fun cachedPayments(html: String): List<QrPayment>

    /** True when [html] has images from other hosts that were not read yet and wait for the user. */
    suspend fun hasPendingExternalImages(html: String): Boolean
}

/**
 * Finds payment QR codes drawn as plain images in event text, from any host (paylibo links are read
 * from their URL instead, see [findPaymentQrs]). Each image is downloaded and decoded once; the
 * decoded texts are cached by source for a day, so reopening the event costs nothing.
 *
 * Privacy: only inline `data:` images and trusted hosts ([isAutoReadQrImageSource]) are read on their
 * own. Images from any other host are downloaded only when the caller passes `allowDownload = true`,
 * i.e. after the user asked for it, so third parties never learn who opened the event, and when.
 */
class PaymentQrImageService(
    private val httpClient: HttpClient,
    private val cache: CacheService,
    /** Login token for images uploaded to the club site (`https://tkolymp.cz/f/…`), which need it. */
    private val tokenProvider: suspend () -> String? = { null },
    private val decoder: (ByteArray) -> List<String> = ::decodeQrCodes
) : IPaymentQrImageService {
    /**
     * Payments from QR images in [html]. The variable symbol is left null when the QR has none, so
     * the caller can fill in the user's birth number only when it is actually needed.
     */
    override suspend fun findPayments(html: String, allowDownload: Boolean): List<QrPayment> =
        findQrImageSources(html)
            .flatMap { decodedTexts(it, allowDownload) }
            .filter(::isSpdPayload)
            .mapNotNull { parseSpdPayload(it) }
            .distinct()

    /**
     * Payments from images already read before (cache only, no request at all), so a reload can show
     * them at once instead of waiting for [findPayments].
     */
    override suspend fun cachedPayments(html: String): List<QrPayment> =
        findQrImageSources(html)
            .flatMap { cache.get<List<String>>(CACHE_PREFIX + it) ?: emptyList() }
            .filter(::isSpdPayload)
            .mapNotNull { parseSpdPayload(it) }
            .distinct()

    /** True when [html] has images from other hosts that were not read yet and wait for the user. */
    override suspend fun hasPendingExternalImages(html: String): Boolean =
        findQrImageSources(html).any { !isAutoReadQrImageSource(it) && cache.get<List<String>>(CACHE_PREFIX + it) == null }

    private suspend fun decodedTexts(source: String, allowExternal: Boolean): List<String> {
        val key = CACHE_PREFIX + source
        cache.get<List<String>>(key)?.let { return it }
        if (!allowExternal && !isAutoReadQrImageSource(source)) return emptyList()
        val texts = try {
            // The timeout runs inside Dispatchers.Default so it always measures real time, whatever
            // the caller's dispatcher is (under a test scheduler it would otherwise use virtual time).
            withContext(Dispatchers.Default) {
                when (val loaded = withTimeoutOrNull(DOWNLOAD_TIMEOUT) { loadBytes(source, allowExternal) }) {
                    is Loaded.Bytes -> decoder(loaded.bytes)
                    // Will never become a QR (too large, gone, not an image): remember that too.
                    Loaded.Permanent -> emptyList()
                    // Offline, timeout, server error, not logged in: try again next time.
                    Loaded.Transient, null -> null
                }
            } ?: return emptyList()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.d("PaymentQrImageService", "QR image not read: ${e.message}")
            return emptyList()
        }
        cache.put(key, texts, CACHE_TTL)
        return texts
    }

    private sealed interface Loaded {
        class Bytes(val bytes: ByteArray) : Loaded
        data object Permanent : Loaded
        data object Transient : Loaded
    }

    @OptIn(ExperimentalEncodingApi::class)
    private suspend fun loadBytes(source: String, allowExternal: Boolean): Loaded {
        if (source.startsWith("data:", ignoreCase = true)) {
            val comma = source.indexOf(',')
            if (comma < 0 || !source.substring(0, comma).endsWith(";base64", ignoreCase = true)) return Loaded.Permanent
            val payload = source.substring(comma + 1).filterNot { it.isWhitespace() }
            // Checked before decoding, so an oversized inline image is never expanded in memory.
            if (payload.length / 4L * 3 > MAX_IMAGE_BYTES) return Loaded.Permanent
            return Loaded.Bytes(Base64.decode(payload))
        }
        // The app client does not follow redirects (it must never carry auth to another host), so image
        // redirects (CDNs, short links) are followed here, a few hops at most.
        var url = source
        repeat(MAX_REDIRECTS + 1) {
            if (!url.startsWith("https://", ignoreCase = true)) return Loaded.Permanent // no cleartext allowed
            // An image read without asking must not bounce the request to a host the user never allowed.
            if (!allowExternal && !isAutoReadQrImageSource(url)) return Loaded.Permanent
            val token = if (isClubFileUrl(url)) tokenProvider() else null
            val step = httpClient.prepareGet(url) {
                if (token != null) {
                    header(HttpHeaders.Authorization, "Bearer $token")
                    header(HttpHeaders.Cookie, "rozpisovnik=$token")
                }
            }.execute { response ->
                val status = response.status.value
                when {
                    status in 300..399 -> {
                        val location = response.headers[HttpHeaders.Location] ?: return@execute Loaded.Permanent
                        // The target's own query replaces ours (takeFrom alone would merge them).
                        url = URLBuilder(url).apply { parameters.clear(); fragment = "" }.takeFrom(location).buildString()
                        null
                    }
                    status == 401 || status == 403 || status == 408 || status == 429 || status >= 500 -> Loaded.Transient
                    !response.status.isSuccess() -> Loaded.Permanent
                    else -> {
                        val type = response.headers[HttpHeaders.ContentType]?.lowercase()
                        // A login or error page served with 200 is not an image; for the club's own files
                        // it usually means the login expired, so it is worth another try later.
                        if (type != null && type.startsWith("text/")) {
                            return@execute if (token != null || isClubFileUrl(url)) Loaded.Transient else Loaded.Permanent
                        }
                        val length = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()
                        if (length != null && length > MAX_IMAGE_BYTES) return@execute Loaded.Permanent
                        // Never reads more than the limit, whatever the server claims.
                        val bytes = response.bodyAsChannel().readRemaining(MAX_IMAGE_BYTES + 1L).readByteArray()
                        if (bytes.size > MAX_IMAGE_BYTES) Loaded.Permanent else Loaded.Bytes(bytes)
                    }
                }
            }
            if (step != null) return step
        }
        return Loaded.Permanent // too many redirects
    }

    private companion object {
        const val CACHE_PREFIX = "qr_image:"
        const val MAX_IMAGE_BYTES = 5 * 1024 * 1024
        const val MAX_REDIRECTS = 3
        val CACHE_TTL = 24.hours
        val DOWNLOAD_TIMEOUT = 15.seconds
    }
}

/** Files uploaded to the club site; like the app's image loaders, they are fetched with the login. */
internal fun isClubFileUrl(url: String): Boolean =
    url.startsWith("https://tkolymp.cz/f/", ignoreCase = true)
