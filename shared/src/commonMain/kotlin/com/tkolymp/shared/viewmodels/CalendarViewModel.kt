package com.tkolymp.shared.viewmodels

import androidx.lifecycle.ViewModel
import com.tkolymp.shared.Logger
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.event.EventInstance
import com.tkolymp.shared.calendar.isTrainerLesson
import com.tkolymp.shared.storage.OfflineDataStorage
import com.tkolymp.shared.personalevents.TrainingType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.datetime.todayIn
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Clock
import kotlin.time.Instant
import com.tkolymp.shared.event.firstTrainerOrEmpty
import com.tkolymp.shared.event.parseRegistrationsFromJson
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.json.AppJson
import com.tkolymp.shared.sync.OfflineKeys
import com.tkolymp.shared.utils.AppConstants
import com.tkolymp.shared.event.EventType
import com.tkolymp.shared.calendar.parseCalendarJson
import com.tkolymp.shared.competitions.Competition
import androidx.compose.runtime.Immutable
import com.tkolymp.shared.competitions.ICompetitionService
import com.tkolymp.shared.people.PeopleService
import com.tkolymp.shared.utils.systemTimeZone
import com.tkolymp.shared.utils.safeLong

@Immutable
data class CalendarState(
    val eventsByDay: Map<String, List<EventInstance>> = emptyMap(),
    val lessonsByTrainerByDay: Map<String, Map<String, List<EventInstance>>> = emptyMap(),
    val otherEventsByDay: Map<String, List<EventInstance>> = emptyMap(),
    val visibleDates: List<String> = emptyList(),
    val todayString: String = "",
    val tomorrowString: String = "",
    val myPersonId: String? = null,
    val myCoupleIds: List<String> = emptyList(),
    val isOffline: Boolean = false,
    val hasCancelledMineToShow: Boolean = false,
    val competitionsByDay: Map<String, List<Competition>> = emptyMap(),
    val birthdaysByDay: Map<String, List<BirthdayEntry>> = emptyMap(),
    override val isLoading: Boolean = false,
    override val error: AppError? = null
) : ViewModelState

/** Revisiting the already-loaded week within this window reuses the kept state instead of reloading. */
private const val FRESH_WINDOW_MS = 60_000L
private const val MAX_LOADED_WEEKS = 8

class CalendarViewModel(
    private val eventService: com.tkolymp.shared.event.IEventService = ServiceLocator.eventService,
    private val userService: com.tkolymp.shared.user.UserService = ServiceLocator.userService,
    private val cache: CacheService = ServiceLocator.cacheService,
    private val offlineDataStorage: OfflineDataStorage = ServiceLocator.offlineDataStorage,
    private val competitionService: ICompetitionService = ServiceLocator.competitionService,
    private val peopleService: PeopleService = ServiceLocator.peopleService
) : ViewModel() {
    private val _state = MutableStateFlow(CalendarState())
    val state: StateFlow<CalendarState> = _state.asStateFlow()

    private var lastWeekOffset: Int? = null
    private var lastWeekStart: kotlinx.datetime.LocalDate? = null
    private var lastOnlyMine: Boolean? = null
    private var lastLoadedAtMs: Long = 0L

    /** Events of one loaded week and filter, ready to show. */
    private class LoadedWeek(
        val weekStart: kotlinx.datetime.LocalDate,
        val onlyMine: Boolean,
        val eventsByDay: Map<String, List<EventInstance>>,
        val lessonsByTrainerByDay: Map<String, Map<String, List<EventInstance>>>,
        val otherEventsByDay: Map<String, List<EventInstance>>
    )

    /** Recently loaded weeks, newest last. Going back to one shows it at once while it is refreshed. */
    private var loadedWeeks: List<LoadedWeek> = emptyList()

    private fun isFresh(weekStart: kotlinx.datetime.LocalDate, onlyMine: Boolean, todayString: String): Boolean {
        val st = _state.value
        return lastWeekStart == weekStart && lastOnlyMine == onlyMine &&
            !st.isLoading && !st.isOffline && st.error == null && st.visibleDates.isNotEmpty() &&
            st.todayString == todayString &&
            Clock.System.now().toEpochMilliseconds() - lastLoadedAtMs < FRESH_WINDOW_MS
    }

    /**
     * @param skipIfFresh when true, a repeat call for the already-loaded week/tab shortly after a successful online
     * load is a no-op, so revisiting the screen shows the kept state instead of redoing the merge work.
     */
    suspend fun load(
        weekOffset: Int,
        onlyMine: Boolean,
        forceRefresh: Boolean = false,
        weekStartOverride: kotlinx.datetime.LocalDate? = null,
        skipIfFresh: Boolean = false
    ) {
        val today = Clock.System.todayIn(systemTimeZone())
        // Weeks always run Monday..Sunday; the screen selects today inside the current week.
        val weekStart = weekStartOverride ?: mondayOf(today).plus(weekOffset * 7, DateTimeUnit.DAY)
        val endDay = weekStart.plus(6, DateTimeUnit.DAY)
        val startIso = weekStart.toString() + "T00:00:00Z"
        val endIso = endDay.toString() + "T23:59:59Z"

        val visibleDates = buildList {
            var dd = weekStart
            while (dd <= endDay) { add(dd.toString()); dd = dd.plus(1, DateTimeUnit.DAY) }
        }
        val todayString = today.toString()
        val tomorrowString = today.plus(1, DateTimeUnit.DAY).toString()

        if (skipIfFresh && !forceRefresh && isFresh(weekStart, onlyMine, todayString)) return

        val isFirstLoad = lastWeekStart == null
        val weekChanged = weekStart != lastWeekStart
        val onlyMineChanged = onlyMine != lastOnlyMine
        // Only an explicit refresh drops the cached weeks; they expire on their own after a few minutes, and every
        // change of a registration or an event invalidates them.
        val shouldInvalidate = forceRefresh

        // Determine online status before touching state so we don't incorrectly clear isOffline.
        val isCurrentlyOnline = try { ServiceLocator.networkMonitor.isConnected() } catch (_: Exception) { true }

        // Tab switches clear stale data immediately (online) so the wrong tab's events don't
        // linger while the new tab's data loads. Pull-to-refresh keeps current data visible.
        val clearEvents = weekChanged || onlyMineChanged
        val known = if (clearEvents) loadedWeeks.firstOrNull { it.weekStart == weekStart && it.onlyMine == onlyMine } else null
        val showLoadingIndicator = forceRefresh || (known == null && (isFirstLoad || weekChanged || (onlyMineChanged && isCurrentlyOnline)))

        // preload cached user ids (used later in state)
        val pid = try { userService.getCachedPersonId() } catch (e: CancellationException) { throw e } catch (e: Exception) { Logger.d("CalendarViewModel", "getCachedPersonId failed: ${e.message}"); null }
        val cids = try { userService.getCachedCoupleIds() } catch (e: CancellationException) { throw e } catch (e: Exception) { Logger.d("CalendarViewModel", "getCachedCoupleIds failed: ${e.message}"); emptyList() }

        if (clearEvents) {
            competitionJob?.cancel()
            competitionsFor = null
            // Until this load finishes, the state belongs to no completed load: if it is cancelled by a quick return
            // to the previous week, that week must be loaded again, not taken for already shown.
            lastWeekStart = null
            lastOnlyMine = null
        }
        _state.value = _state.value.copy(
            isLoading = showLoadingIndicator,
            error = null,
            eventsByDay = if (clearEvents) known?.eventsByDay.orEmpty() else _state.value.eventsByDay,
            lessonsByTrainerByDay = if (clearEvents) known?.lessonsByTrainerByDay.orEmpty() else _state.value.lessonsByTrainerByDay,
            otherEventsByDay = if (clearEvents) known?.otherEventsByDay.orEmpty() else _state.value.otherEventsByDay,
            // Competitions of the previous tab/week must not linger under the new one.
            competitionsByDay = if (clearEvents) emptyMap() else _state.value.competitionsByDay,
            // The week itself is known up front, so the day strip stays put while events reload.
            visibleDates = visibleDates,
            // Only reset isOffline when we're about to do a fresh online load; preserve it otherwise
            // to avoid the screen-level offline cache flickering away and back.
            isOffline = if ((showLoadingIndicator || known != null) && isCurrentlyOnline) false else _state.value.isOffline
        )

        // If only the filter changed (My/All) and we're not forcing refresh, try offline bucket first —
        // but only when offline. When online the bucket summary omits eventRegistrationsList, which
        // makes all individual-lesson slots appear as "VOLNO" until the user manually refreshes.
        if (onlyMineChanged && !forceRefresh && !isCurrentlyOnline) {
            try {
                val bucket = loadOfflineBucket(onlyMine, weekStart, startIso, endIso)
                if (bucket != null) {
                    val parsed = try { mergePersonalEventsIntoMap(bucket, startIso, endIso) } catch (_: Exception) { bucket }
                        .let { expandMultiDayEvents(it, visibleDates) }
                    val (lessons, other) = splitEventMaps(parsed)
                    lastWeekStart = weekStart
                    lastOnlyMine = onlyMine
                    _state.value = _state.value.copy(
                        eventsByDay = parsed,
                        lessonsByTrainerByDay = lessons,
                        otherEventsByDay = other,
                        visibleDates = visibleDates,
                        todayString = todayString,
                        tomorrowString = tomorrowString,
                        myPersonId = pid,
                        myCoupleIds = cids,
                        isOffline = true,
                        isLoading = false
                    )
                    loadCompetitions(weekStart, endDay, onlyMine, pid)
                    return
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        }

        if (shouldInvalidate) {
            try {
                if (isCurrentlyOnline) {
                    cache.invalidatePrefix("calendar_")
                } else {
                    Logger.d("CalendarViewModel", "skipping cache invalidation: offline")
                }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { Logger.d("CalendarViewModel", "cache invalidation failed: ${e.message}") }
        }

        try {
            val map: Map<String, List<EventInstance>> = try {
                withContext(Dispatchers.Default) {
                    eventService.fetchEventsGroupedByDay(startIso, endIso, onlyMine, AppConstants.FETCH_LIMIT_WEEK, 0, null, cacheNamespace = "calendar_")
                }
            } catch (e: CancellationException) { throw e } catch (ex: Exception) {
                // offline fallback — personal events will be merged in the main flow below
                val bucket = loadOfflineBucket(onlyMine, weekStart, startIso, endIso)
                if (bucket != null) {
                    _state.value = _state.value.copy(isOffline = true)
                    bucket
                } else throw ex
            }

            // If the server returned an empty map (possible when offline but no exception thrown),
            // try to load the offline week summary saved by OfflineSyncManager.
            if (map.isEmpty()) {
                try {
                    val bucket = loadOfflineBucket(onlyMine, weekStart, startIso, endIso)
                    if (bucket != null) {
                        val (parsed, lessons, other) = withContext(Dispatchers.Default) {
                            val p = try { mergePersonalEventsIntoMap(bucket, startIso, endIso) } catch (_: Exception) { bucket }
                                .let { expandMultiDayEvents(it, visibleDates) }
                            val (l, o) = splitEventMaps(p)
                            Triple(p, l, o)
                        }
                        lastWeekStart = weekStart
                        lastOnlyMine = onlyMine
                        _state.value = _state.value.copy(
                            eventsByDay = parsed,
                            lessonsByTrainerByDay = lessons,
                            otherEventsByDay = other,
                            visibleDates = visibleDates,
                            todayString = todayString,
                            tomorrowString = tomorrowString,
                            myPersonId = pid,
                            myCoupleIds = cids,
                            isOffline = true,
                            isLoading = false
                        )
                        loadCompetitions(weekStart, endDay, onlyMine, pid)
                        return
                    }
                } catch (_: Exception) {}
                // If we reach here and the server map is empty and we have existing data,
                // avoid overwriting the current non-empty state with an empty result.
                // But still re-merge personal events so newly saved ones appear.
                if (map.isEmpty() && _state.value.eventsByDay.isNotEmpty() && !weekChanged && !onlyMineChanged && !forceRefresh) {
                    val currentMap = _state.value.eventsByDay
                    val (remerged, lessons, other) = withContext(Dispatchers.Default) {
                        val r = try { mergePersonalEventsIntoMap(currentMap, startIso, endIso) } catch (_: Exception) { currentMap }
                        val (l, o) = splitEventMaps(r)
                        Triple(r, l, o)
                    }
                    _state.value = _state.value.copy(
                        eventsByDay = remerged,
                        lessonsByTrainerByDay = lessons,
                        otherEventsByDay = other,
                        isLoading = false
                    )
                    loadCompetitions(weekStart, endDay, onlyMine, pid)
                    return
                }
            }

            // merge personal events into server map (or offline bucket from exception fallback)
            val (mergedMap, lessons, other) = withContext(Dispatchers.Default) {
                val m = try { mergePersonalEventsIntoMap(map, startIso, endIso) } catch (_: Exception) { map }
                    .let { expandMultiDayEvents(it, visibleDates) }
                val (l, o) = splitEventMaps(m)
                Triple(m, l, o)
            }

            lastWeekStart = weekStart
            lastOnlyMine = onlyMine
            lastLoadedAtMs = Clock.System.now().toEpochMilliseconds()
            // Offline copies can lack registrations, so only complete online results are worth showing again.
            if (isCurrentlyOnline && !_state.value.isOffline) {
                loadedWeeks = (loadedWeeks.filter { it.weekStart != weekStart || it.onlyMine != onlyMine } +
                    LoadedWeek(weekStart, onlyMine, mergedMap, lessons, other)).takeLast(MAX_LOADED_WEEKS)
            }

            val hasCancelledMineToShow = if (onlyMine) {
                val dismissedIds = loadDismissedIds()
                withContext(Dispatchers.Default) {
                    mergedMap.values.flatten().any { it.isCancelled && it.id.toString() !in dismissedIds }
                }
            } else {
                _state.value.hasCancelledMineToShow
            }

            val birthdaysByDay = try {
                withContext(Dispatchers.Default) { computeBirthdaysByDay(visibleDates) }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyMap() }

            _state.value = _state.value.copy(
                eventsByDay = mergedMap,
                lessonsByTrainerByDay = lessons,
                otherEventsByDay = other,
                visibleDates = visibleDates,
                todayString = todayString,
                tomorrowString = tomorrowString,
                myPersonId = pid,
                myCoupleIds = cids,
                hasCancelledMineToShow = hasCancelledMineToShow,
                birthdaysByDay = birthdaysByDay,
                isLoading = false
            )
            loadCompetitions(weekStart, endDay, onlyMine, pid)
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            _state.value = _state.value.copy(isLoading = false, error = AppError.generic(ex.message ?: AppStrings.current.errorMessages.errorLoading, ex))
        }
    }

    private var competitionJob: Job? = null
    // The week/filter the competitions in the state belong to.
    private var competitionsFor: Pair<kotlinx.datetime.LocalDate, Boolean>? = null

    // Competitions need a few requests and can take seconds, so they load independently of the
    // events and the week renders without waiting for them. Until the fetch lands, the last
    // offline sync is shown for a new week/filter (never the previous tab's data); a refresh of
    // the same week keeps what is on screen.
    private fun loadCompetitions(weekStart: kotlinx.datetime.LocalDate, endDay: kotlinx.datetime.LocalDate, onlyMine: Boolean, pid: String?) {
        competitionJob?.cancel()
        val personIds = if (onlyMine) listOfNotNull(pid?.toLongOrNull()) else null
        val since = weekStart.toString()
        val until = endDay.plus(1, DateTimeUnit.DAY).toString()
        competitionJob = viewModelScope.launch {
            if (competitionsFor != weekStart to onlyMine) {
                val stored = try {
                    withContext(Dispatchers.Default) {
                        competitionService.getStoredUpcoming(since, until, personIds).groupBy { it.competitionDate }
                    }
                } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyMap() }
                if (lastWeekStart == weekStart && lastOnlyMine == onlyMine) {
                    competitionsFor = weekStart to onlyMine
                    _state.value = _state.value.copy(competitionsByDay = stored)
                }
            }
            val byDay = try {
                withContext(Dispatchers.Default) {
                    competitionService.getUpcomingCompetitions(
                        pSince = since,
                        pUntil = until,
                        pPersonIds = personIds
                    ).groupBy { it.competitionDate }
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            // Drop the result if the user has moved to another week / filter meanwhile.
            if (lastWeekStart == weekStart && lastOnlyMine == onlyMine) {
                // A failed fetch keeps whatever is already shown instead of blanking it.
                if (byDay != null) {
                    competitionsFor = weekStart to onlyMine
                    _state.value = _state.value.copy(competitionsByDay = byDay)
                }
            }
        }
    }

    // fetchEventsGroupedByDay buckets each instance only under its start day ("since"), so a
    // multi-day event (e.g. a camp) otherwise vanishes from the week grid the day after it starts
    // even though it's still running. Add it to every visible day it spans as well.
    private fun expandMultiDayEvents(
        map: Map<String, List<EventInstance>>,
        visibleDates: List<String>
    ): Map<String, List<EventInstance>> {
        val visibleDateSet = visibleDates.toSet()
        val result = map.mapValues { (_, v) -> v.toMutableList() }.toMutableMap()
        for (inst in map.values.flatten()) {
            val sinceDate = try { inst.since?.substringBefore('T')?.let { kotlinx.datetime.LocalDate.parse(it) } } catch (_: Exception) { null } ?: continue
            val untilDate = try { inst.until?.substringBefore('T')?.let { kotlinx.datetime.LocalDate.parse(it) } } catch (_: Exception) { null } ?: continue
            if (untilDate <= sinceDate) continue
            var d = sinceDate.plus(1, DateTimeUnit.DAY)
            while (d <= untilDate) {
                val key = d.toString()
                if (key in visibleDateSet) {
                    val list = result.getOrPut(key) { mutableListOf() }
                    if (list.none { it.id == inst.id }) list += inst
                }
                d = d.plus(1, DateTimeUnit.DAY)
            }
        }
        return result
    }

    private fun splitEventMaps(events: Map<String, List<EventInstance>>): Pair<
        Map<String, Map<String, List<EventInstance>>>,
        Map<String, List<EventInstance>>
    > {
        // Same rule as the trainer view (isTrainerLesson): a lesson without a trainer is an "other"
        // event, so it never becomes a trainer key (filter chip) named after the event.
        val lessons = events.mapValues { (_, list) ->
            list.filter(::isTrainerLesson)
                .groupBy { inst -> inst.event.firstTrainerOrEmpty() }
                .mapValues { (_, instances) -> instances.sortedBy { it.since } }
        }
        val other = events.mapValues { (_, list) ->
            list.filterNot(::isTrainerLesson).sortedBy { it.since }
        }
        return lessons to other
    }

    // OfflineSyncManager always aligns saved week keys to the Monday of the target week, but
    // `weekStart` here is a rolling "today + N*7 days" value that only lands on Monday when
    // "today" happens to be one. Try the exact key first, then fall back to scanning saved keys
    // for the Monday of this week (or, as a last resort, any cached week for this bucket) so
    // offline data actually gets picked up instead of silently missing every non-Monday day.
    private suspend fun loadOfflineBucket(
        onlyMine: Boolean,
        weekStart: kotlinx.datetime.LocalDate,
        startIso: String,
        endIso: String
    ): Map<String, List<EventInstance>>? {
        val bucketName = if (onlyMine) "MINE" else "ALL"
        val weekKey = OfflineKeys.CAL_PREFIX + "${bucketName}_$weekStart"
        var raw = try { ServiceLocator.offlineSyncManager.loadCalendarWeek(weekKey) } catch (_: Exception) { null }
        if (raw == null) {
            try {
                val mondayOfWeek = weekStart.minus(weekStart.dayOfWeek.ordinal, DateTimeUnit.DAY)
                val keys = try { ServiceLocator.offlineSyncManager.listOfflineKeys() } catch (_: Exception) { emptySet() }
                val candidates = keys.filter { it.startsWith(OfflineKeys.CAL_PREFIX + "${bucketName}_") }
                val exact = candidates.firstOrNull { it.endsWith(weekStart.toString()) }
                val mondayKey = if (exact == null) candidates.firstOrNull { it.endsWith(mondayOfWeek.toString()) } else null
                // For MINE bucket skip the anyKey fallback (wrong-week mine data would show 0 events
                // after date filtering and clear the view). Fall through to ALL bucket fallback instead.
                val anyKey = if (bucketName == "MINE") exact ?: mondayKey
                             else exact ?: mondayKey ?: candidates.firstOrNull()
                if (anyKey != null) raw = try { ServiceLocator.offlineSyncManager.loadCalendarWeek(anyKey) } catch (_: Exception) { null }

                // The sync skips saving empty weeks, so once any MINE week is saved a missing one means
                // "nothing of mine that week". Falling back to the unfiltered ALL bucket would make
                // Mine look identical to All, so return an empty week instead.
                if (raw == null && onlyMine && candidates.isNotEmpty()) return emptyMap()
                // No MINE data was ever synced: fall back to the ALL bucket as a best effort.
                if (raw == null && onlyMine) {
                    val allCandidates = keys.filter { it.startsWith(OfflineKeys.CAL_PREFIX + "ALL_") }
                    val allExact = allCandidates.firstOrNull { it.endsWith(weekStart.toString()) }
                    val allMondayKey = if (allExact == null) allCandidates.firstOrNull { it.endsWith(mondayOfWeek.toString()) } else null
                    val allAnyKey = allExact ?: allMondayKey ?: allCandidates.firstOrNull()
                    if (allAnyKey != null) raw = try { ServiceLocator.offlineSyncManager.loadCalendarWeek(allAnyKey) } catch (_: Exception) { null }
                }
            } catch (_: Exception) {}
        }
        if (raw == null) return null
        var parsed = parseCalendarJson(raw)
        parsed = try { enrichParsedWithEventDetails(parsed) } catch (_: Exception) { parsed }
        return parsed
    }

    private suspend fun mergePersonalEventsIntoMap(
        original: Map<String, List<EventInstance>>,
        startIso: String,
        endIso: String
    ): Map<String, List<EventInstance>> {
        return try {
            val result = original.mapValues { (_, v) -> v.toMutableList() }.toMutableMap()
            val personal = try { ServiceLocator.personalEventService.getAll() } catch (_: Exception) { emptyList() }
            val tz = systemTimeZone()
            val rangeStartDate = try { Instant.parse(startIso).toLocalDateTime(tz).date } catch (_: Exception) { null }
            val rangeEndDate = try { Instant.parse(endIso).toLocalDateTime(tz).date } catch (_: Exception) { null }

            for (ev in personal) {
                try {
                    val startInstant = try { Instant.parse(ev.startIso) } catch (_: Exception) { null }
                    val endInstant = try { Instant.parse(ev.endIso) } catch (_: Exception) { null }
                    val duration = if (startInstant != null && endInstant != null) (endInstant - startInstant) else null
                    val startLdt = startInstant?.toLocalDateTime(tz)

                    // Helper to add an occurrence for a given local date
                    fun addOccurrenceFor(date: kotlinx.datetime.LocalDate, occStartInstant: Instant) {
                        val occEndInstant = if (duration != null) occStartInstant + duration else try { Instant.parse(ev.endIso) } catch (_: Exception) { occStartInstant }
                        val dateKey = date.toString()
                        val trainingLabel = when (ev.type) {
                            TrainingType.GENERAL -> null
                            TrainingType.STT -> "STT"
                            TrainingType.LAT -> "LAT"
                        }
                        val desc = listOfNotNull(trainingLabel, ev.description).joinToString("\n")

                        val event = com.tkolymp.shared.event.Event(
                            id = null,
                            name = ev.title,
                            description = if (desc.isBlank()) null else desc,
                            type = EventType.PERSONAL.rawValue,
                            locationText = ev.location,
                            isRegistrationOpen = false,
                            isVisible = true,
                            isPublic = false,
                            eventTrainersList = emptyList(),
                            eventTargetCohortsList = emptyList(),
                            eventRegistrationsList = emptyList(),
                            location = null
                        )
                        // make id per-occurrence to avoid collisions using 64-bit FNV-1a
                        fun fnv1a64(s: String): Long {
                            var hash = 0xcbf29ce484222325UL
                            val prime = 0x100000001b3UL
                            val bytes = s.encodeToByteArray()
                            for (b in bytes) {
                                hash = hash xor (b.toULong() and 0xffUL)
                                hash *= prime
                            }
                            return hash.toLong()
                        }
                        val occId = fnv1a64("${ev.id}_${date}")
                        val inst = com.tkolymp.shared.event.EventInstance(occId, false, occStartInstant.toString(), occEndInstant.toString(), null, event)
                        val list = result.getOrPut(dateKey) { mutableListOf() }
                        list += inst
                    }

                    if (ev.recurrenceDayOfWeek != null && startLdt != null) {
                        // Expand weekly recurrences across the requested range
                        rangeStartDate?.let { rs ->
                            rangeEndDate?.let { re ->
                                startLdt.let { sldt ->
                                    var current = rs
                                    while (current <= re) {
                                        val dow = current.dayOfWeek.isoDayNumber // 1=Mon..7=Sun
                                        if (dow == ev.recurrenceDayOfWeek) {
                                            // Check recurrence boundaries if present
                                            val occLdt = kotlinx.datetime.LocalDateTime(current.year, current.month.number, current.day, sldt.hour, sldt.minute, sldt.second, sldt.nanosecond)
                                            val occInstant = occLdt.toInstant(tz)
                                            val withinStart = try { if (ev.recurrenceStartIso.isNullOrBlank()) true else Instant.parse(ev.recurrenceStartIso) <= occInstant } catch (_: Exception) { true }
                                            val withinEnd = try { if (ev.recurrenceEndIso.isNullOrBlank()) true else occInstant <= Instant.parse(ev.recurrenceEndIso) } catch (_: Exception) { true }
                                            if (withinStart && withinEnd) addOccurrenceFor(current, occInstant)
                                        }
                                        current = current.plus(1, DateTimeUnit.DAY)
                                    }
                                }
                            }
                        }
                    } else {
                        // Single occurrence (non-recurring)
                        if (startInstant != null) {
                            // Only add if within requested range (safety)
                            val inRange = try {
                                val rs = rangeStartDate
                                val re = rangeEndDate
                                if (rs != null && re != null) {
                                    val d = startInstant.toLocalDateTime(tz).date
                                    d >= rs && d <= re
                                } else true
                            } catch (_: Exception) { true }
                            if (inRange) {
                                val date = startInstant.toLocalDateTime(tz).date
                                addOccurrenceFor(date, startInstant)
                            }
                        }
                    }
                } catch (_: Exception) {
                    // ignore malformed personal event
                }
            }

            // Ensure lists are immutable and sorted by 'since'
            result.mapValues { (_, v) -> v.sortedBy { it.since } }
        } catch (_: Exception) { original }
    }


    private suspend fun enrichParsedWithEventDetails(parsed: Map<String, List<EventInstance>>): Map<String, List<EventInstance>> {
        val json = kotlinx.serialization.json.Json
        val result = mutableMapOf<String, MutableList<EventInstance>>()
        for ((date, list) in parsed) {
            val newList = mutableListOf<EventInstance>()
            for (inst in list) {
                val ev = inst.event
                if (ev?.id != null) {
                    try {
                        val raw = ServiceLocator.offlineSyncManager.loadEventDetail(ev.id)
                        if (!raw.isNullOrBlank()) {
                            val obj = json.parseToJsonElement(raw).jsonObject
                            // build trainers
                            val trainers = com.tkolymp.shared.event.parseTrainerNamesFromJson(obj["eventTrainersList"] as? kotlinx.serialization.json.JsonArray)
                                .ifEmpty { ev.eventTrainersList }

                            // target cohorts
                            val targetCohorts = (obj["eventTargetCohortsList"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { item ->
                                val o = item as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
                                val cohortId = o["cohortId"]?.jsonPrimitive?.safeLong ?: o["cohortId"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                                val cohortObj = o["cohort"] as? kotlinx.serialization.json.JsonObject
                                val cohort = cohortObj?.let { c ->
                                    val cid = c["id"]?.jsonPrimitive?.safeLong ?: c["id"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                                    com.tkolymp.shared.event.Cohort(cid, c["name"]?.jsonPrimitive?.contentOrNull, c["colorRgb"]?.jsonPrimitive?.contentOrNull)
                                }
                                com.tkolymp.shared.event.TargetCohort(cohortId, cohort)
                            } ?: emptyList()

                            // registrations (handle a couple of possible shapes)
                            val regArr = when {
                                obj["eventRegistrationsList"] is kotlinx.serialization.json.JsonArray -> obj["eventRegistrationsList"] as kotlinx.serialization.json.JsonArray
                                obj["eventRegistrations"] is kotlinx.serialization.json.JsonObject -> (obj["eventRegistrations"] as kotlinx.serialization.json.JsonObject)["nodes"] as? kotlinx.serialization.json.JsonArray
                                else -> null
                            }
                            val registrations = regArr?.let { parseRegistrationsFromJson(it) } ?: emptyList()

                            val locationObj = obj["location"] as? kotlinx.serialization.json.JsonObject
                            val location = locationObj?.let { l ->
                                val lid = l["id"]?.jsonPrimitive?.safeLong ?: l["id"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                                com.tkolymp.shared.event.Location(lid, l["name"]?.jsonPrimitive?.contentOrNull)
                            }

                            val enrichedEvent = com.tkolymp.shared.event.Event(ev.id, obj["name"]?.jsonPrimitive?.contentOrNull ?: ev.name, obj["description"]?.jsonPrimitive?.contentOrNull, obj["type"]?.jsonPrimitive?.contentOrNull ?: ev.type, obj["locationText"]?.jsonPrimitive?.contentOrNull ?: ev.locationText, obj["isRegistrationOpen"]?.jsonPrimitive?.booleanOrNull ?: ev.isRegistrationOpen, obj["isVisible"]?.jsonPrimitive?.booleanOrNull ?: ev.isVisible, obj["isPublic"]?.jsonPrimitive?.booleanOrNull ?: ev.isPublic, trainers, targetCohorts.ifEmpty { ev.eventTargetCohortsList }, registrations.ifEmpty { ev.eventRegistrationsList }, location ?: ev.location, disciplines = ev.disciplines)
                            newList += com.tkolymp.shared.event.EventInstance(inst.id, inst.isCancelled, inst.since, inst.until, inst.updatedAt, enrichedEvent)
                            continue
                        }
                    } catch (_: Exception) {}
                }
                newList += inst
            }
            result[date] = newList
        }
        return result
    }

    private suspend fun computeBirthdaysByDay(visibleDates: List<String>): Map<String, List<BirthdayEntry>> {
        val people = try { peopleService.fetchPeople() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
        if (people.isEmpty()) return emptyMap()
        return groupBirthdaysByDate(people, visibleDates)
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    private suspend fun loadDismissedIds(): Set<String> {
        return try {
            val raw = withContext(Dispatchers.Default) { offlineDataStorage.load(OfflineKeys.DISMISSED_CANCELLED) }
            raw?.split(",")?.filter { it.isNotBlank() }?.toSet() ?: emptySet()
        } catch (e: CancellationException) { throw e } catch (_: Exception) { emptySet() }
    }
}

/** Monday of the ISO week containing [date]. */
fun mondayOf(date: kotlinx.datetime.LocalDate): kotlinx.datetime.LocalDate =
    date.minus(date.dayOfWeek.ordinal, DateTimeUnit.DAY)
