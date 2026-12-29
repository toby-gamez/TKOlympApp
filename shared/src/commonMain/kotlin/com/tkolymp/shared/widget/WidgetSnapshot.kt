package com.tkolymp.shared.widget

import com.tkolymp.shared.people.activeCohorts
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.calendar.CalendarUtils
import com.tkolymp.shared.event.EventInstance
import com.tkolymp.shared.event.EventType
import com.tkolymp.shared.event.firstTrainerOrEmpty
import com.tkolymp.shared.event.toEventType
import com.tkolymp.shared.json.AppJson
import com.tkolymp.shared.json.AppJsonWithDefaults
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.language.CompetitionStrings
import com.tkolymp.shared.notification.LiveTraining
import com.tkolymp.shared.people.Person
import com.tkolymp.shared.utils.daysUntilNextBirthday
import com.tkolymp.shared.utils.turningAgeOnNextBirthday
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.todayIn
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Clock
import kotlin.time.Instant
import com.tkolymp.shared.utils.systemTimeZone

/**
 * Everything the iOS home-screen widgets show, written by the app into the shared App Group container
 * and read by the WidgetKit extension (which has no Kotlin, network or token of its own). Strings are
 * already localized; dates stay raw so the widget can count days and drop past slots on its own.
 * Keep field names in sync with `iosApp/TKOlympWidgets/WidgetSnapshot.swift`.
 */
@Serializable
data class WidgetSnapshot(
    val version: Int = 1,
    val generatedAtEpochMs: Long,
    val loggedIn: Boolean,
    val accentLight: String? = null,
    val accentDark: String? = null,
    val strings: WidgetSnapshotStrings,
    val events: List<WidgetSnapshotEvent> = emptyList(),
    val nearest: WidgetSnapshotNearest? = null,
    val birthdays: List<WidgetSnapshotBirthday> = emptyList(),
    val competition: WidgetSnapshotCompetition? = null,
    val toolbox: List<WidgetSnapshotToolboxItem> = emptyList(),
    /** My next trainings the widget can start a live countdown for, soonest first. */
    val countdowns: List<WidgetSnapshotCountdown> = emptyList(),
)

@Serializable
data class WidgetSnapshotStrings(
    val myTrainings: String,
    val notLoggedIn: String,
    val noUpcomingEvents: String,
    val myNearestEvent: String,
    val noNearestEvent: String,
    val birthdays: String,
    val noUpcomingBirthdays: String,
    val nearestCompetition: String,
    val noUpcomingCompetition: String,
    val turns: String,
    val today: String,
    val tomorrow: String,
    /** Contains `%d`. */
    val inXDays: String,
    val daysAway: String,
    val dayAway: String,
    // Defaults: a snapshot written by an older version doesn't have these.
    val startCountdown: String = "",
    val stopCountdown: String = "",
    val previousTrainings: String = "",
    val nextTrainings: String = "",
)

/** One row of "My trainings": lessons grouped by trainer, other events by event (same as Android). */
@Serializable
data class WidgetSnapshotEvent(
    val title: String,
    /** `#RRGGBB`, or null for a lesson (neutral bar). */
    val colorRgb: String? = null,
    val location: String? = null,
    val slotsEpochMs: List<Long>,
    val route: String,
)

@Serializable
data class WidgetSnapshotNearest(
    /** `yyyy-MM-dd` of the nearest day that has my events. */
    val date: String,
    val title: String,
    val colorRgb: String? = null,
    val location: String? = null,
    val firstSlotEpochMs: Long? = null,
    val route: String,
)

@Serializable
data class WidgetSnapshotBirthday(
    val name: String,
    val colorRgb: String? = null,
    /** `yyyy-MM-dd` of the next birthday. */
    val nextBirthday: String,
    val age: Int,
)

@Serializable
data class WidgetSnapshotCompetition(
    val name: String,
    /** `yyyy-MM-dd`. */
    val date: String,
    val meta: String? = null,
)

@Serializable
data class WidgetSnapshotToolboxItem(
    /** Matches the Swift `ToolboxItem` raw value (and Android `ToolboxItemId`). */
    val id: String,
    val label: String,
    val route: String,
)

/** What the live countdown (iOS Live Activity) shows; same source as [LiveTraining]. */
@Serializable
data class WidgetSnapshotCountdown(
    val instanceId: Long,
    val eventId: Long,
    val title: String,
    val location: String? = null,
    val trainer: String? = null,
    val startEpochMs: Long,
    /** "Starts at 17:00". */
    val status: String,
)

object WidgetSnapshotBuilder {

    fun strings(): WidgetSnapshotStrings {
        val s = AppStrings.current
        return WidgetSnapshotStrings(
            myTrainings = s.widget.myTrainings,
            notLoggedIn = s.widget.notLoggedIn,
            noUpcomingEvents = s.widget.noUpcomingEvents,
            myNearestEvent = s.widget.myNearestEvent,
            noNearestEvent = s.widget.noNearestEvent,
            birthdays = s.profile.birthdays,
            noUpcomingBirthdays = s.widget.noUpcomingBirthdays,
            nearestCompetition = s.competition.nearestCompetition,
            noUpcomingCompetition = s.competition.noUpcoming,
            turns = s.widget.turns,
            today = s.widget.todayLabel,
            tomorrow = s.widget.tomorrowLabel,
            inXDays = s.widget.inXDays,
            daysAway = s.widget.daysAway,
            dayAway = s.widget.dayAway,
            startCountdown = s.widget.startCountdown,
            stopCountdown = s.widget.stopCountdown,
            previousTrainings = s.widget.previousTrainings,
            nextTrainings = s.widget.nextTrainings,
        )
    }

    /** Same items and routes as Android `ToolboxWidgetConfig.catalog()`. */
    fun toolbox(): List<WidgetSnapshotToolboxItem> {
        val nav = AppStrings.current.navigation
        return listOf(
            WidgetSnapshotToolboxItem("OVERVIEW", nav.overview, "overview"),
            WidgetSnapshotToolboxItem("CALENDAR", nav.calendar, "calendar"),
            WidgetSnapshotToolboxItem("BOARD", nav.board, "board"),
            WidgetSnapshotToolboxItem("EVENTS", nav.events, "events"),
            WidgetSnapshotToolboxItem("COMPETITIONS", AppStrings.current.competition.competitions, "organization/csts"),
            WidgetSnapshotToolboxItem("PROFILE", nav.profile, "other"),
        )
    }

    fun loggedOut(accentLight: String? = null, accentDark: String? = null) = WidgetSnapshot(
        generatedAtEpochMs = Clock.System.now().toEpochMilliseconds(),
        loggedIn = false,
        accentLight = accentLight,
        accentDark = accentDark,
        strings = strings(),
        toolbox = toolbox(),
    )

    /**
     * Builds a fresh snapshot from the services (cache/offline copy where the services fall back to it).
     * [previous] fills in a section whose fetch failed, so a flaky network doesn't blank a widget.
     * With [includeSlowSections] false, birthdays and the nearest competition are copied from [previous] instead of
     * fetched (birthdays need the whole member list); only the user's own events are fetched. Ignored without a
     * logged-in [previous].
     */
    suspend fun build(
        previous: WidgetSnapshot?,
        accentLight: String?,
        accentDark: String?,
        includeSlowSections: Boolean = true,
    ): WidgetSnapshot {
        val loggedIn = try { ServiceLocator.authService.hasToken() } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
        if (!loggedIn) return loggedOut(accentLight, accentDark)
        val keep = previous?.takeIf { it.loggedIn }
        val mine = attempt { upcoming() }
        if (!includeSlowSections && keep != null) {
            return keep.copy(
                generatedAtEpochMs = Clock.System.now().toEpochMilliseconds(),
                accentLight = accentLight,
                accentDark = accentDark,
                strings = strings(),
                events = mine?.events ?: keep.events,
                countdowns = mine?.countdowns ?: keep.countdowns,
                nearest = attempt { Fetched(nearestDay()) }.let { if (it != null) it.value else keep.nearest },
                toolbox = toolbox(),
            )
        }
        return WidgetSnapshot(
            generatedAtEpochMs = Clock.System.now().toEpochMilliseconds(),
            loggedIn = true,
            accentLight = accentLight,
            accentDark = accentDark,
            strings = strings(),
            events = mine?.events ?: keep?.events.orEmpty(),
            countdowns = mine?.countdowns ?: keep?.countdowns.orEmpty(),
            nearest = attempt { Fetched(nearestDay()) }.let { if (it != null) it.value else keep?.nearest },
            birthdays = attempt { birthdays() } ?: keep?.birthdays.orEmpty(),
            competition = attempt { Fetched(competition()) }.let { if (it != null) it.value else keep?.competition },
            toolbox = toolbox(),
        )
    }

    fun encode(snapshot: WidgetSnapshot): String = AppJsonWithDefaults.encodeToString(WidgetSnapshot.serializer(), snapshot)

    /** True when the widgets would show the same: everything but the generation time is equal. */
    fun sameContent(a: WidgetSnapshot?, b: WidgetSnapshot?): Boolean =
        a != null && b != null && a.copy(generatedAtEpochMs = 0) == b.copy(generatedAtEpochMs = 0)

    fun decode(raw: String): WidgetSnapshot? =
        try { AppJson.decodeFromString(WidgetSnapshot.serializer(), raw) } catch (_: Exception) { null }

    // ---- sections (ported from androidMain widget/WidgetDataProvider) ----

    /** A fetch that succeeded, possibly with "nothing upcoming" (null), as opposed to one that failed. */
    private class Fetched<T>(val value: T)

    private suspend fun <T> attempt(block: suspend () -> T): T? =
        try { block() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    private fun isLesson(inst: EventInstance): Boolean =
        inst.event?.type?.toEventType() == EventType.LESSON &&
            !inst.event?.eventTrainersList?.firstOrNull().isNullOrBlank()

    private fun eventRoute(eventId: Long?, instanceId: Long?): String =
        if (eventId == null) "calendar" else "event/$eventId" + if (instanceId != null) "?instanceId=$instanceId" else ""

    private class Upcoming(val events: List<WidgetSnapshotEvent>, val countdowns: List<WidgetSnapshotCountdown>)

    /** The soonest [limit] of [instances] that can be counted down (lessons and group trainings). */
    internal fun countdowns(instances: List<EventInstance>, now: Instant, limit: Int = 10): List<WidgetSnapshotCountdown> =
        LiveTraining.merge(emptyList(), instances, now).take(limit).map { t ->
            WidgetSnapshotCountdown(
                instanceId = t.instanceId,
                eventId = t.eventId,
                title = t.title,
                location = t.location,
                trainer = t.trainerIfNotTitle,
                startEpochMs = t.startEpochMs,
                status = t.startsAtLabel(),
            )
        }

    private suspend fun upcoming(limit: Int = 10): Upcoming {
        val tz = systemTimeZone()
        val today = Clock.System.todayIn(tz)
        val personId = ServiceLocator.userService.getCachedPersonId()
        val coupleIds = ServiceLocator.userService.getCachedCoupleIds()
        val grouped = ServiceLocator.eventService.fetchEventsGroupedByDay(
            startRangeIso = "${today}T00:00:00Z",
            endRangeIso = "${today.plus(14, DateTimeUnit.DAY)}T23:59:59Z",
            cacheNamespace = "widget",
        )
        val now = Clock.System.now()
        val all = grouped.values.flatten().mapNotNull { inst ->
            val te = CalendarUtils.eventInstanceToTimelineEvent(inst, personId, coupleIds) ?: return@mapNotNull null
            val start = te.startTime.toInstant(tz)
            if (te.isCancelled || !te.isMyEvent || start < now) return@mapNotNull null
            Triple(inst, te, start)
        }
        val lessons = all.filter { isLesson(it.first) }
            .groupBy { it.first.event.firstTrainerOrEmpty() }
            .map { (trainer, items) ->
                val sorted = items.sortedBy { it.third }
                val first = sorted.first()
                WidgetSnapshotEvent(
                    title = trainer,
                    colorRgb = null,
                    location = first.first.event?.locationText?.takeIf { it.isNotBlank() },
                    slotsEpochMs = sorted.map { it.third.toEpochMilliseconds() },
                    route = eventRoute(first.second.eventId, first.first.id),
                )
            }
        val others = all.filterNot { isLesson(it.first) }
            .groupBy { it.second.eventId ?: it.second.id }
            .map { (_, items) ->
                val sorted = items.sortedBy { it.third }
                val first = sorted.first()
                WidgetSnapshotEvent(
                    title = first.second.title,
                    colorRgb = first.second.colorRgb,
                    location = first.first.event?.locationText?.takeIf { it.isNotBlank() },
                    slotsEpochMs = sorted.map { it.third.toEpochMilliseconds() },
                    route = eventRoute(first.second.eventId, first.first.id),
                )
            }
        return Upcoming(
            events = (lessons + others).sortedBy { it.slotsEpochMs.first() }.take(limit),
            countdowns = countdowns(all.map { it.first }, now),
        )
    }

    private suspend fun nearestDay(): WidgetSnapshotNearest? {
        val tz = systemTimeZone()
        val today = Clock.System.todayIn(tz)
        val todayString = today.toString()
        val personId = ServiceLocator.userService.getCachedPersonId()
        val coupleIds = ServiceLocator.userService.getCachedCoupleIds()
        val grouped = ServiceLocator.eventService.fetchEventsGroupedByDay(
            startRangeIso = "${today}T00:00:00Z",
            endRangeIso = "${today.plus(365, DateTimeUnit.DAY)}T23:59:59Z",
            onlyMine = true,
            cacheNamespace = "widget_nearest",
        )
        val now = Clock.System.now()
        // Same day selection as OverviewViewModel / the Android widget (cancelled events are not filtered).
        val byDay = grouped.values.flatten()
            .sortedBy { it.since ?: it.updatedAt ?: "" }
            .groupBy { inst -> (inst.since ?: inst.until ?: inst.updatedAt ?: "").let { s -> s.substringBefore('T').ifEmpty { s } } }
        val keys = byDay.keys.sorted()
        val selected = when {
            keys.isEmpty() -> null
            todayString in keys && byDay[todayString].orEmpty().any { inst ->
                val t = inst.until ?: inst.since ?: inst.updatedAt ?: ""
                (try { Instant.parse(t) } catch (_: Exception) { null })?.let { it > now } == true
            } -> todayString
            else -> keys.find { it > todayString } ?: keys.firstOrNull()
        } ?: return null

        val day = byDay[selected].orEmpty()
        val lessons = day.filter { isLesson(it) }
        val first: WidgetSnapshotNearest? = lessons
            .groupBy { it.event.firstTrainerOrEmpty() }
            .map { (trainer, insts) ->
                val f = insts.sortedBy { it.since }.first()
                WidgetSnapshotNearest(
                    date = selected,
                    title = trainer,
                    colorRgb = null,
                    location = f.event?.locationText?.takeIf { it.isNotBlank() },
                    firstSlotEpochMs = f.since?.let { s -> try { Instant.parse(s).toEpochMilliseconds() } catch (_: Exception) { null } },
                    route = eventRoute(f.event?.id, f.id),
                )
            }
            .firstOrNull()
            ?: (day - lessons.toSet()).sortedBy { it.since }.firstOrNull()?.let { inst ->
                val te = CalendarUtils.eventInstanceToTimelineEvent(inst, personId, coupleIds)
                WidgetSnapshotNearest(
                    date = selected,
                    title = te?.title ?: inst.event?.name ?: "",
                    colorRgb = te?.colorRgb,
                    location = inst.event?.locationText?.takeIf { it.isNotBlank() },
                    firstSlotEpochMs = inst.since?.let { s -> try { Instant.parse(s).toEpochMilliseconds() } catch (_: Exception) { null } },
                    route = eventRoute(te?.eventId ?: inst.event?.id, inst.id),
                )
            }
        return first
    }

    private suspend fun birthdays(limit: Int = 10): List<WidgetSnapshotBirthday> {
        val today = Clock.System.todayIn(systemTimeZone())
        val people = ServiceLocator.peopleService.fetchPeople().ifEmpty { offlinePeople() }
        return people.mapNotNull { person ->
            val days = daysUntilNextBirthday(person.birthDate)
            if (days > 30) return@mapNotNull null
            val age = turningAgeOnNextBirthday(person.birthDate) ?: return@mapNotNull null
            val name = listOfNotNull(person.firstName, person.lastName).joinToString(" ").ifBlank { return@mapNotNull null }
            days to WidgetSnapshotBirthday(
                name = name,
                colorRgb = person.cohortMembershipsList.activeCohorts().firstOrNull()?.colorRgb,
                nextBirthday = today.plus(days, DateTimeUnit.DAY).toString(),
                age = age,
            )
        }.sortedBy { it.first }.take(limit).map { it.second }
    }

    private suspend fun offlinePeople(): List<Person> {
        val raw = try { ServiceLocator.offlineSyncManager.loadPeople() } catch (_: Exception) { null } ?: return emptyList()
        return try {
            AppJson.parseToJsonElement(raw).jsonArray.mapNotNull { el ->
                val jo = el as? JsonObject ?: return@mapNotNull null
                fun str(key: String) = jo[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val id = str("id") ?: return@mapNotNull null
                Person(id, str("firstName"), str("lastName"), str("prefixTitle"), str("suffixTitle"), str("birthDate"), emptyList())
            }
        } catch (_: Exception) { emptyList() }
    }

    private suspend fun competition(): WidgetSnapshotCompetition? {
        val c = ServiceLocator.competitionService.getNearestUpcoming(pPersonIds = null) ?: return null
        val type = c.competitionType?.let { CompetitionStrings().formatType(it) }?.ifBlank { null } ?: c.category?.name
        return WidgetSnapshotCompetition(
            name = c.eventName ?: return null,
            date = c.competitionDate.take(10),
            meta = listOfNotNull(c.eventLocation, type).joinToString(" · ").ifBlank { null },
        )
    }
}
