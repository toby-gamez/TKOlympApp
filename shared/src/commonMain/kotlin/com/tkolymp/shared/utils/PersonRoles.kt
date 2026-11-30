package com.tkolymp.shared.utils

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** `TenantRole` values of the API's `Person.roles`. */
private const val ROLE_TRAINER = "TRAINER"
private const val ROLE_ADMINISTRATOR = "ADMINISTRATOR"

/** Whether this `person` object is a current trainer; null when it carries neither roles nor the old flag. */
fun JsonObject.isTrainerPerson(): Boolean? = hasRole(ROLE_TRAINER) ?: bool("isTrainer")

/** Whether this `person` object is a current administrator; null when it carries neither roles nor the old flag. */
fun JsonObject.isAdminPerson(): Boolean? = hasRole(ROLE_ADMINISTRATOR) ?: bool("isAdmin")

private fun JsonObject.hasRole(role: String): Boolean? =
    (this["roles"] as? JsonArray)?.any { (it as? JsonPrimitive)?.contentOrNull == role }
