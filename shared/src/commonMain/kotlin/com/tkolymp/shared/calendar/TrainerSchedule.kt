package com.tkolymp.shared.calendar

import com.tkolymp.shared.event.EventInstance
import com.tkolymp.shared.event.EventType
import com.tkolymp.shared.event.firstTrainerOrEmpty
import com.tkolymp.shared.event.toEventType
import com.tkolymp.shared.utils.parseToLocal

/**
 * A lesson that belongs on a trainer card: a lesson with a named trainer. Lessons without a trainer go
 * with the other events, so no nameless trainer card (or trainer filter named after an event) appears.
 */
fun isTrainerLesson(inst: EventInstance): Boolean =
    inst.event?.type?.toEventType() == EventType.LESSON && inst.event.firstTrainerOrEmpty().isNotBlank()

/** One trainer's lessons on a day, with what the trainer card's summary line shows. */
data class TrainerLessons(
    val trainer: String,
    val instances: List<EventInstance>,
    /** Place of the first lesson that names one. */
    val place: String?,
    /** Earliest start and latest end of the lessons (ISO strings as stored), for the time span. */
    val firstSince: String?,
    val lastUntil: String?
)

/** A day in the trainer view: events that are not trainer lessons, then one group per trainer. */
data class TrainerDaySchedule(val others: List<EventInstance>, val trainers: List<TrainerLessons>)

/** Splits [instances] for the trainer view, keeping their order within each group. */
fun groupByTrainer(instances: List<EventInstance>): TrainerDaySchedule {
    val (lessons, others) = instances.partition(::isTrainerLesson)
    val trainers = lessons.groupBy { it.event.firstTrainerOrEmpty() }.map { (trainer, list) ->
        TrainerLessons(
            trainer = trainer,
            instances = list,
            place = list.firstNotNullOfOrNull { inst ->
                inst.event?.locationText?.takeIf(String::isNotBlank) ?: inst.event?.location?.name?.takeIf(String::isNotBlank)
            },
            firstSince = list.minWithOrNull(compareBy(nullsLast()) { parseToLocal(it.since) })?.since,
            lastUntil = list.maxWithOrNull(compareBy(nullsFirst()) { parseToLocal(it.until) })?.until
        )
    }
    return TrainerDaySchedule(others, trainers)
}
