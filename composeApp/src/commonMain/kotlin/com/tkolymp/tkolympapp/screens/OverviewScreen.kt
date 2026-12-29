package com.tkolymp.tkolympapp.screens

import com.tkolymp.shared.utils.withImageWidth
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import com.tkolymp.tkolympapp.components.HorizontalDivider
import com.tkolymp.tkolympapp.components.skeleton.SkeletonTimelineRows
import com.tkolymp.tkolympapp.components.skeleton.SkeletonAnnouncementTiles
import com.tkolymp.tkolympapp.components.skeleton.SkeletonContainer
import com.tkolymp.tkolympapp.components.skeleton.SkeletonCampCard
import com.tkolymp.tkolympapp.components.skeleton.SkeletonCountdownCard
import com.tkolymp.tkolympapp.components.SectionHeader
import com.tkolymp.tkolympapp.components.timelineInfo
import com.tkolymp.tkolympapp.components.campDateRange
import com.tkolymp.tkolympapp.components.campMonth
import com.tkolymp.tkolympapp.components.isRegisteredBy
import com.tkolymp.tkolympapp.components.pressClickable
import com.tkolymp.tkolympapp.components.SectionLabel
import com.tkolymp.tkolympapp.components.CountdownCard
import com.tkolymp.tkolympapp.components.cardLineBorder
import com.tkolymp.tkolympapp.components.surfaceCardColors
import com.tkolymp.tkolympapp.ui.theme.BrandLightPrimary
import com.tkolymp.tkolympapp.ui.theme.Spacing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.tkolymp.tkolympapp.components.EmptyState
import com.tkolymp.tkolympapp.components.InitialsAvatar
import com.tkolymp.tkolympapp.components.parseColorOrDefault
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import com.tkolymp.tkolympapp.components.LinearProgressIndicator
import com.tkolymp.tkolympapp.components.Icon
import androidx.compose.material3.MaterialTheme
import com.tkolymp.tkolympapp.components.Scaffold
import androidx.compose.material3.Text
import com.tkolymp.tkolympapp.components.TextButton
import com.tkolymp.tkolympapp.components.AppTopBar
import com.tkolymp.tkolympapp.components.PlatformTopBar
import com.tkolymp.tkolympapp.components.AttendancePendingBanner
import com.tkolymp.tkolympapp.components.CampCard
import com.tkolymp.tkolympapp.components.InfoBanner
import com.tkolymp.tkolympapp.components.TimelineDot
import com.tkolymp.tkolympapp.components.TimelineRow
import com.tkolymp.tkolympapp.components.successColor
import com.tkolymp.tkolympapp.components.successContainerColor
import androidx.compose.runtime.Composable
import com.tkolymp.tkolympapp.util.SkeletonCrossfade
import com.tkolymp.tkolympapp.util.cozyContentSize
import com.tkolymp.tkolympapp.util.cozyItem
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import com.tkolymp.tkolympapp.util.StaggeredItem
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.tutorial.TutorialManager
import com.tkolymp.shared.utils.formatFullCalendarDate
import com.tkolymp.shared.utils.parseToLocal
import com.tkolymp.shared.utils.translateEventType
import com.tkolymp.shared.utils.durationMinutes
import com.tkolymp.shared.utils.getLocalizedMonthName
import kotlinx.datetime.todayIn
import kotlinx.datetime.number
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material.icons.outlined.EventAvailable
import com.tkolymp.shared.viewmodels.BirthdayEntry
import com.tkolymp.shared.viewmodels.OverviewViewModel
import com.tkolymp.shared.viewmodels.TrainerAttendanceViewModel
import com.tkolymp.shared.viewmodels.minutesUntil
import com.tkolymp.shared.utils.formatTimes
import com.tkolymp.shared.event.EventInstance
import com.tkolymp.shared.event.firstTrainerOrEmpty
import kotlin.time.Clock
import com.tkolymp.tkolympapp.SwipeToReload
import com.tkolymp.tkolympapp.TutorialHighlight
import com.tkolymp.tkolympapp.components.LessonView
import com.tkolymp.tkolympapp.components.RenderSingleEventCard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import com.tkolymp.shared.competitivedata.FederationEventSummary
import com.tkolymp.tkolympapp.components.ErrorBanner
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.EmojiEvents

/** Whether Overview has already played its intro settle-in during this app session. */
private var overviewIntroPlayed = false

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun OverviewScreen(
    bottomPadding: Dp = 0.dp,
    onOpenEvent: (Long, Long?) -> Unit = { _, _ -> },
    onOpenRozpis: (Long, Long?) -> Unit = { _, _ -> },
    onOpenNotice: (Long) -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    onOpenBoard: () -> Unit = {},
    onOpenEvents: () -> Unit = {},
    onOpenPerson: (String) -> Unit = {},
    onOpenCompetitions: () -> Unit = {},
    onOpenPayments: () -> Unit = {},
    onOpenFederationEvent: (Long) -> Unit = {},
    onOpenAttendance: () -> Unit = {}
) {
    Scaffold(
        appleTypography = false, // Overview's design is fixed (owner rule); keep its type scale.
        topBar = {
            PlatformTopBar(
                title = AppStrings.current.navigation.overview,
                subtitle = remember { overviewSubtitle() }
            )
        }
    ) { padding ->
        val listState = rememberLazyListState()
        val viewModel = viewModel { OverviewViewModel() }
        val state by viewModel.state.collectAsStateWithLifecycle()
        val scope = rememberCoroutineScope()

        val attendanceViewModel = viewModel { TrainerAttendanceViewModel() }
        val attendance by attendanceViewModel.state.collectAsStateWithLifecycle()

        LaunchedEffect(Unit) {
            viewModel.loadOverview(forceRefresh = false)
        }
        // Re-runs on every return to Overview; the service cache is dropped after each saved attendance.
        LaunchedEffect(Unit) { attendanceViewModel.load() }

        // The first time Overview is shown in this app session it always settles in, even when cached data is
        // already there; returning to it later (e.g. back from a detail screen) shows immediately instead of replaying.
        var cardsVisible by remember { mutableStateOf(state.hasContent && overviewIntroPlayed) }
        LaunchedEffect(state.isLoading) {
            if (!state.isLoading) {
                cardsVisible = true
                overviewIntroPlayed = true
            }
        }

        val tutorialActive by TutorialManager.isActive.collectAsStateWithLifecycle()
        val tutorialStep by TutorialManager.currentStep.collectAsStateWithLifecycle()

        // A category without items is not shown at all; while loading it stays so its spinner can appear.
        val sectionKeys = buildList {
            if (attendance.isTrainer && attendance.pendingEventCount > 0) add("attendance")
            if (state.trainingSelectedDate != null || state.nextTraining != null || state.isLoading) add("trainings")
            if (state.paymentDaysUntilDue != null) add("payment")
            if (state.recentAnnouncements.isNotEmpty() || state.isLoading) add("board")
            if (state.campsMapByDay.isNotEmpty() || state.isLoading) add("camps")
            if (state.nearestCompetitions.isNotEmpty() || state.isCompetitionLoading) add("competition")
            if (state.upcomingBirthdays.isNotEmpty()) add("birthdays")
        }

        // The banner usually arrives after the first layout. The list keeps its current first item in place when an
        // item is inserted above it, which would leave the banner just above the screen; unless the user has
        // already scrolled, go back to the top so it is seen.
        val showAttendance = "attendance" in sectionKeys
        LaunchedEffect(showAttendance) {
            if (showAttendance && listState.firstVisibleItemIndex <= 1 && listState.firstVisibleItemScrollOffset == 0) {
                listState.scrollToItem(0)
            }
        }

        // Always-fresh bounds per section — updated unconditionally by onGloballyPositioned
        var boundsNextTraining by remember { mutableStateOf<Rect?>(null) }
        var boundsUpcoming by remember { mutableStateOf<Rect?>(null) }
        var boundsBoard by remember { mutableStateOf<Rect?>(null) }
        var boundsCamps by remember { mutableStateOf<Rect?>(null) }
        var boundsCompetitions by remember { mutableStateOf<Rect?>(null) }
        var boundsBirthdays by remember { mutableStateOf<Rect?>(null) }

        LaunchedEffect(tutorialStep, tutorialActive) {
            if (!tutorialActive || tutorialStep !in 1..6) return@LaunchedEffect
            // Sections are lazy items, so scroll to one (composing it) before reading its bounds.
            // Hidden (empty) sections are skipped, so the item index is looked up by key.
            val index = sectionKeys.indexOf(
                when (tutorialStep) { 1, 2 -> "trainings"; 3 -> "board"; 4 -> "camps"; 5 -> "competition"; else -> "birthdays" }
            )
            if (index < 0) return@LaunchedEffect
            listState.animateScrollToItem(index)
            // layout takes another frame to settle after the scroll
            delay(200)

            val bounds = when (tutorialStep) {
                1 -> boundsNextTraining ?: boundsUpcoming; 2 -> boundsUpcoming; 3 -> boundsBoard
                4 -> boundsCamps; 5 -> boundsCompetitions; else -> boundsBirthdays
            }
            if (bounds != null) TutorialHighlight.rect = bounds
        }

        SwipeToReload(
            isRefreshing = state.isLoading,
            onRefresh = {
                scope.launch { viewModel.loadOverview(forceRefresh = true) }
                scope.launch { attendanceViewModel.load(forceRefresh = true) }
            },
            modifier = Modifier.padding(top = padding.calculateTopPadding(), bottom = bottomPadding)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomPadding),
                verticalArrangement = Arrangement.Top,
                horizontalAlignment = Alignment.Start
            ) {

            val announcements = state.recentAnnouncements

            if ("attendance" in sectionKeys) item(key = "attendance") {
                AttendancePendingBanner(
                    pendingEvents = attendance.pendingEventCount,
                    pendingPeople = attendance.pendingPeopleCount,
                    onClick = onOpenAttendance,
                    modifier = cozyItem().padding(start = Spacing.default, end = Spacing.default, top = Spacing.default)
                )
            }

            // Trainings section
            if ("trainings" in sectionKeys) item(key = "trainings") {
            Column(cozyItem().cozyContentSize()) {
            state.nextTraining?.let { next ->
                NextTrainingHero(
                    instance = next,
                    onClick = { next.event?.id?.let { onOpenEvent(it, next.id) } },
                    modifier = Modifier
                        .padding(start = Spacing.default, end = Spacing.default, top = 14.dp)
                        .onGloballyPositioned { coords ->
                            val b = coords.boundsInRoot()
                            boundsNextTraining = b
                            if (tutorialActive && tutorialStep == 1) TutorialHighlight.rect = b
                        }
                )
            }
            Column(
                modifier = Modifier
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInRoot()
                        boundsUpcoming = b
                        if (tutorialActive && tutorialStep == 2) TutorialHighlight.rect = b
                    }
            ) {
            SectionLabel(
                text = state.trainingSelectedDate?.let { dateHeader(it, state.todayString, state.tomorrowString) }
                    ?: AppStrings.current.overview.upcomingTrainings,
                actionLabel = AppStrings.current.navigation.calendar,
                onAction = onOpenCalendar
            )

            Column(modifier = Modifier.padding(horizontal = Spacing.medium)) {
                SkeletonCrossfade(state.trainingSelectedDate == null && state.isLoading) { showSkeleton ->
                if (state.trainingSelectedDate == null && !state.isLoading) {
                    EmptyState(title = AppStrings.current.timeline.nothingPlanned, icon = Icons.Outlined.EventBusy)
                } else if (showSkeleton || state.trainingSelectedDate == null) {
                    SkeletonTimelineRows()
                } else {
                    val date = state.trainingSelectedDate ?: return@SkeletonCrossfade
                    val dayItems = remember(state.trainingLessonsByTrainer, state.trainingOtherEvents) {
                        (state.trainingLessonsByTrainer.values.flatten() + state.trainingOtherEvents).sortedBy { it.since ?: "" }
                    }
                    Column(modifier = Modifier.padding(vertical = Spacing.xs)) {
                        val primary = MaterialTheme.colorScheme.primary
                        val muted = MaterialTheme.colorScheme.onSurfaceVariant
                        val ok = successColor()
                        val freeLabel = AppStrings.current.overview.freeLesson
                        dayItems.forEachIndexed { i, inst ->
                            val info = timelineInfo(inst, state.myPersonId, state.myCoupleIds)
                            StaggeredItem(index = i, visible = cardsVisible) {
                                TimelineRow(
                                    time = formatTimes(inst.since, null),
                                    dot = when {
                                        info.isFree -> TimelineDot.Free
                                        info.cohortColor != null -> TimelineDot.Filled(info.cohortColor)
                                        info.isMine -> TimelineDot.Filled(primary)
                                        else -> TimelineDot.Filled(muted)
                                    },
                                    title = if (info.isFree) freeLabel else info.title,
                                    subtitle = info.subtitle,
                                    isFirst = i == 0,
                                    isLast = i == dayItems.lastIndex,
                                    onClick = { inst.event?.id?.let { onOpenEvent(it, inst.id) } },
                                    titleColor = if (info.isFree) ok else MaterialTheme.colorScheme.onSurface,
                                    strikeThrough = inst.isCancelled
                                )
                            }
                        }
                        val freeCount = dayItems.count { timelineInfo(it, state.myPersonId, state.myCoupleIds).isFree }
                        if (freeCount > 0) {
                            InfoBanner(
                                icon = Icons.Outlined.EventAvailable,
                                text = when (date) {
                                    state.todayString -> AppStrings.current.overview.freeLessonsToday
                                    state.tomorrowString -> AppStrings.current.overview.freeLessonsTomorrow
                                    else -> AppStrings.current.overview.freeLessonsLater
                                }.replace("%d", freeCount.toString()),
                                containerColor = successContainerColor(),
                                contentColor = ok,
                                modifier = Modifier.padding(start = 66.dp, top = Spacing.xs),
                                onClick = onOpenCalendar
                            )
                        }
                    }
                }
                }
            }
            }
            } // Trainings section
            }

            state.paymentDaysUntilDue?.let { days ->
                item(key = "payment") {
                    PaymentDueBanner(
                        daysUntilDue = days,
                        dueInLabel = AppStrings.current.misc.paymentDueLabel(days),
                        overdueLabel = AppStrings.current.misc.paymentOverdue,
                        payLabel = AppStrings.current.overview.pay,
                        onPay = onOpenPayments,
                        modifier = cozyItem().padding(start = Spacing.default, end = Spacing.default, top = Spacing.default)
                    )
                }
            }

            // Board announcements
            if ("board" in sectionKeys) item(key = "board") {
            Column(
                modifier = cozyItem().cozyContentSize()
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInRoot()
                        boundsBoard = b
                        if (tutorialActive && tutorialStep == 3) TutorialHighlight.rect = b
                    }
            ) {
            SectionHeader(
                title = AppStrings.current.overview.fromTheBoard,
                actionLabel = if (announcements.isEmpty()) AppStrings.current.overview.browseOthers else AppStrings.current.overview.more,
                onAction = onOpenBoard
            )
            val plainBodies = state.announcementPreviews
            Column {
                SkeletonCrossfade(announcements.isEmpty() && state.isLoading) { showSkeleton ->
                if (announcements.isEmpty()) {
                    if (showSkeleton) {
                        SkeletonAnnouncementTiles()
                    } else {
                        EmptyState(title = AppStrings.current.timeline.nothingPlanned, icon = Icons.Outlined.EventBusy)
                    }
                } else {
                    val newsListState = rememberLazyListState()
                    LazyRow(
                        state = newsListState,
                        flingBehavior = rememberSnapFlingBehavior(newsListState),
                        contentPadding = PaddingValues(horizontal = Spacing.default),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(announcements, key = { _, a -> a.id }) { i, a ->
                            StaggeredItem(index = i, visible = cardsVisible, modifier = cozyItem()) {
                                val authorName = listOfNotNull(a.author?.uJmeno, a.author?.uPrijmeni).joinToString(" ").trim()
                                Card(
                                    modifier = Modifier
                                        .width(262.dp)
                                        .pressClickable { a.id.toLongOrNull()?.let { nid -> onOpenNotice(nid) } },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = surfaceCardColors(),
                                    border = cardLineBorder()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        if (authorName.isNotEmpty()) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                InitialsAvatar(name = authorName, size = 22.dp, fontSize = 9.sp, imageUrl = withImageWidth(a.author?.imageUrl, 64))
                                                Spacer(modifier = Modifier.width(Spacing.small))
                                                Text(
                                                    authorName,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(10.dp))
                                        }
                                        Text(
                                            a.title ?: AppStrings.current.dialogs.noName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(Spacing.xs))
                                        val plainBody = (plainBodies[a.id] ?: "").let { if (it.isNotBlank()) "$it..." else it }
                                        Text(
                                            plainBody,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                }
            }
            } // Board section
            }

            // Camps section
            if ("camps" in sectionKeys) item(key = "camps") {
            Column(
                modifier = cozyItem().cozyContentSize()
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInRoot()
                        boundsCamps = b
                        if (tutorialActive && tutorialStep == 4) TutorialHighlight.rect = b
                    }
            ) {
            SectionHeader(
                title = AppStrings.current.overview.upcomingCamps,
                actionLabel = if (state.campsMapByDay.isEmpty()) AppStrings.current.overview.browseOthers else AppStrings.current.overview.more,
                onAction = onOpenEvents
            )
            Column(modifier = Modifier.padding(horizontal = Spacing.medium)) {
                SkeletonCrossfade(state.campsMapByDay.isEmpty() && state.isLoading) { showSkeleton ->
                if (state.campsMapByDay.isEmpty()) {
                    if (showSkeleton) {
                        SkeletonContainer { SkeletonCampCard() }
                    } else {
                        EmptyState(title = AppStrings.current.timeline.nothingPlanned, icon = Icons.Outlined.EventBusy)
                    }
                } else {
                    val campsMapList = remember(state.campsMapByDay) { state.campsMapByDay.entries.toList() }
                    val handleCampEventClick = remember(onOpenEvent) { { id: Long, instId: Long? -> onOpenEvent(id, instId) } }
                    campsMapList.forEachIndexed { i, (date, list) ->
                        StaggeredItem(index = i, visible = cardsVisible) {
                            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                                val dayBirthdays = state.birthdaysByDay[date] ?: emptyList()
                                if (dayBirthdays.isNotEmpty()) {
                                    DateHeaderWithBirthdays(dateHeader(date, state.todayString, state.tomorrowString), dayBirthdays)
                                    Spacer(modifier = Modifier.height(Spacing.xs))
                                }
                                list.forEach { item ->
                                    CampCard(
                                        cohortColors = remember(item) {
                                            item.event?.eventTargetCohortsList.orEmpty().mapNotNull { tc ->
                                                tc.cohort?.colorRgb?.takeIf { it.isNotBlank() }?.let { hex -> try { parseColorOrDefault(hex) } catch (_: Exception) { null } }
                                            }
                                        },
                                        dateBig = campDateRange(item.since, item.until),
                                        dateSmall = campMonth(item.since),
                                        name = item.event?.name.orEmpty(),
                                        place = listOfNotNull(
                                            translateEventType(item.event?.type),
                                            item.event?.locationText?.takeIf { it.isNotBlank() } ?: item.event?.location?.name?.takeIf { it.isNotBlank() }
                                        ).joinToString(" · "),
                                        registeredLabel = if (isRegisteredBy(item, state.myPersonId, state.myCoupleIds)) AppStrings.current.registration.signedUp else null,
                                        onClick = { item.event?.id?.let { handleCampEventClick(it, item.id) } },
                                        modifier = Modifier.padding(vertical = Spacing.xs)
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }
            } // Camps section
            }
            // Nearest competition section
            if ("competition" in sectionKeys) item(key = "competition") {
            Column(
                modifier = cozyItem().cozyContentSize()
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInRoot()
                        boundsCompetitions = b
                        if (tutorialActive && tutorialStep == 5) TutorialHighlight.rect = b
                    }
            ) {
                SectionHeader(
                    title = AppStrings.current.competition.nearestCompetition,
                    actionLabel = AppStrings.current.overview.more,
                    onAction = onOpenCompetitions
                )
                Column(modifier = Modifier.padding(horizontal = Spacing.medium)) {
                    val comps = state.nearestCompetitions
                    SkeletonCrossfade(comps.isEmpty() && state.isCompetitionLoading) { showSkeleton ->
                    if (showSkeleton) {
                        SkeletonCountdownCard()
                    } else if (comps.isEmpty()) {
                        EmptyState(title = AppStrings.current.competition.noUpcoming, icon = Icons.Outlined.EmojiEvents)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                            comps.forEachIndexed { i, comp ->
                                StaggeredItem(index = i, visible = cardsVisible) {
                                    NearestCompetitionCard(event = comp, onOpen = { onOpenFederationEvent(comp.id) })
                                }
                            }
                        }
                    }
                    }
                }
            }
            }
            // Upcoming birthdays
            if ("birthdays" in sectionKeys) item(key = "birthdays") {
            Column(
                modifier = cozyItem().cozyContentSize()
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInRoot()
                        boundsBirthdays = b
                        if (tutorialActive && tutorialStep == 6) TutorialHighlight.rect = b
                    }
            ) {
            SectionHeader(title = AppStrings.current.profile.birthdays)
            Column(modifier = Modifier.padding(horizontal = Spacing.default)) {
                if (state.upcomingBirthdays.isEmpty()) {
                    EmptyState(title = AppStrings.current.timeline.nothingPlanned, icon = Icons.Outlined.EventBusy)
                } else {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = surfaceCardColors(),
                        border = cardLineBorder()
                    ) {
                    state.upcomingBirthdays.forEachIndexed { i, entry ->
                        StaggeredItem(index = i, visible = cardsVisible) {
                        val isBirthdayToday = entry.days == 0
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isBirthdayToday) MaterialTheme.colorScheme.tertiaryContainer else Color.Transparent)
                                    .pressClickable(0.99f) { onOpenPerson(entry.personId) }
                                    .padding(horizontal = Spacing.default, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val cohortColors = remember(entry.cohortColors) {
                                    entry.cohortColors.mapNotNull { hex ->
                                        try { parseColorOrDefault(hex) } catch (_: Exception) { null }
                                    }
                                }
                                // Cohort-coloured ring around the avatar (first cohort colour, primary as fallback)
                                val ringColor = cohortColors.firstOrNull() ?: MaterialTheme.colorScheme.primary
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .border(2.dp, ringColor, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    InitialsAvatar(name = entry.name, size = 32.dp, fontSize = 12.sp, imageUrl = entry.imageUrl)
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        entry.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val subtitleColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        val yearPart = entry.birthYear?.toString() ?: ""
                                        val agePart = entry.turningAge?.let { AppStrings.current.profile.turnsAge.replace("%d", it.toString()) } ?: ""
                                        val subtitle = listOf(yearPart, agePart).filter { it.isNotEmpty() }.joinToString(" · ")
                                        if (subtitle.isNotEmpty()) {
                                            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = subtitleColor)
                                        }
                                    }
                                }
                                if (isBirthdayToday) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Cake, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(Spacing.xs))
                                        Text(AppStrings.current.timeline.today, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    }
                                } else {
                                    Text(
                                        AppStrings.current.overview.inDaysLabel(entry.days),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = Spacing.small)
                                    )
                                }
                            }
                        } // StaggeredItem birthday
                    }
                    } // Card
                }
            }
            } // Birthdays section
            }
            if (sectionKeys.isEmpty() && !state.isLoading && state.error == null) {
                item(key = "empty") {
                    Box(cozyItem()) { EmptyState(title = AppStrings.current.timeline.nothingPlanned, icon = Icons.Outlined.EventBusy) }
                }
            }
            if (state.error != null) {
                item(key = "status") {
                    Box(cozyItem()) { state.error?.let { ErrorBanner(error = it) } }
                }
            }
        }
    }
}

}

/** Primary-coloured "next training" card with a countdown, as in the 1b prototype. */
@Composable
private fun NextTrainingHero(instance: EventInstance, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val strings = AppStrings.current.overview
    val countdown = minutesUntil(instance.since, Clock.System.now())?.let { m ->
        if (m >= 60) strings.inHoursMinutes.replaceFirst("%d", (m / 60).toString()).replaceFirst("%d", (m % 60).toString())
        else strings.inMinutes.replace("%d", m.toString())
    }
    val event = instance.event
    val trainer = event.firstTrainerOrEmpty()
    val heading = event?.name?.takeIf { it.isNotBlank() } ?: trainer
    val place = event?.locationText?.takeIf { it.isNotBlank() } ?: event?.location?.name?.takeIf { it.isNotBlank() }
    val meta = listOfNotNull(place, trainer.takeIf { it.isNotEmpty() && it != heading }).joinToString(" · ")

    Card(
        modifier = modifier.fillMaxWidth().pressClickable(0.985f, onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = BrandLightPrimary, contentColor = Color.White)
    ) {
        Box {
        Box(
            modifier = Modifier.align(Alignment.TopEnd).padding(14.dp).size(36.dp).background(Color.White.copy(alpha = 0.2f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.ArrowOutward, contentDescription = null, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 16.dp)) {
            Text(
                listOfNotNull(strings.nextTraining, countdown).joinToString(" · ").uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            Spacer(modifier = Modifier.height(Spacing.small))
            Text(
                formatTimes(instance.since, instance.until).replace(" - ", " – "),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(Spacing.medium))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (trainer.isNotEmpty()) {
                    InitialsAvatar(name = trainer, size = 30.dp, fontSize = 12.sp, imageUrl = event?.eventTrainerImageUrls?.firstOrNull())
                    Spacer(modifier = Modifier.width(10.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(heading, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        }
    }
}

@Composable
private fun PaymentDueBanner(
    daysUntilDue: Int,
    dueInLabel: String,
    overdueLabel: String,
    payLabel: String,
    onPay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isOverdue = daysUntilDue < 0
    InfoBanner(
        icon = Icons.Filled.Payments,
        text = if (isOverdue) overdueLabel else dueInLabel,
        containerColor = if (isOverdue) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = if (isOverdue) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = modifier,
        action = payLabel,
        onClick = onPay
    )
}

@Composable
private fun DateHeaderWithBirthdays(header: String, birthdays: List<BirthdayEntry>) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(header, style = MaterialTheme.typography.titleMedium)
        if (birthdays.isNotEmpty()) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Filled.Cake,
                contentDescription = AppStrings.current.profile.birthdays,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = birthdays.joinToString(", ") { it.name },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
}

private fun dateHeader(date: String, todayString: String, tomorrowString: String): String {
    return when (date) {
        todayString -> AppStrings.current.timeline.today.lowercase()
        tomorrowString -> AppStrings.current.timeline.tomorrow.lowercase()
        else -> {
            val ld = try { LocalDate.parse(date) } catch (_: Exception) { null }
            if (ld == null) date else {
                val todayYear = try { LocalDate.parse(todayString).year } catch (_: Exception) { -1 }
                formatFullCalendarDate(ld, AppStrings.currentLanguage.code, ld.year != todayYear)
            }
        }
    }
}

@Composable
internal fun NearestCompetitionCard(event: FederationEventSummary, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val strings = AppStrings.current
    val start = try { LocalDate.parse(event.startDate.take(10)) } catch (_: Exception) { null }
    val today = kotlin.time.Clock.System.todayIn(com.tkolymp.shared.utils.systemTimeZone())
    val dayCount = start?.let { (it.toEpochDays() - today.toEpochDays()).toInt().coerceAtLeast(0) }
    val days = dayCount?.toString().orEmpty()
    val date = start?.let { "${it.day}. ${it.month.number}." }.orEmpty()
    val where = listOfNotNull(event.place, event.country).distinct().joinToString(", ")
    CountdownCard(
        days = days,
        daysUnit = dayCount?.let { strings.overview.daysUnitFor(it) } ?: strings.overview.daysUnit,
        title = event.name ?: "—",
        meta = listOf(date, where).filter { it.isNotBlank() }.joinToString(" · "),
        footnote = event.competitionCount.takeIf { it > 0 }?.let { "${strings.danceOrg.competitionsCount}: $it" },
        onClick = onOpen,
        modifier = modifier,
        strikeThrough = event.isCancelled
    )
}

private fun overviewSubtitle(): String {
    val today = kotlin.time.Clock.System.todayIn(com.tkolymp.shared.utils.systemTimeZone())
    return formatFullCalendarDate(today, AppStrings.currentLanguage.code, false)
}
