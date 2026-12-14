package com.tkolymp.shared.people

import androidx.compose.runtime.Immutable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** A training/event the person or couple attended (registration with ATTENDED status). */
@Immutable
data class AttendedEvent(
    val eventId: String,
    val name: String?,
    val type: String?,
    /** ISO datetime of the event start. */
    val since: String,
    val trainer: String? = null,
    val place: String? = null,
    /** Hex colour of the first target cohort; null for events without one. */
    val cohortColor: String? = null
)

/**
 * Parses a PersonAttendedEvents (`root = "person"`) or CoupleAttendedEvents (`root = "couple"`) response;
 * newest first, cancelled events and duplicates dropped.
 */
fun parseAttendedEvents(el: JsonElement, root: String = "person"): List<AttendedEvent> {
    val nodes = (((el as? JsonObject)?.get("data") as? JsonObject)?.get(root) as? JsonObject)
        ?.get("eventRegistrations")?.let { it as? JsonObject }
        ?.get("nodes") as? JsonArray ?: return emptyList()
    return nodes.mapNotNull { n ->
        val ev = (n as? JsonObject)?.get("event") as? JsonObject ?: return@mapNotNull null
        if ((ev["isCancelled"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull == "true") return@mapNotNull null
        val id = ev["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
        val since = ev["since"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val trainer = (ev["trainersList"] as? JsonArray)?.mapNotNull {
            (((it as? JsonObject)?.get("person") as? JsonObject)?.get("name") as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.takeIf { n -> n.isNotBlank() }
        }?.joinToString(", ")?.ifBlank { null }
        val place = (ev["locationText"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        val cohortColor = (((ev["targetCohortsList"] as? JsonArray)?.firstOrNull() as? JsonObject)?.get("cohort") as? JsonObject)
            ?.get("colorRgb")?.let { it as? kotlinx.serialization.json.JsonPrimitive }?.contentOrNull?.takeIf { it.isNotBlank() }
        AttendedEvent(id, ev["name"]?.jsonPrimitive?.contentOrNull, ev["type"]?.jsonPrimitive?.contentOrNull, since, trainer, place, cohortColor)
    }.distinctBy { it.eventId }.sortedByDescending { it.since }
}
