package com.tkolymp.shared.update

import com.tkolymp.shared.json.AppJson
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable

/** The App Store's current listing of the app: its version and the page to open. */
data class AppStoreRelease(val version: String, val storeUrl: String)

@Serializable
private data class LookupResponse(val resultCount: Int = 0, val results: List<LookupResult> = emptyList())

@Serializable
private data class LookupResult(val version: String? = null, val trackViewUrl: String? = null)

/** Parses an iTunes lookup response; null when the app is not listed (resultCount 0) or fields are missing. */
internal fun parseAppStoreLookup(raw: String): AppStoreRelease? {
    val first = AppJson.decodeFromString(LookupResponse.serializer(), raw).results.firstOrNull() ?: return null
    val version = first.version?.takeIf { it.isNotBlank() } ?: return null
    val url = first.trackViewUrl?.takeIf { it.startsWith("https://") } ?: return null
    return AppStoreRelease(version, url)
}

/**
 * Looks the app up in the App Store of [country] (ISO code, e.g. "cz") by its bundle id.
 * Returns null when it isn't listed there; throws on network/server errors.
 */
suspend fun fetchAppStoreRelease(client: HttpClient, bundleId: String, country: String): AppStoreRelease? {
    val response = client.get("https://itunes.apple.com/lookup") {
        parameter("bundleId", bundleId)
        parameter("country", country)
    }
    if (!response.status.isSuccess()) error("App Store lookup failed: ${response.status}")
    return parseAppStoreLookup(response.bodyAsText())
}
