package com.tkolymp.shared.people

import androidx.compose.runtime.Immutable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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
    val cohortColor: String? = null,
    /**
     * Who the event was with, set only when the viewed person trained it: other registered
     * people/couples (e.g. "Adam Bílý" or "Adam Bílý – Eva Nová"), comma-joined; null otherwise.
     */
    val attendees: String? = null
)

private fun JsonObject.str(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

private fun JsonObject.fullName(): String? =
    listOfNotNull(str("firstName"), str("lastName")).joinToString(" ").ifBlank { null }

/** Names of the event's registrants other than [personId], or null when there are none. */
private fun otherAttendees(ev: JsonObject, personId: String): String? {
    val regs = ev["registrationsList"] as? JsonArray ?: return null
    return regs.mapNotNull { r ->
        val reg = r as? JsonObject ?: return@mapNotNull null
        val person = reg["person"] as? JsonObject
        val couple = reg["couple"] as? JsonObject
        when {
            person != null -> person.takeIf { it.str("id") != personId }?.fullName()
            couple != null -> {
                val man = couple["man"] as? JsonObject
                val woman = couple["woman"] as? JsonObject
                if (man?.str("id") == personId || woman?.str("id") == personId) null
                else listOfNotNull(man?.fullName(), woman?.fullName()).joinToString(" – ").ifBlank { null }
            }
            else -> null
        }
    }.distinct().joinToString(", ").ifBlank { null }
}

/**
 * Parses a PersonAttendedEvents (`root = "person"`) or CoupleAttendedEvents (`root = "couple"`) response; newest first, cancelled events and duplicates dropped.
 * When [personId] is one of an event's trainers, [AttendedEvent.attendees] lists who it was with.
 */
fun parseAttendedEvents(el: JsonElement, personId: String? = null, root: String = "person"): List<AttendedEvent> {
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
        val isTrainer = personId != null && (ev["trainersList"] as? JsonArray)?.any {
            ((it as? JsonObject)?.get("person") as? JsonObject)?.str("id") == personId
        } == true
        val attendees = if (isTrainer) otherAttendees(ev, personId!!) else null
        AttendedEvent(id, ev["name"]?.jsonPrimitive?.contentOrNull, ev["type"]?.jsonPrimitive?.contentOrNull, since, trainer, place, cohortColor, attendees)
    }.distinctBy { it.eventId }.sortedByDescending { it.since }
}
