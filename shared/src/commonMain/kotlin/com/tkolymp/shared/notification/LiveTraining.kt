package com.tkolymp.shared.notification

import com.tkolymp.shared.event.EventInstance
import com.tkolymp.shared.event.EventType
import com.tkolymp.shared.event.toEventType
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.utils.systemTimeZone
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** One training that can be counted down as a live status shortly before it starts. */
@Serializable
data class LiveTraining(
    val instanceId: Long,
    val eventId: Long,
    val title: String,
    val location: String?,
    val trainer: String?,
    val startEpochMs: Long
) {
    val showAtEpochMs: Long get() = startEpochMs - LEAD.inWholeMilliseconds

    /** When the notification disappears: just late enough for the full bar to be seen. */
    val hideAtEpochMs: Long get() = startEpochMs + LINGER.inWholeMilliseconds

    /** Elapsed part of the countdown, 0..100; full exactly at the start. */
    fun progressPercent(nowMs: Long): Int =
        ((nowMs - showAtEpochMs) * 100 / LEAD.inWholeMilliseconds).coerceIn(0, 100).toInt()

    /** The next moment after [nowMs] at which the status has to be redrawn, null when none is left. */
    fun nextUpdateEpochMs(nowMs: Long): Long? {
        if (nowMs < showAtEpochMs) return showAtEpochMs
        val step = PROGRESS_STEP.inWholeMilliseconds
        val next = showAtEpochMs + ((nowMs - showAtEpochMs) / step + 1) * step
        return next.takeIf { it <= startEpochMs }
    }

    /** Left out when it already is the title. */
    val trainerIfNotTitle: String? get() = trainer?.takeIf { it != title }

    /** "Starts at 17:00" in the app's language, which may differ from the device's. */
    fun startsAtLabel(zone: TimeZone = systemTimeZone()): String {
        val local = Instant.fromEpochMilliseconds(startEpochMs).toLocalDateTime(zone)
        val time = "${local.hour}:${local.minute.toString().padStart(2, '0')}"
        return AppStrings.current.notifications.liveTrainingStartsAt.replace("{0}", time)
    }

    companion object {
        /** Live Updates are meant for what is happening now, so nothing is shown earlier than this. */
        val LEAD = 5.minutes
        val PROGRESS_STEP = 15.seconds
        val LINGER = 5.seconds
        /** Only this far ahead is planned; every later app or widget refresh moves the window. */
        val HORIZON = 14.days

        /**
         * Updates [stored] with a fresh fetch of the user's own events. A fetch covers only a date range, so
         * stored trainings outside it are kept; inside it the fetch wins (cancelled and removed ones drop out).
         */
        fun merge(stored: List<LiveTraining>, fetched: List<EventInstance>, now: Instant): List<LiveTraining> {
            val fetchedIds = fetched.map { it.id }.toSet()
            val starts = fetched.mapNotNull { parse(it.since) }
            // An empty answer says nothing about any range, so it removes nothing.
            val range = if (starts.isEmpty()) null else starts.min()..starts.max()
            val kept = stored.filter {
                it.instanceId !in fetchedIds && (range == null || it.startEpochMs !in range)
            }
            val nowMs = now.toEpochMilliseconds()
            val horizonMs = (now + HORIZON).toEpochMilliseconds()
            return (kept + fetched.mapNotNull(::from))
                .filter { it.startEpochMs > nowMs && it.startEpochMs <= horizonMs }
                .distinctBy { it.instanceId }
                .sortedBy { it.startEpochMs }
        }

        private fun from(instance: EventInstance): LiveTraining? {
            if (instance.isCancelled) return null
            val event = instance.event ?: return null
            val type = event.type.toEventType()
            if (type != EventType.LESSON && type != EventType.GROUP) return null
            val start = parse(instance.since) ?: return null
            val trainer = event.eventTrainersList.joinToString(", ").takeIf { it.isNotBlank() }
            return LiveTraining(
                instanceId = instance.id,
                eventId = event.id ?: instance.id,
                title = event.name?.takeIf { it.isNotBlank() }
                    ?: trainer
                    ?: AppStrings.current.events.eventTypeLesson.replaceFirstChar { it.titlecase() },
                location = event.location?.name?.takeIf { it.isNotBlank() }
                    ?: event.locationText?.takeIf { it.isNotBlank() },
                trainer = trainer,
                startEpochMs = start
            )
        }

        private fun parse(iso: String?): Long? =
            iso?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() }
    }
}
