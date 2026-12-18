package com.tkolymp.shared.utils

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * Like kotlinx's `longOrNull`, without exceptions. kotlinx parses through a lexer that throws and catches a
 * JsonDecodingException for every null or non-numeric value. On Kotlin/Native each throw captures a stack trace and
 * unwinds through dyld, holding its loader lock; parsing thousands of registrations (mostly null parent ids) in
 * the background kept the main thread waiting on that lock, and the first calendar open froze for 1-2 s.
 */
val JsonPrimitive.safeLong: Long? get() = if (this is JsonNull) null else content.toLongOrNull()

/** Like kotlinx's `intOrNull` (null outside the Int range), without exceptions; see [safeLong]. */
val JsonPrimitive.safeInt: Int? get() = safeLong?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()

fun JsonElement?.asJsonObjectOrNull(): JsonObject? = when {
    this == null || this is JsonNull -> null
    this is JsonObject -> this
    else -> null
}

fun JsonElement?.asJsonArrayOrNull(): JsonArray? = when {
    this == null || this is JsonNull -> null
    this is JsonArray -> this
    else -> null
}

fun JsonObject.str(key: String): String? =
    try { this[key]?.jsonPrimitive?.contentOrNull } catch (_: Exception) { null }

fun JsonObject.int(key: String): Int? =
    try { this[key]?.jsonPrimitive?.safeInt } catch (_: Exception) { null }

fun JsonObject.bool(key: String): Boolean? =
    try { this[key]?.jsonPrimitive?.booleanOrNull } catch (_: Exception) { null }
