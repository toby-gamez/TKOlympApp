package com.tkolymp.shared.event

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Safely returns the first trainer name trimmed, or empty string when missing.
 */
fun Event?.firstTrainerOrEmpty(): String = this?.eventTrainersList?.firstOrNull()?.trim() ?: ""

/** Photo of the first trainer, null when there is none or it could not be loaded. */
fun Event?.firstTrainerImageUrl(): String? = this?.eventTrainerImageUrls?.firstOrNull()

/**
 * Trainer names from an event-detail `eventTrainersList`. Entries are `{person: {name}}` objects
 * (also accepts a plain `{name}` or a bare string); blank names are dropped.
 */
fun parseTrainerNamesFromJson(arr: JsonArray?): List<String> = arr?.mapNotNull { el ->
    val name = when (el) {
        is JsonObject -> ((el["person"] as? JsonObject)?.get("name") ?: el["name"])?.jsonPrimitive?.contentOrNull
        else -> el.jsonPrimitive.contentOrNull
    }
    name?.takeIf { it.isNotBlank() }
} ?: emptyList()

/** Parses a single registration JsonObject into a [Registration]. Returns null for malformed input. */
fun parseRegistrationFromJson(o: JsonObject): Registration? {
    val ridPrim = o["id"]?.jsonPrimitive
    val rid = ridPrim?.longOrNull ?: ridPrim?.contentOrNull?.toLongOrNull()

    val parentRegIdPrim = o["parentRegistrationId"]?.jsonPrimitive
    val parentRegistrationId = parentRegIdPrim?.longOrNull ?: parentRegIdPrim?.contentOrNull?.toLongOrNull()

    val personObj = o["person"] as? JsonObject
    val person = personObj?.let { p ->
        val pidPrim = p["id"]?.jsonPrimitive
        val pid = pidPrim?.longOrNull ?: pidPrim?.contentOrNull?.toLongOrNull()
        Person(pid, p["name"]?.jsonPrimitive?.contentOrNull, p["firstName"]?.jsonPrimitive?.contentOrNull, p["lastName"]?.jsonPrimitive?.contentOrNull)
    }

    val coupleObj = o["couple"] as? JsonObject
    val couple = coupleObj?.let { c ->
        val cidPrim = c["id"]?.jsonPrimitive
        val cid = cidPrim?.longOrNull ?: cidPrim?.contentOrNull?.toLongOrNull()
        val man = (c["man"] as? JsonObject)?.let { m -> SimpleName(m["firstName"]?.jsonPrimitive?.contentOrNull, m["lastName"]?.jsonPrimitive?.contentOrNull) }
        val woman = (c["woman"] as? JsonObject)?.let { w -> SimpleName(w["firstName"]?.jsonPrimitive?.contentOrNull, w["lastName"]?.jsonPrimitive?.contentOrNull) }
        Couple(cid, man, woman)
    }

    return Registration(rid, person, couple, parentRegistrationId)
}

/** Parses all registration objects in a [JsonArray] using [parseRegistrationFromJson]. */
fun parseRegistrationsFromJson(arr: JsonArray): List<Registration> =
    arr.mapNotNull { (it as? JsonObject)?.let(::parseRegistrationFromJson) }

/** Reads a GraphQL `[TrainingDiscipline]` value into its raw enum names, dropping blanks and nulls. */
fun parseDisciplines(el: kotlinx.serialization.json.JsonElement?): List<String> =
    (el as? kotlinx.serialization.json.JsonArray)
        ?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { p -> p.isString }?.content?.trim()?.takeIf { s -> s.isNotEmpty() } }
        ?.distinct()
        ?: emptyList()

/** Localized name of a raw `TrainingDiscipline`; unknown values come back as they are. */
fun disciplineLabel(raw: String): String {
    val s = com.tkolymp.shared.language.AppStrings.current.events
    return when (raw.uppercase()) {
        "STANDARD" -> s.disciplineStandard
        "LATIN" -> s.disciplineLatin
        "CONDITIONING" -> s.disciplineConditioning
        else -> raw
    }
}
