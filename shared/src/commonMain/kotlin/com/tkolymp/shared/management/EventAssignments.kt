package com.tkolymp.shared.management

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlin.time.Instant

/** Trainers and groups added to or taken off an event; applied to other dates as a change, not as a replacement. */
data class AssignmentChange(
    val addedTrainers: Set<String> = emptySet(),
    val removedTrainers: Set<String> = emptySet(),
    val addedCohorts: Set<String> = emptySet(),
    val removedCohorts: Set<String> = emptySet(),
) {
    val isEmpty: Boolean get() = addedTrainers.isEmpty() && removedTrainers.isEmpty() && addedCohorts.isEmpty() && removedCohorts.isEmpty()

    companion object {
        fun between(before: EventDraft, after: EventDraft) = AssignmentChange(
            addedTrainers = after.trainerPersonIds.toSet() - before.trainerPersonIds.toSet(),
            removedTrainers = before.trainerPersonIds.toSet() - after.trainerPersonIds.toSet(),
            addedCohorts = after.cohortIds.toSet() - before.cohortIds.toSet(),
            removedCohorts = before.cohortIds.toSet() - after.cohortIds.toSet(),
        )
    }
}

/**
 * Trainers and groups of an existing event can only be changed by `saveEvents`, which takes the whole event including
 * its registrations. This builds the same input as the club's web form: everything is sent back as it was read, and
 * registrations follow the groups (members of an added group are signed up, those who came only through a removed group
 * are left out). Individual registrations always stay.
 */
internal object EventAssignments {
    private data class Registration(val personId: String?, val coupleId: String?, val cohortIds: List<String>)

    fun variables(data: JsonObject, change: AssignmentChange, now: Instant): JsonObject {
        val event = data["event"] as? JsonObject ?: throw IllegalStateException("event missing in the response")
        // Without the list the save would sign everyone out, so an incomplete answer must not get any further.
        val registrations = event["registrationsList"] as? JsonArray ?: throw IllegalStateException("registrationsList missing in the response")
        val memberships = ((data["getCurrentTenant"] as? JsonObject)?.get("cohortsList") as? JsonArray)
            ?: throw IllegalStateException("cohortsList missing in the response")
        val oldCohorts = event.list("targetCohortsList").mapNotNull { it.str("cohortId") }
        val cohorts = (oldCohorts - change.removedCohorts + change.addedCohorts).distinct()
        val trainers = event.list("eventTrainersList")
            .filter { it.str("personId") !in change.removedTrainers }
            .map { it.str("personId") to (it["lessonsOffered"] ?: JsonNull) }
        val newTrainers = (change.addedTrainers - trainers.mapNotNull { it.first }.toSet()).map { it to (JsonNull as JsonElement) }

        return buildJsonObject {
            put("input", buildJsonObject {
                put("details", buildJsonObject {
                    for (key in listOf(
                        "parentId", "name", "type", "disciplines", "locationId", "locationText", "capacity", "capacityUnit",
                        "isVisible", "isPublic", "hasPublicDetails", "enableNotes",
                    )) put(key, event[key] ?: JsonNull)
                    put("registrationPeriod", event["registrationPeriod"] ?: JsonNull)
                })
                put("events", buildJsonArray {
                    add(buildJsonObject {
                        for (key in listOf("id", "since", "until", "isCancelled")) put(key, event[key] ?: JsonNull)
                        put("registrations", buildJsonArray {
                            registrationsAfter(event, registrations, memberships, oldCohorts, change, now).forEach { r ->
                                add(buildJsonObject {
                                    put("personId", r.personId)
                                    put("coupleId", r.coupleId)
                                    put("isCancelled", false)
                                    put("targetCohortId", r.cohortIds.firstOrNull())
                                })
                            }
                        })
                    })
                })
                put("trainers", buildJsonArray {
                    (trainers + newTrainers).forEach { (personId, lessons) ->
                        add(buildJsonObject { put("personId", personId); put("lessonsOffered", lessons) })
                    }
                })
                put("cohortIds", buildJsonArray { cohorts.forEach { add(JsonPrimitive(it)) } })
            })
        }
    }

    private fun registrationsAfter(
        event: JsonObject, rows: JsonArray, cohortRows: JsonArray, oldCohorts: List<String>, change: AssignmentChange, now: Instant,
    ): List<Registration> {
        val cohortMembers = cohortRows.mapNotNull { it as? JsonObject }.associateBy({ it.str("id") }, { it.list("cohortMembershipsList") })
        // Who belonged to a group when a past event took place; ended memberships count there.
        val at = event.str("since")?.let(::instant)?.let { minOf(it, now) } ?: now
        val membersThen = oldCohorts.associateWith { id ->
            cohortMembers[id].orEmpty().filter { it.isValidAt(at) && (at < now || it.str("status") == "ACTIVE") }.mapNotNull { it.personId() }.toSet()
        }
        val current = rows.mapNotNull { it as? JsonObject }.map { r ->
            val person = r.str("personId")
            val cohorts = if (r.str("source") != "COHORT") emptyList()
            else oldCohorts.filter { it == r.str("targetCohortId") || person != null && person in membersThen.getValue(it) }
            Registration(person, r.str("coupleId"), cohorts)
        }
        val kept = current.mapNotNull { r ->
            val left = r.cohortIds - change.removedCohorts
            if (left.isEmpty() && r.cohortIds.isNotEmpty()) null else r.copy(cohortIds = left)
        }.toMutableList()
        val inCouples = rows.mapNotNull { (it as? JsonObject)?.get("couple") as? JsonObject }
            .flatMap { c -> listOf("man", "woman").mapNotNull { (c[it] as? JsonObject)?.str("id") } }.toSet()
        for (cohort in change.addedCohorts - oldCohorts.toSet()) {
            cohortMembers[cohort].orEmpty().filter { it.str("status") == "ACTIVE" && it.isValidAt(now) }.mapNotNull { it.personId() }.distinct().forEach { person ->
                if (person in inCouples) return@forEach
                val i = kept.indexOfFirst { it.personId == person }
                when {
                    i < 0 -> kept += Registration(person, null, listOf(cohort))
                    kept[i].cohortIds.isNotEmpty() -> kept[i] = kept[i].copy(cohortIds = kept[i].cohortIds + cohort)
                }
            }
        }
        return kept
    }

    private fun JsonObject.isValidAt(at: Instant): Boolean {
        val since = str("since")?.let(::instant)
        val until = str("until")?.let(::instant)
        return (since == null || since <= at) && (until == null || until > at)
    }

    private fun JsonObject.personId() = (this["person"] as? JsonObject)?.str("id")
    private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.list(key: String) = (this[key] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    private fun instant(iso: String) = runCatching { Instant.parse(iso) }.getOrNull()
}
