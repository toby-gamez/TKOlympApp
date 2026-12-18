package com.tkolymp.shared.notification

import com.tkolymp.shared.language.AppStrings
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Instant
import com.tkolymp.shared.utils.systemTimeZone

/**
 * ActivityKit is Swift-only, so the plan crosses to Swift as JSON (iosApp/iosApp/LiveTrainingActivities.swift,
 * installed through composeApp's `LiveActivities`). Keep the field names in sync with `LiveTrainingPlan` there.
 */
object LiveActivityBridge {
    var sync: ((String) -> Unit)? = null

    @Serializable
    internal data class Plan(val trainings: List<Item>)

    @Serializable
    internal data class Item(
        val instanceId: Long,
        val eventId: Long,
        val title: String,
        val location: String?,
        val trainer: String?,
        val showAtEpochMs: Long,
        val startEpochMs: Long,
        /** "Starts at 17:00" in the app's language, which may differ from the device's. */
        val status: String
    )

    private val json = Json { encodeDefaults = true }

    internal fun payload(trainings: List<LiveTraining>): String {
        val template = AppStrings.current.notifications.liveTrainingStartsAt
        val zone = systemTimeZone()
        return json.encodeToString(Plan.serializer(), Plan(trainings.map { t ->
            val local = Instant.fromEpochMilliseconds(t.startEpochMs).toLocalDateTime(zone)
            val time = "${local.hour}:${local.minute.toString().padStart(2, '0')}"
            Item(
                instanceId = t.instanceId,
                eventId = t.eventId,
                title = t.title,
                location = t.location,
                // Left out when it already is the title, as on Android.
                trainer = t.trainer?.takeIf { it != t.title },
                showAtEpochMs = t.showAtEpochMs,
                startEpochMs = t.startEpochMs,
                status = template.replace("{0}", time)
            )
        }))
    }

    internal fun send(trainings: List<LiveTraining>) {
        val target = sync ?: return
        target(payload(trainings))
    }
}
