package com.tkolymp.shared.utils

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

const val SITE_ORIGIN = "https://tkolymp.cz"

/** Uploaded files come back as server-relative paths (`/f/...`); makes them absolute so an image loader can fetch them. */
fun resolveFileUrl(url: String?): String? {
    val u = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return if (u.startsWith("/") && !u.startsWith("//")) SITE_ORIGIN + u else u
}

/** Absolute URL of the `{ url }` file object under [key] (default `image`) of a GraphQL node, e.g. a person's photo. */
fun JsonObject?.fileUrl(key: String = "image"): String? =
    resolveFileUrl(((this?.get(key) as? JsonObject)?.get("url") as? JsonPrimitive)?.contentOrNull)

/** The only widths the server resizes to; any other `?w=` answers 400 "Unsupported image width". */
private val SUPPORTED_IMAGE_WIDTHS = intArrayOf(64, 128, 256, 512, 1024)

/** Server-resized copy (`?w=`) of an image we host under `/f/`, [width] rounded up to a supported size; any other URL is returned unchanged. */
fun withImageWidth(url: String?, width: Int): String? {
    if (url == null || !url.startsWith("$SITE_ORIGIN/f/")) return url
    if ('?' in url) return url
    val w = SUPPORTED_IMAGE_WIDTHS.firstOrNull { it >= width } ?: SUPPORTED_IMAGE_WIDTHS.last()
    return "$url?w=$w"
}
