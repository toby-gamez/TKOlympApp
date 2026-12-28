package com.tkolymp.shared.viewmodels

import androidx.lifecycle.ViewModel
import com.tkolymp.shared.Logger
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.calendar.CalendarUtils
import com.tkolymp.shared.calendar.CalendarViewState
import com.tkolymp.shared.calendar.CollisionDetectionAlgorithm
import com.tkolymp.shared.calendar.EventLayoutData
import com.tkolymp.shared.calendar.TimelineEvent
import com.tkolymp.shared.calendar.ViewMode
import com.tkolymp.shared.event.IEventService
import com.tkolymp.shared.personalevents.TrainingType
import com.tkolymp.shared.user.UserService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Clock
import kotlin.time.Instant
import com.tkolymp.shared.json.AppJson
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.event.EventType
import com.tkolymp.shared.utils.AppConstants
import com.tkolymp.shared.calendar.parseCalendarJson
import com.tkolymp.shared.sync.OfflineKeys
import com.tkolymp.shared.utils.systemTimeZone
import com.tkolymp.shared.utils.safeLong

private const val MAX_LOADED_RANGES = 14

/**
 * ViewModel for CalendarView screen
 * Manages state, loads events, and calculates layouts
 */
class CalendarViewViewModel(
    private val eventService: IEventService = ServiceLocator.eventService,
    private val userService: UserService = ServiceLocator.userService,
    private val cache: CacheService = ServiceLocator.cacheService
) : ViewModel() {
    private val _state = MutableStateFlow(
        CalendarViewState(
            selectedDate = kotlin.time.Clock.System.todayIn(systemTimeZone()),
            viewMode = ViewMode.DAY
        )
    )
    val state: StateFlow<CalendarViewState> = _state.asStateFlow()
    
    private var myPersonId: String? = null
    private var myCoupleIds: List<String> = emptyList()
    private var userInfoLoaded = false
    // Track last requested range start and filter to avoid unnecessary cache invalidation
    private var lastRangeStartIso: String? = null
    private var lastShowOnlyMine: Boolean? = null
    // Stale-load guard: discard results from superseded loadEvents() calls
    private var loadRevision = 0

    /** What a set of loaded events belongs to: first visible day, day/3 days/week, and the My/All filter. */
    private data class RangeKey(val start: LocalDate, val viewMode: ViewMode, val onlyMine: Boolean)
    private class LoadedRange(val key: RangeKey, val events: List<TimelineEvent>, val layoutData: Map<Long, EventLayoutData>)

    /** Recently loaded ranges, newest last. Going back to one shows it at once while it is refreshed. */
    private val loadedRanges = MutableStateFlow<List<LoadedRange>>(emptyList())

    private fun CalendarViewState.rangeKey() =
        RangeKey(CalendarUtils.calculateTimeRange(selectedDate, viewMode).start.date, viewMode, showOnlyMine)

    private fun keepLoaded(range: LoadedRange) =
        loadedRanges.update { list -> (list.filter { it.key != range.key } + range).takeLast(MAX_LOADED_RANGES) }

    /**
     * Changes what is shown (date, view mode, filter). The events always change together with it: the already loaded
     * ones of the new range, or none. Keeping the old ones showed the previous day's events under the new date.
     */
    private fun show(change: (CalendarViewState) -> CalendarViewState) = _state.update { old ->
        val next = change(old)
        val key = next.rangeKey()
        if (key == old.rangeKey()) next
        else {
            val known = loadedRanges.value.firstOrNull { it.key == key }
            next.copy(events = known?.events.orEmpty(), layoutData = known?.layoutData.orEmpty(), isLoading = true, error = null)
        }
    }
    
    /** Shows the events loaded for [loadedFor], unless the user has moved to another range in the meantime. */
    private fun publish(loadedFor: CalendarViewState, events: List<TimelineEvent>, layoutData: Map<Long, EventLayoutData>, isOffline: Boolean) =
        _state.update {
            if (it.rangeKey() != loadedFor.rangeKey()) it
            else it.copy(events = events, layoutData = layoutData, isLoading = false, isOffline = isOffline)
        }

    /**
     * Load cached user information (lazy loading)
     */
    private suspend fun loadUserInfo() {
        if (userInfoLoaded) return
        
        try {
            myPersonId = userService.getCachedPersonId()
        } catch (e: Exception) {
            myPersonId = null
        }
        
        try {
            myCoupleIds = userService.getCachedCoupleIds()
        } catch (e: Exception) {
            myCoupleIds = emptyList()
        }
        
        userInfoLoaded = true
    }
    
    /**
     * Load events for the current date range and view mode
     */
    suspend fun loadEvents(forceRefresh: Boolean = false) {
        // Bumped on the caller's thread so that concurrent calls get distinct revisions.
        val revision = ++loadRevision
        withContext(Dispatchers.Default) { loadEventsInternal(revision, forceRefresh) }
    }

    private suspend fun loadEventsInternal(revision: Int, forceRefresh: Boolean) {
        _state.update { it.copy(isLoading = true, error = null) }
        var isOfflineUsed = false
        
        // Ensure user info is loaded first
        loadUserInfo()
        
        try {
            val currentState = _state.value
            val timeRange = CalendarUtils.calculateTimeRange(
                currentState.selectedDate,
                currentState.viewMode
            )

            // Convert to ISO strings for API
            val startIso = timeRange.start.toInstant(systemTimeZone()).toString()
            val endIso = timeRange.end.toInstant(systemTimeZone()).toString()

            // Decide whether filter changed or visible range changed since last load
            val onlyMineChanged = currentState.showOnlyMine != lastShowOnlyMine
            val rangeChanged = startIso != lastRangeStartIso

            Logger.d("CalendarViewViewModel", "loadEvents: selectedDate=${currentState.selectedDate} viewMode=${currentState.viewMode} startIso=${startIso} lastRangeStartIso=${lastRangeStartIso} onlyMine=${currentState.showOnlyMine} onlyMineChanged=${onlyMineChanged} rangeChanged=${rangeChanged}")

            val isCurrentlyOnline = try { ServiceLocator.networkMonitor.isConnected() } catch (_: Exception) { true }

            // If only the filter changed but the range is the same, try offline-week summary first —
            // but only when offline. The offline bucket summary omits eventRegistrationsList, so when
            // online we must fetch from the API to get correct participant data.
            if (onlyMineChanged && !rangeChanged && !isCurrentlyOnline) {
                try {
                    val bucketName = if (currentState.showOnlyMine) "MINE" else "ALL"
                    val startDate = timeRange.start.date
                    val mondayOfWeek = startDate.minus(startDate.dayOfWeek.ordinal, DateTimeUnit.DAY)
                    val weekKey = OfflineKeys.CAL_PREFIX + "${bucketName}_${startDate}"
                    var raw = try { ServiceLocator.offlineSyncManager.loadCalendarWeek(weekKey) } catch (_: Exception) { null }
                    if (raw == null) {
                        try {
                            val keys = try { ServiceLocator.offlineSyncManager.listOfflineKeys() } catch (_: Exception) { emptySet() }
                            val candidates = keys.filter { it.startsWith(OfflineKeys.CAL_PREFIX + "${bucketName}_") }
                            val exact = candidates.firstOrNull { it.endsWith(startDate.toString()) }
                            val mondayKey = if (exact == null) candidates.firstOrNull { it.endsWith(mondayOfWeek.toString()) } else null
                            // For MINE bucket skip the anyKey fallback (wrong-week mine data would show 0 events
                            // after date filtering and clear the view). Fall through to ALL bucket fallback instead.
                            val anyKey = if (bucketName == "MINE") exact ?: mondayKey
                                         else exact ?: mondayKey ?: candidates.firstOrNull()
                            if (anyKey != null) Logger.d("CalendarViewViewModel", "found offline key for bucket=${bucketName}: ${anyKey}")
                            if (anyKey != null) raw = try { ServiceLocator.offlineSyncManager.loadCalendarWeek(anyKey) } catch (_: Exception) { null }

                            // If MINE bucket not found, fall back to ALL bucket with client-side filter
                            if (raw == null && currentState.showOnlyMine) {
                                val allCandidates = keys.filter { it.startsWith(OfflineKeys.CAL_PREFIX + "ALL_") }
                                val allExact = allCandidates.firstOrNull { it.endsWith(startDate.toString()) }
                                val allMondayKey = if (allExact == null) allCandidates.firstOrNull { it.endsWith(mondayOfWeek.toString()) } else null
                                val allAnyKey = allExact ?: allMondayKey ?: allCandidates.firstOrNull()
                                if (allAnyKey != null) {
                                    Logger.d("CalendarViewViewModel", "MINE offline not found, falling back to ALL: $allAnyKey")
                                    raw = try { ServiceLocator.offlineSyncManager.loadCalendarWeek(allAnyKey) } catch (_: Exception) { null }
                                }
                            }
                        } catch (_: Exception) {}
                    }
                    if (raw != null) {
                        Logger.d("CalendarViewViewModel", "using offline data (key present)")
                        var parsed = parseCalendarJson(raw)
                        parsed = try { enrichParsedWithEventDetails(parsed) } catch (_: Exception) { parsed }

                        // Convert parsed offline data to timeline events
                        val serverTimeline = parsed.values.flatten()
                            .mapNotNull { instance ->
                                CalendarUtils.eventInstanceToTimelineEvent(instance, myPersonId, myCoupleIds)
                            }
                            .filter { event ->
                                event.startTime.date >= timeRange.start.date && event.startTime.date <= timeRange.end.date
                            }
                            // Client-side mine filter: handles the case where ALL bucket is used as fallback
                            .filter { event -> !currentState.showOnlyMine || event.isMyEvent }

                        val personalTimeline = try { expandPersonalEventsToTimeline(startIso, endIso) } catch (_: Exception) { emptyList() }
                        val allTimelineEvents = (serverTimeline + personalTimeline).sortedBy { it.startTime }

                        val layoutData = if (currentState.viewMode == ViewMode.DAY) {
                            CollisionDetectionAlgorithm.calculateLayout(allTimelineEvents)
                        } else {
                            expandMultiDayForLayout(allTimelineEvents, timeRange.start.date, timeRange.end.date)
                                .groupBy { it.startTime.date }
                                .flatMap { (_, dayEvents) -> CollisionDetectionAlgorithm.calculateLayout(dayEvents).entries }
                                .associate { it.key to it.value }
                        }

                        if (revision != loadRevision) return
                        publish(currentState, allTimelineEvents, layoutData, isOffline = true)

                        lastRangeStartIso = startIso
                        lastShowOnlyMine = currentState.showOnlyMine
                        return
                    }
                } catch (_: Exception) {}
            }

            // Only an explicit refresh drops the cached weeks; they expire on their own after a few minutes, and
            // every change of a registration or an event invalidates them.
            if (forceRefresh && isCurrentlyOnline) {
                try { cache.invalidatePrefix("calendar_") } catch (_: Exception) {}
            }

            // Whole weeks are fetched even for one day, so stepping through the days of a week needs one request.
            // The events are filtered to the visible days below.
            val fetchStart = timeRange.start.date.let { it.minus(it.dayOfWeek.ordinal, DateTimeUnit.DAY) }
            val fetchEnd = timeRange.end.date.let { it.plus(6 - it.dayOfWeek.ordinal, DateTimeUnit.DAY) }
            val fetchRange = CalendarUtils.calculateTimeRange(fetchStart, ViewMode.DAY).start to
                CalendarUtils.calculateTimeRange(fetchEnd, ViewMode.DAY).end

            // Try fetching from API; on failure, fall back to offline cached week data
            var eventsGrouped: Map<String, List<com.tkolymp.shared.event.EventInstance>> = try {
                eventService.fetchEventsGroupedByDay(
                    startRangeIso = fetchRange.first.toInstant(systemTimeZone()).toString(),
                    endRangeIso = fetchRange.second.toInstant(systemTimeZone()).toString(),
                    onlyMine = currentState.showOnlyMine,
                    first = AppConstants.FETCH_LIMIT_PERIOD,
                    offset = 0,
                    onlyType = null,
                    cacheNamespace = "calendar_"
                )
            } catch (ex: Exception) {
                // Attempt offline fallback using offline sync manager
                try {
                    val bucketName = if (currentState.showOnlyMine) "MINE" else "ALL"
                    val startDate = timeRange.start.date
                    val weekKey = OfflineKeys.CAL_PREFIX + "${bucketName}_${startDate}"
                    var raw = try { ServiceLocator.offlineSyncManager.loadCalendarWeek(weekKey) } catch (_: Exception) { null }
                    if (raw == null) {
                        try {
                            val keys = try { ServiceLocator.offlineSyncManager.listOfflineKeys() } catch (_: Exception) { emptySet() }
                            val candidates = keys.filter { it.startsWith(OfflineKeys.CAL_PREFIX + "${bucketName}_") }
                            val exact = candidates.firstOrNull { it.endsWith(startDate.toString()) }
                            val mondayOfWeek = startDate.minus(startDate.dayOfWeek.ordinal, DateTimeUnit.DAY)
                            val mondayKey = if (exact == null) candidates.firstOrNull { it.endsWith(mondayOfWeek.toString()) } else null
                            val anyKey = exact ?: mondayKey ?: candidates.firstOrNull()
                            if (anyKey != null) raw = try { ServiceLocator.offlineSyncManager.loadCalendarWeek(anyKey) } catch (_: Exception) { null }
                        } catch (_: Exception) {}
                    }
                    if (raw != null) {
                        var parsed = parseCalendarJson(raw)
                        parsed = try { enrichParsedWithEventDetails(parsed) } catch (_: Exception) { parsed }
                        isOfflineUsed = true
                        // parsed is Map<String, List<EventInstance>>
                        parsed
                    } else throw ex
                } catch (_: Exception) {
                    throw ex
                }
            }

            // If server returned empty map, try offline week summary before deciding to keep previous state
            if (eventsGrouped.isEmpty() && !isCurrentlyOnline) {
                try {
                    val bucketName = if (currentState.showOnlyMine) "MINE" else "ALL"
                    val startDate = timeRange.start.date
                    val mondayOfWeek = startDate.minus(startDate.dayOfWeek.ordinal, DateTimeUnit.DAY)
                    val weekKey = OfflineKeys.CAL_PREFIX + "${bucketName}_${startDate}"
                    var raw = try { ServiceLocator.offlineSyncManager.loadCalendarWeek(weekKey) } catch (_: Exception) { null }
                    if (raw == null) {
                        try {
                            val keys = try { ServiceLocator.offlineSyncManager.listOfflineKeys() } catch (_: Exception) { emptySet() }
                            val candidates = keys.filter { it.startsWith(OfflineKeys.CAL_PREFIX + "${bucketName}_") }
                            val exact = candidates.firstOrNull { it.endsWith(startDate.toString()) }
                            val mondayKey = if (exact == null) candidates.firstOrNull { it.endsWith(mondayOfWeek.toString()) } else null
                            val anyKey = exact ?: mondayKey ?: candidates.firstOrNull()
                            if (anyKey != null) raw = try { ServiceLocator.offlineSyncManager.loadCalendarWeek(anyKey) } catch (_: Exception) { null }

                            // If MINE bucket not found, fall back to ALL bucket with client-side filter
                            if (raw == null && currentState.showOnlyMine) {
                                val allCandidates = keys.filter { it.startsWith(OfflineKeys.CAL_PREFIX + "ALL_") }
                                val allExact = allCandidates.firstOrNull { it.endsWith(startDate.toString()) }
                                val allMondayKey = if (allExact == null) allCandidates.firstOrNull { it.endsWith(mondayOfWeek.toString()) } else null
                                val allAnyKey = allExact ?: allMondayKey ?: allCandidates.firstOrNull()
                                if (allAnyKey != null) {
                                    Logger.d("CalendarViewViewModel", "MINE offline not found, falling back to ALL: $allAnyKey")
                                    raw = try { ServiceLocator.offlineSyncManager.loadCalendarWeek(allAnyKey) } catch (_: Exception) { null }
                                }
                            }
                        } catch (_: Exception) {}
                    }
                    if (raw != null) {
                        var parsed = parseCalendarJson(raw)
                        parsed = try { enrichParsedWithEventDetails(parsed) } catch (_: Exception) { parsed }
                        isOfflineUsed = true
                        eventsGrouped = parsed
                    }
                } catch (_: Exception) {}
                // continue — if still empty, we'll render empty events (so date change reflects)
            }

            // Convert server EventInstances to TimelineEvents
            val serverTimeline = eventsGrouped.values.flatten()
                .mapNotNull { instance ->
                    CalendarUtils.eventInstanceToTimelineEvent(
                        instance,
                        myPersonId,
                        myCoupleIds
                    )
                }
                .filter { event ->
                    // Filter by date range
                    event.startTime.date >= timeRange.start.date &&
                    event.startTime.date <= timeRange.end.date
                }
                // Client-side mine filter for offline fallback: when MINE offline bucket is unavailable
                // and we're using ALL bucket data, filter client-side to avoid showing all events.
                .let { events ->
                    if (isOfflineUsed && currentState.showOnlyMine) events.filter { it.isMyEvent } else events
                }

            // Load personal (local) events and expand recurrences into TimelineEvent
            val personalTimeline = try {
                expandPersonalEventsToTimeline(startIso, endIso)
            } catch (_: Exception) { emptyList() }

            val allTimelineEvents = (serverTimeline + personalTimeline).sortedBy { it.startTime }

            // Calculate layout for all events
            val layoutData = if (currentState.viewMode == ViewMode.DAY) {
                // For single day, calculate layout for all events
                CollisionDetectionAlgorithm.calculateLayout(allTimelineEvents)
            } else {
                // For multi-day, clip each event to its per-day span, then calculate layout per day
                expandMultiDayForLayout(allTimelineEvents, timeRange.start.date, timeRange.end.date)
                    .groupBy { it.startTime.date }
                    .flatMap { (_, dayEvents) ->
                        CollisionDetectionAlgorithm.calculateLayout(dayEvents).entries
                    }
                    .associate { it.key to it.value }
            }

            if (revision != loadRevision) return
            // Offline copies can lack registrations, so only complete online results are worth showing again.
            if (!isOfflineUsed && isCurrentlyOnline) keepLoaded(LoadedRange(currentState.rangeKey(), allTimelineEvents, layoutData))
            publish(currentState, allTimelineEvents, layoutData, isOffline = isOfflineUsed)

            lastRangeStartIso = startIso
            lastShowOnlyMine = currentState.showOnlyMine

        } catch (e: Exception) {
            if (revision == loadRevision) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    error = AppError.generic(e.message ?: AppStrings.current.errorMessages.errorLoadingEvent, e)
                )
            }
        }
    }

    // Helpers: parse offline calendar JSON into EventInstance maps and enrich details

    private suspend fun enrichParsedWithEventDetails(parsed: Map<String, List<com.tkolymp.shared.event.EventInstance>>): Map<String, List<com.tkolymp.shared.event.EventInstance>> {
        val json = kotlinx.serialization.json.Json
        val result = mutableMapOf<String, MutableList<com.tkolymp.shared.event.EventInstance>>()
        for ((date, list) in parsed) {
            val newList = mutableListOf<com.tkolymp.shared.event.EventInstance>()
            for (inst in list) {
                val ev = inst.event
                if (ev?.id != null) {
                    try {
                        var obj: kotlinx.serialization.json.JsonObject? = null
                        val raw = try { ServiceLocator.offlineSyncManager.loadEventDetail(ev.id) } catch (_: Exception) { null }
                        if (!raw.isNullOrBlank()) {
                            obj = json.parseToJsonElement(raw).jsonObject
                        } else {
                            // offline detail missing — try fetching full event from server as a fallback
                            try {
                                val fetched = try { eventService.fetchEventById(ev.id) } catch (_: Exception) { null }
                                if (fetched != null) obj = fetched
                            } catch (_: Exception) {}
                        }
                        if (obj != null) {
                            val trainers = com.tkolymp.shared.event.parseTrainerNamesFromJson(obj["eventTrainersList"] as? kotlinx.serialization.json.JsonArray)
                                .ifEmpty { ev.eventTrainersList }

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

                            val regArr = when {
                                obj["eventRegistrationsList"] is kotlinx.serialization.json.JsonArray -> obj["eventRegistrationsList"] as kotlinx.serialization.json.JsonArray
                                obj["eventRegistrations"] is kotlinx.serialization.json.JsonObject -> (obj["eventRegistrations"] as kotlinx.serialization.json.JsonObject)["nodes"] as? kotlinx.serialization.json.JsonArray
                                else -> null
                            }
                            val registrations = regArr?.mapNotNull { item ->
                                val o = item as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
                                val rid = o["id"]?.jsonPrimitive?.safeLong ?: o["id"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                                val parentRegIdPrim = o["parentRegistrationId"]?.jsonPrimitive
                                val parentRegistrationId = parentRegIdPrim?.safeLong ?: parentRegIdPrim?.contentOrNull?.toLongOrNull()
                                val personObj = o["person"] as? kotlinx.serialization.json.JsonObject
                                val person = personObj?.let { p ->
                                    val pid = p["id"]?.jsonPrimitive?.safeLong ?: p["id"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                                    com.tkolymp.shared.event.Person(pid, p["name"]?.jsonPrimitive?.contentOrNull, p["firstName"]?.jsonPrimitive?.contentOrNull, p["lastName"]?.jsonPrimitive?.contentOrNull)
                                }
                                val coupleObj = o["couple"] as? kotlinx.serialization.json.JsonObject
                                val couple = coupleObj?.let { c ->
                                    val cid = c["id"]?.jsonPrimitive?.safeLong ?: c["id"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                                    val manObj = c["man"] as? kotlinx.serialization.json.JsonObject
                                    val womanObj = c["woman"] as? kotlinx.serialization.json.JsonObject
                                    val man = manObj?.let { m -> com.tkolymp.shared.event.SimpleName(m["firstName"]?.jsonPrimitive?.contentOrNull, m["lastName"]?.jsonPrimitive?.contentOrNull) }
                                    val woman = womanObj?.let { w -> com.tkolymp.shared.event.SimpleName(w["firstName"]?.jsonPrimitive?.contentOrNull, w["lastName"]?.jsonPrimitive?.contentOrNull) }
                                    com.tkolymp.shared.event.Couple(cid, man, woman)
                                }
                                com.tkolymp.shared.event.Registration(rid, person, couple, parentRegistrationId)
                            } ?: emptyList()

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

    // CollisionDetectionAlgorithm computes startMinute/durationMinutes from clock times on a
    // single day. Multi-day events (e.g. camps) are shown only on their start day so they don't
    // clutter every subsequent column. The end time is clamped to 23:59 on the start day so the
    // block fills the rest of the day and signals "this continues" without repeating.
    private fun expandMultiDayForLayout(events: List<TimelineEvent>, rangeStart: LocalDate, rangeEnd: LocalDate): List<TimelineEvent> {
        val result = mutableListOf<TimelineEvent>()
        for (event in events) {
            val startDate = event.startTime.date
            val endDate = event.endTime.date
            if (startDate == endDate) {
                result += event
                continue
            }
            // Only render on the start day if it falls within the visible range
            if (startDate >= rangeStart && startDate <= rangeEnd) {
                val dayEnd = LocalDateTime(startDate.year, startDate.month.number, startDate.day, 23, 59, 0)
                result += event.copy(endTime = dayEnd)
            }
        }
        return result
    }

    private fun fnv1a64(s: String): Long {
        var hash = 0xcbf29ce484222325UL
        val prime = 0x100000001b3UL
        for (b in s.encodeToByteArray()) {
            hash = hash xor (b.toULong() and 0xffUL)
            hash *= prime
        }
        return hash.toLong()
    }

    // Expand personal events (including weekly recurrences) into TimelineEvent list
    private suspend fun expandPersonalEventsToTimeline(startIso: String, endIso: String): List<com.tkolymp.shared.calendar.TimelineEvent> {
        return try {
            val result = mutableListOf<com.tkolymp.shared.calendar.TimelineEvent>()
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

                    fun addOccurrence(occStartInstant: Instant) {
                        val occEndInstant = if (duration != null) occStartInstant + duration else try { Instant.parse(ev.endIso) } catch (_: Exception) { occStartInstant }
                        val sldt = occStartInstant.toLocalDateTime(tz)
                        val eldt = occEndInstant.toLocalDateTime(tz)
                        val id = (ev.id + sldt.date.toString()).hashCode().toLong()
                        val trainingLabel = when (ev.type) {
                            TrainingType.GENERAL -> null
                            TrainingType.STT -> "STT"
                            TrainingType.LAT -> "LAT"
                        }
                        val desc = listOfNotNull(trainingLabel, ev.description).joinToString("\n")

                        val te = com.tkolymp.shared.calendar.TimelineEvent(
                            id = id,
                            eventId = null,
                            title = ev.title,
                            description = if (desc.isBlank()) null else desc,
                            type = EventType.PERSONAL.rawValue,
                            startTime = sldt,
                            endTime = eldt,
                            isCancelled = false,
                            isMyEvent = true,
                            colorRgb = ev.colorHex,
                            event = null
                        )
                        result += te
                    }

                    if (ev.recurrenceDayOfWeek != null && startLdt != null) {
                        rangeStartDate?.let { rs ->
                            rangeEndDate?.let { re ->
                                var current = rs
                                while (current <= re) {
                                    val dow = current.dayOfWeek.ordinal + 1
                                    if (dow == ev.recurrenceDayOfWeek) {
                                        val occLdt = kotlinx.datetime.LocalDateTime(current.year, current.month.number, current.day, startLdt.hour, startLdt.minute, startLdt.second, startLdt.nanosecond)
                                        val occInstant = occLdt.toInstant(tz)
                                        val withinStart = try { if (ev.recurrenceStartIso.isNullOrBlank()) true else Instant.parse(ev.recurrenceStartIso) <= occInstant } catch (_: Exception) { true }
                                        val withinEnd = try { if (ev.recurrenceEndIso.isNullOrBlank()) true else occInstant <= Instant.parse(ev.recurrenceEndIso) } catch (_: Exception) { true }
                                        if (withinStart && withinEnd) addOccurrence(occInstant)
                                    }
                                    current = current.plus(1, DateTimeUnit.DAY)
                                }
                            }
                        }
                    } else {
                        if (startInstant != null) {
                            val inRange = try {
                                val rs = rangeStartDate
                                val re = rangeEndDate
                                if (rs != null && re != null) {
                                    val d = startInstant.toLocalDateTime(tz).date
                                    d >= rs && d <= re
                                } else true
                            } catch (_: Exception) { true }
                            if (inRange) addOccurrence(startInstant)
                        }
                    }
                } catch (_: Exception) {
                    // ignore malformed personal event
                }
            }

            result.sortedBy { it.startTime }
        } catch (_: Exception) { emptyList() }
    }
    
    /**
     * Change view mode (day/3-day/week)
     */
    suspend fun setViewMode(mode: ViewMode) {
        if (_state.value.viewMode != mode) {
            show { it.copy(viewMode = mode) }
            loadEvents()
        }
    }
    
    /**
     * Navigate to a specific date
     */
    suspend fun setSelectedDate(date: LocalDate) {
        if (_state.value.selectedDate != date) {
            show { it.copy(selectedDate = date, isLoading = true) }
            loadEvents()
        }
    }
    
    /**
     * Navigate to previous period (day/3-days/week)
     */
    suspend fun navigatePrevious() {
        val currentDate = _state.value.selectedDate
        val newDate = when (_state.value.viewMode) {
            ViewMode.DAY -> currentDate.minus(1, DateTimeUnit.DAY)
            ViewMode.THREE_DAY -> currentDate.minus(3, DateTimeUnit.DAY)
            ViewMode.WEEK -> currentDate.minus(7, DateTimeUnit.DAY)
        }
        setSelectedDate(newDate)
    }
    
    /**
     * Navigate to next period (day/3-days/week)
     */
    suspend fun navigateNext() {
        val currentDate = _state.value.selectedDate
        val newDate = when (_state.value.viewMode) {
            ViewMode.DAY -> currentDate.plus(1, DateTimeUnit.DAY)
            ViewMode.THREE_DAY -> currentDate.plus(3, DateTimeUnit.DAY)
            ViewMode.WEEK -> currentDate.plus(7, DateTimeUnit.DAY)
        }
        setSelectedDate(newDate)
    }
    
    /**
     * Navigate to today
     */
    suspend fun navigateToday() {
        val today = Clock.System.todayIn(systemTimeZone())
        setSelectedDate(today)
    }
    
    /**
     * Toggle between "My events" and "All events"
     */
    suspend fun toggleShowOnlyMine() {
        show { it.copy(showOnlyMine = !it.showOnlyMine) }
        loadEvents()
    }
    
    /**
     * Clear error message
     */
    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }
    
    /**
     * Get formatted date label for current view
     */
    fun getDateLabel(currentState: CalendarViewState = _state.value): String {
        val date = currentState.selectedDate
        
        return when (currentState.viewMode) {
            ViewMode.DAY -> CalendarUtils.formatDate(date)
            ViewMode.THREE_DAY, ViewMode.WEEK -> {
                val timeRange = CalendarUtils.calculateTimeRange(date, currentState.viewMode)
                val startDate = timeRange.start.date
                val endDate = timeRange.end.date
                
                if (startDate.month == endDate.month) {
                    "${startDate.day}\u2013${endDate.day}. ${CalendarUtils.getMonthName(startDate.month.number)}"
                } else {
                    "${startDate.day}. ${CalendarUtils.getMonthName(startDate.month.number)} \u2013 " +
                    "${endDate.day}. ${CalendarUtils.getMonthName(endDate.month.number)}"
                }
            }
        }
    }
    
    /**
     * Get list of dates for multi-day views
     */
    fun getDatesInRange(currentState: CalendarViewState = _state.value): List<LocalDate> {
        val timeRange = CalendarUtils.calculateTimeRange(
            currentState.selectedDate,
            currentState.viewMode
        )
        
        val dates = mutableListOf<LocalDate>()
        var currentDate = timeRange.start.date
        
        while (currentDate <= timeRange.end.date) {
            dates.add(currentDate)
            currentDate = currentDate.plus(1, DateTimeUnit.DAY)
        }

        return dates
    }
}
