package com.tkolymp.tkolympapp.screens
import com.tkolymp.tkolympapp.components.platform.DialogAction
import com.tkolymp.tkolympapp.components.platform.PlatformAlertDialog
import com.tkolymp.tkolympapp.components.rememberManageCreateAction
import com.tkolymp.tkolympapp.components.BarAction
import com.tkolymp.tkolympapp.components.PlatformTopBar
import androidx.compose.foundation.layout.PaddingValues
import com.tkolymp.tkolympapp.components.skeleton.SkeletonNoticeList
import com.tkolymp.shared.utils.daysSince
import com.tkolymp.shared.utils.formatShortDate
import com.tkolymp.shared.utils.parseToLocal
import com.tkolymp.tkolympapp.components.AppTopBar
import com.tkolymp.tkolympapp.components.NoticeCard
import com.tkolymp.tkolympapp.components.SearchField
import com.tkolymp.tkolympapp.components.SegmentedToggle
import com.tkolymp.tkolympapp.ui.theme.Spacing
import kotlinx.datetime.todayIn
import com.tkolymp.tkolympapp.SwipeToReload
import com.tkolymp.tkolympapp.components.EmptyState
import com.tkolymp.tkolympapp.components.ManageCreateAction

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import com.tkolymp.tkolympapp.components.cardColumnsFor
import com.tkolymp.tkolympapp.components.cardListWidth
import com.tkolymp.tkolympapp.components.readableColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import com.tkolymp.tkolympapp.components.AlertDialog
import com.tkolymp.tkolympapp.components.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import com.tkolymp.tkolympapp.components.Scaffold
import com.tkolymp.tkolympapp.components.TextButton
import com.tkolymp.tkolympapp.components.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import com.tkolymp.tkolympapp.components.TextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import com.tkolymp.tkolympapp.components.Icon
import com.tkolymp.tkolympapp.components.IconButton
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.tkolymp.shared.tutorial.TutorialManager
import com.tkolymp.tkolympapp.TutorialHighlight
import com.tkolymp.tkolympapp.util.SkeletonCrossfade
import com.tkolymp.tkolympapp.util.cozyItem
import com.tkolymp.tkolympapp.util.StaggeredItem
import com.tkolymp.tkolympapp.util.tabContentTransitionSpec
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.utils.formatHtmlContent
import com.tkolymp.shared.viewmodels.BoardViewModel
import com.tkolymp.tkolympapp.util.normalizeForSearch
import kotlinx.coroutines.launch
import androidx.compose.material.icons.outlined.Campaign

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardScreen(bottomPadding: Dp = 0.dp, onOpenNotice: (Long) -> Unit = {}, onCreateNotice: ((sticky: Boolean) -> Unit)? = null) {
    val viewModel = viewModel { BoardViewModel() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val tabs = listOf(AppStrings.current.boardTabs.news, AppStrings.current.boardTabs.permanentBoard)
    val scope = rememberCoroutineScope()

    val tutorialActive by TutorialManager.isActive.collectAsStateWithLifecycle()
    val tutorialStep by TutorialManager.currentStep.collectAsStateWithLifecycle()

    var contentBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var localSelectedTab by rememberSaveable { mutableIntStateOf(state.selectedTab) }

    LaunchedEffect(state.selectedTab) {
        if (localSelectedTab != state.selectedTab) localSelectedTab = state.selectedTab
    }

    LaunchedEffect(tutorialStep, tutorialActive) {
        if (!tutorialActive || tutorialStep !in 10..11) return@LaunchedEffect
        localSelectedTab = if (tutorialStep == 11) 1 else 0
    }

    LaunchedEffect(tutorialStep, tutorialActive, contentBounds) {
        if (!tutorialActive || tutorialStep !in 10..11) return@LaunchedEffect
        contentBounds?.let { TutorialHighlight.rect = it }
    }

    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        viewModel.markAsSeen()
    }

    LaunchedEffect(showSearch) {
        if (showSearch) {
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    // No page-wide width cap: on a wide iPad window the notices sit in two columns (cardColumnsFor); the search
    // field and the tab toggle keep the readable width themselves.
    Scaffold(
        readableWidth = false,
        topBar = {
            PlatformTopBar(
                title = AppStrings.current.navigation.board,
                actions = listOfNotNull(
                    rememberManageCreateAction(
                        AppStrings.current.management.newAnnouncement,
                        onCreateNotice?.let { create -> { create(localSelectedTab == 1) } }
                    ),
                    BarAction(if (showSearch) Icons.Filled.Close else Icons.Filled.Search, AppStrings.current.commonActions.search) { showSearch = !showSearch }
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding()),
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
                selectedIndex = localSelectedTab,
                onSelect = { localSelectedTab = it },
                fillWidth = true,
                modifier = Modifier.readableColumn().padding(start = Spacing.default, end = Spacing.default, top = Spacing.small)
            )

            LaunchedEffect(localSelectedTab) {
                viewModel.selectTab(localSelectedTab)
                scope.launch { viewModel.loadAnnouncements(forceRefresh = false) }
            }

            SwipeToReload(
                isRefreshing = state.isLoading,
                onRefresh = {
                    scope.launch { viewModel.loadAnnouncements(forceRefresh = true) }
                },
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                AnimatedContent(
                    targetState = localSelectedTab,
                    transitionSpec = { tabContentTransitionSpec() },
                    label = "boardTabContent",
                    modifier = Modifier.onGloballyPositioned { coords ->
                        val b = coords.boundsInRoot()
                        contentBounds = b
                        if (tutorialActive && tutorialStep == 10) TutorialHighlight.rect = b
                    }
                ) { tab ->
                    var listVisible by remember { mutableStateOf(false) }
                    LaunchedEffect(tab) { listVisible = false }
                    val announcements = if (tab == 1) state.permanentAnnouncements else state.currentAnnouncements
                    LaunchedEffect(tab, announcements.isNotEmpty()) { if (announcements.isNotEmpty()) listVisible = true }
                    val previews = state.bodyPreviews
                    val filtered = remember(announcements, searchQuery, previews) {
                        val q = searchQuery.trim()
                        if (q.isBlank()) announcements
                        else {
                            val nq = normalizeForSearch(q)
                            announcements.filter { a ->
                                val titleOk = a.title?.let { normalizeForSearch(it).contains(nq) } == true
                                val bodyOk = try { normalizeForSearch(previews[a.id] ?: formatHtmlContent(a.body ?: "")).contains(nq) } catch (_: Exception) { false }
                                titleOk || bodyOk
                            }
                        }
                    }
                    SkeletonCrossfade(filtered.isEmpty() && state.isLoading) { showSkeleton ->
                    if (showSkeleton) {
                        SkeletonNoticeList()
                    } else if (filtered.isEmpty()) {
                        EmptyState(title = AppStrings.current.announcements.noAnnouncementsToShow, icon = Icons.Outlined.Campaign, fullPage = true)
                    } else {
                        val today = remember { kotlin.time.Clock.System.todayIn(com.tkolymp.shared.utils.systemTimeZone()) }
                        val strings = AppStrings.current
                        BoxWithConstraints(Modifier.fillMaxSize()) {
                        val columns = cardColumnsFor(maxWidth)
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columns),
                            modifier = Modifier.cardListWidth(columns),
                            contentPadding = PaddingValues(start = Spacing.default, end = Spacing.default, top = 14.dp, bottom = Spacing.default + bottomPadding),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // The newest (featured) notice keeps a full row.
                            itemsIndexed(filtered, key = { _, a -> a.id }, span = { i, _ -> GridItemSpan(if (i == 0) maxLineSpan else 1) }) { i, a ->
                                StaggeredItem(index = i, visible = listVisible, modifier = cozyItem()) {
                                    val authorName = listOfNotNull(a.author?.uJmeno, a.author?.uPrijmeni).joinToString(" ").trim()
                                    val age = daysSince(a.createdAt, today)
                                    val ago = when {
                                        age == null -> null
                                        age == 0 -> strings.timeline.today
                                        age < 14 -> strings.announcements.daysAgo.replace("%d", age.toString())
                                        else -> parseToLocal(a.createdAt)?.let { formatShortDate(it.date) }
                                    }
                                    NoticeCard(
                                        authorName = authorName,
                                        authorImageUrl = a.author?.imageUrl,
                                        meta = listOfNotNull(a.unpublishedLabel(), authorName.takeIf { it.isNotBlank() }, ago).joinToString(" · "),
                                        title = a.title ?: strings.dialogs.noName,
                                        body = previews[a.id] ?: remember(a.id, a.body) { formatHtmlContent(a.body ?: "") },
                                        onClick = { a.id.toLongOrNull()?.let { nid -> onOpenNotice(nid) } },
                                        featured = i == 0,
                                        badge = strings.announcements.newBadge.takeIf { i == 0 && age != null && age <= 3 }
                                    )
                                }
                            }
                        }
                        }
                    }
                    }
                }
            }

            if (state.error != null) {
                PlatformAlertDialog(
                    onDismissRequest = { viewModel.clearError() },
                    title = AppStrings.current.announcements.errorLoadingAnnouncements,
                    text = state.error?.message ?: AppStrings.current.errorMessages.unknownError,
                    confirm = DialogAction(AppStrings.current.commonActions.ok) { viewModel.clearError() }
                )
            }
        }
    }
}

