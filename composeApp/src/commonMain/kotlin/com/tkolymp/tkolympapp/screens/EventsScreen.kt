package com.tkolymp.tkolympapp.screens

import com.tkolymp.tkolympapp.components.platform.DialogAction
import com.tkolymp.tkolympapp.components.platform.PlatformAlertDialog
import com.tkolymp.tkolympapp.components.rememberManageCreateAction
import com.tkolymp.tkolympapp.components.BarAction
import com.tkolymp.tkolympapp.components.PlatformTopBar
import com.tkolymp.tkolympapp.LocalBottomBarPadding
import androidx.compose.foundation.layout.PaddingValues
import com.tkolymp.tkolympapp.components.skeleton.SkeletonCampList
import com.tkolymp.shared.utils.parseToLocal
import com.tkolymp.tkolympapp.components.AppTopBar
import com.tkolymp.tkolympapp.components.CampCard
import com.tkolymp.tkolympapp.components.SearchField
import com.tkolymp.tkolympapp.components.SegmentedToggle
import com.tkolymp.tkolympapp.components.campDateRange
import com.tkolymp.tkolympapp.components.campMonth
import com.tkolymp.tkolympapp.components.campWhenLabel
import com.tkolymp.tkolympapp.components.isRegisteredBy
import com.tkolymp.tkolympapp.components.parseColorOrDefault
import com.tkolymp.tkolympapp.ui.theme.Spacing
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import com.tkolymp.tkolympapp.components.cardColumnsFor
import com.tkolymp.tkolympapp.components.cardListWidth
import com.tkolymp.tkolympapp.components.readableColumn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import com.tkolymp.tkolympapp.components.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import com.tkolymp.tkolympapp.components.Icon
import com.tkolymp.tkolympapp.components.IconButton
import com.tkolymp.tkolympapp.components.Scaffold
import com.tkolymp.tkolympapp.components.TextButton
import com.tkolymp.tkolympapp.components.TextField
import com.tkolymp.tkolympapp.components.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.tkolymp.tkolympapp.util.SkeletonCrossfade
import com.tkolymp.tkolympapp.util.cozyItem
import com.tkolymp.tkolympapp.util.StaggeredItem
import com.tkolymp.tkolympapp.util.tabContentTransitionSpec
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.tkolymp.tkolympapp.TutorialHighlight
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tkolymp.shared.event.firstTrainerOrEmpty
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.utils.formatHtmlContent
import com.tkolymp.shared.utils.formatMonthDay
import com.tkolymp.shared.viewmodels.EventsViewModel
import com.tkolymp.tkolympapp.SwipeToReload
import com.tkolymp.tkolympapp.components.EmptyState
import com.tkolymp.tkolympapp.components.LessonView
import com.tkolymp.tkolympapp.components.RenderSingleEventCard
import com.tkolymp.tkolympapp.util.normalizeForSearch
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.History
import com.tkolymp.shared.utils.systemTimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventsScreen(bottomPadding: Dp = 0.dp, onOpenEvent: (Long) -> Unit = {}, onOpenRozpis: (Long) -> Unit = {}, onCreateEvent: (() -> Unit)? = null) {
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    val tabs = listOf(AppStrings.current.eventCalendarTabs.planned, AppStrings.current.eventCalendarTabs.past)

    val tutorialActive by com.tkolymp.shared.tutorial.TutorialManager.isActive.collectAsStateWithLifecycle()
    val tutorialStep by com.tkolymp.shared.tutorial.TutorialManager.currentStep.collectAsStateWithLifecycle()

    var contentBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }

    LaunchedEffect(tutorialStep, tutorialActive) {
        if (!tutorialActive || tutorialStep !in 12..13) return@LaunchedEffect
        when (tutorialStep) {
            12 -> selectedTab = 0
            13 -> selectedTab = 1
        }
        delay(100)
        contentBounds?.let { TutorialHighlight.rect = it }
    }

    val viewModel = viewModel { EventsViewModel() }
    val state by viewModel.state.collectAsStateWithLifecycle()

    val today = kotlin.time.Clock.System.todayIn(systemTimeZone())

    val scope = rememberCoroutineScope()
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(showSearch) {
        if (showSearch) {
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    LaunchedEffect(selectedTab) {
        // load when screen first composes and when switching tabs to ensure data is present
        // use cache by default; do not force network call on each tab switch
        scope.launch { viewModel.loadCampsNextYear() }
    }

    // No page-wide width cap: on a wide iPad window the camps sit in two columns (cardColumnsFor); the search
    // field and the tab toggle keep the readable width themselves.
    Scaffold(
        readableWidth = false,
        topBar = {
            PlatformTopBar(
                title = AppStrings.current.navigation.events,
                actions = listOfNotNull(
                    rememberManageCreateAction(AppStrings.current.management.newEvent, onCreateEvent),
                    BarAction(if (showSearch) Icons.Filled.Close else Icons.Filled.Search, AppStrings.current.commonActions.search) { showSearch = !showSearch }
                )
            )
        }
    ) { padding ->
            SwipeToReload(
            isRefreshing = state.isLoading,
            onRefresh = { scope.launch { viewModel.loadCampsNextYear(forceRefresh = true) } },
            modifier = Modifier.padding(top = padding.calculateTopPadding())
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Top,
                horizontalAlignment = Alignment.Start
            ) {
            AnimatedVisibility(
                visible = showSearch,
                enter = fadeIn(tween(200)) + expandVertically(tween(200)),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(150))
            ) {
                SearchField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = AppStrings.current.commonActions.search,
                    onTrailingClick = { if (searchQuery.isNotBlank()) searchQuery = "" else showSearch = false },
                    trailingDescription = AppStrings.current.commonActions.cancel,
                    modifier = Modifier.readableColumn().padding(start = Spacing.default, end = Spacing.default, top = Spacing.small),
                    focusRequester = focusRequester
                )
            }
            SegmentedToggle(
                labels = tabs,
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                fillWidth = true,
                modifier = Modifier.readableColumn().padding(start = Spacing.default, end = Spacing.default, top = Spacing.small)
            )

            // keep content visible during refresh; SwipeToReload shows the progress indicator

            // Ensure we only show CAMP events here (defensive: viewmodel should already filter)
            val grouped = remember(state.eventsByDay) {
                state.eventsByDay.mapValues { entry ->
                    entry.value.filter { it.event?.type?.equals("CAMP", ignoreCase = true) == true }
                }.filterValues { it.isNotEmpty() }
            }

            // Offline fallback handled in EventsViewModel; UI should not scan storage directly.

            // If search is active, filter across all dates (not limited to planned/past)
            val filteredGrouped = remember(grouped, searchQuery) {
                if (searchQuery.isBlank()) {
                    grouped
                } else {
                    val nq = normalizeForSearch(searchQuery.trim())
                    grouped.flatMap { (dateStr, list) -> list.map { dateStr to it } }
                        .filter { (_dateStr, item) ->
                            val title = item.event?.name ?: ""
                            val titleOk = title.isNotBlank() && normalizeForSearch(title).contains(nq)
                            val body = try { formatHtmlContent(item.event?.description ?: "") } catch (_: Exception) { "" }
                            val bodyOk = body.isNotBlank() && normalizeForSearch(body).contains(nq)
                            val trainers = (item.event?.eventTrainersList ?: emptyList()).joinToString(" ")
                            val trainersOk = trainers.isNotBlank() && normalizeForSearch(trainers).contains(nq)
                            val typeOk = item.event?.type?.let { normalizeForSearch(it).contains(nq) } == true
                            titleOk || bodyOk || trainersOk || typeOk
                        }
                        .groupBy({ it.first }, { it.second })
                        .filterValues { it.isNotEmpty() }
                }
            }

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { tabContentTransitionSpec() },
                label = "eventsTabContent",
                modifier = Modifier.onGloballyPositioned { coords ->
                    val b = coords.boundsInRoot()
                    contentBounds = b
                    if (tutorialActive && tutorialStep in 12..13) TutorialHighlight.rect = b
                }
            ) { tab ->
                var sectionsVisible by remember { mutableStateOf(false) }
                LaunchedEffect(tab) { sectionsVisible = false }
                LaunchedEffect(tab, state.eventsByDay.isNotEmpty()) { if (state.eventsByDay.isNotEmpty()) sectionsVisible = true }

                if (tab == 0) {
                    // Naplánováno: still running or in the future (ascending).
                    // Multi-day camps are keyed by their start date, so a running camp
                    // must be kept here by its end date (until), not the bucket's start date.
                    val plannedCamps = remember(filteredGrouped, today) {
                        filteredGrouped.mapValues { (_, list) ->
                            list.filter { inst ->
                                val end = eventEndDate(inst)
                                end == null || end >= today
                            }
                        }.filterValues { it.isNotEmpty() }
                            .entries.sortedBy { it.key }.associate { it.key to it.value }
                            .values.flatten().sortedBy { it.since }
                    }


                    CampList(
                        camps = plannedCamps,
                        emptyTitle = AppStrings.current.events.noEventsPlanned,
                        emptyIcon = Icons.Outlined.EventBusy,
                        today = today,
                        myPersonId = state.myPersonId,
                        myCoupleIds = state.myCoupleIds,
                        visible = sectionsVisible,
                        isLoading = state.isLoading,
                        onOpenEvent = onOpenEvent
                    )
                } else {
                    // Proběhlé: fully finished events only — a still-running multi-day camp
                    // stays out of here until its end date (until) has passed.
                    val pastCamps = remember(filteredGrouped, today) {
                        filteredGrouped.mapValues { (_, list) ->
                            list.filter { inst ->
                                val end = eventEndDate(inst)
                                end != null && end < today
                            }
                        }.filterValues { it.isNotEmpty() }
                            .toList().sortedByDescending { (dateStr, _) ->
                            try { LocalDate.parse(dateStr) } catch (_: Exception) { LocalDate(1, 1, 1) }
                        }.flatMap { it.second }.sortedByDescending { it.since }
                    }


                    CampList(
                        camps = pastCamps,
                        emptyTitle = AppStrings.current.events.noPastEvents,
                        emptyIcon = Icons.Outlined.History,
                        today = today,
                        myPersonId = state.myPersonId,
                        myCoupleIds = state.myCoupleIds,
                        visible = sectionsVisible,
                        isLoading = state.isLoading,
                        onOpenEvent = onOpenEvent
                    )
                }
            } // AnimatedContent

            state.error?.let { err ->
                PlatformAlertDialog(
                    onDismissRequest = { viewModel.clearError() },
                    title = AppStrings.current.events.errorLoadingEvents,
                    text = err.message,
                    confirm = DialogAction(AppStrings.current.commonActions.ok) { viewModel.clearError() }
                )
            }
        }
    }
}
}

// A multi-day camp is bucketed by its start date, so planned/past membership must be
// decided by its end date (until), otherwise it flips to "past" the day after it starts
// even while still running.
private fun eventEndDate(inst: com.tkolymp.shared.event.EventInstance): LocalDate? {
    val s = inst.until ?: inst.since ?: return null
    return try { LocalDate.parse(s.substringBefore('T')) } catch (_: Exception) { null }
}

/** One camp card per instance, newest first for past events (prototype "Akce"). */
@Composable
private fun CampList(
    camps: List<com.tkolymp.shared.event.EventInstance>,
    emptyTitle: String,
    emptyIcon: androidx.compose.ui.graphics.vector.ImageVector,
    today: LocalDate,
    myPersonId: String?,
    myCoupleIds: List<String>,
    visible: Boolean,
    isLoading: Boolean,
    onOpenEvent: (Long) -> Unit
) {
    // Only the list below the tab header cross-fades and settles in; the header stays put.
    SkeletonCrossfade(camps.isEmpty() && isLoading) { showSkeleton ->
    val contentPadding = PaddingValues(start = Spacing.default, end = Spacing.default, top = 14.dp, bottom = Spacing.default + LocalBottomBarPadding.current)
    if (showSkeleton || camps.isEmpty()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().cardListWidth(1),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(Spacing.medium)
        ) {
            if (showSkeleton) {
                item { SkeletonCampList() }
            } else {
                item { EmptyState(title = emptyTitle, icon = emptyIcon, fullPage = true, modifier = Modifier.fillParentMaxSize()) }
            }
        }
        return@SkeletonCrossfade
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val columns = cardColumnsFor(maxWidth)
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = Modifier.fillMaxSize().cardListWidth(columns),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(Spacing.medium),
        horizontalArrangement = Arrangement.spacedBy(Spacing.medium)
    ) {
        itemsIndexed(camps, key = { _, inst -> inst.id }) { i, inst ->
            StaggeredItem(index = i, visible = visible, modifier = cozyItem()) {
                val event = inst.event
                val monthLabel = campMonth(inst.since).let { m ->
                    val year = parseToLocal(inst.since)?.date?.year
                    if (year != null && year != today.year) "$m $year" else m
                }
                CampCard(
                    cohortColors = event?.eventTargetCohortsList.orEmpty().mapNotNull { tc ->
                        tc.cohort?.colorRgb?.takeIf { it.isNotBlank() }?.let { hex -> try { parseColorOrDefault(hex) } catch (_: Exception) { null } }
                    },
                    dateBig = campDateRange(inst.since, inst.until),
                    dateSmall = monthLabel,
                    name = event?.name.orEmpty(),
                    place = event?.locationText?.takeIf { it.isNotBlank() } ?: event?.location?.name.orEmpty(),
                    registeredLabel = if (isRegisteredBy(inst, myPersonId, myCoupleIds)) AppStrings.current.registration.signedUp else null,
                    onClick = { event?.id?.let(onOpenEvent) },
                    whenLabel = campWhenLabel(inst, today)
                )
            }
        }
    }
    }
    }
}
