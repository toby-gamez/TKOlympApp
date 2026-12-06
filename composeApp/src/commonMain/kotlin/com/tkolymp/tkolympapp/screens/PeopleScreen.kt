package com.tkolymp.tkolympapp.screens

// no manual refresh button
 
import com.tkolymp.tkolympapp.components.BarAction
import com.tkolymp.tkolympapp.components.PlatformTopBar
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight
import com.tkolymp.tkolympapp.components.skeleton.SkeletonList
import com.tkolymp.tkolympapp.components.AppTopBar
import com.tkolymp.tkolympapp.components.QuickChip
import com.tkolymp.tkolympapp.components.SearchField
import com.tkolymp.tkolympapp.components.SegmentedToggle
import com.tkolymp.tkolympapp.components.cardLineBorder
import com.tkolymp.tkolympapp.components.pressClickable
import com.tkolymp.tkolympapp.components.surfaceCardColors
import com.tkolymp.tkolympapp.ui.theme.Spacing
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import com.tkolymp.tkolympapp.components.Card
import com.tkolymp.tkolympapp.components.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import com.tkolymp.tkolympapp.components.FilterChip
import com.tkolymp.tkolympapp.components.Icon
import com.tkolymp.tkolympapp.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.tkolymp.tkolympapp.components.Scaffold
import androidx.compose.material3.Text
import com.tkolymp.tkolympapp.components.TextButton
import com.tkolymp.tkolympapp.components.TextField
import com.tkolymp.tkolympapp.components.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import com.tkolymp.tkolympapp.components.appleFill
import com.tkolymp.tkolympapp.ui.theme.isAppleStyle
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.people.Person
import com.tkolymp.shared.utils.formatShortDate
import com.tkolymp.shared.utils.parseToLocal
import com.tkolymp.shared.utils.turningAgeOnNextBirthday
import com.tkolymp.shared.viewmodels.PeopleViewModel
import com.tkolymp.tkolympapp.SwipeToReload
import com.tkolymp.tkolympapp.components.ErrorState
import com.tkolymp.tkolympapp.components.InitialsAvatar
import com.tkolymp.tkolympapp.components.parseColorOrDefault
import com.tkolymp.tkolympapp.util.SkeletonCrossfade
import com.tkolymp.tkolympapp.util.StaggeredItem
import com.tkolymp.tkolympapp.util.normalizeForSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import com.tkolymp.tkolympapp.components.EmptyState
import androidx.compose.material.icons.outlined.PersonSearch
import com.tkolymp.tkolympapp.util.ISO_DATE_PREFIX_REGEX

private enum class SortMode { SURNAME, FIRST_NAME, BIRTHDAY }

@Composable
private fun NameSortPill(bySurname: Boolean, onFirstName: () -> Unit, onSurname: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val halfWidth = 48.dp
    // iOS: the look and height of the native segmented control next to it (grey capsule, raised thumb).
    val halfHeight = if (isAppleStyle) 32.dp else 36.dp
    val thumb = if (scheme.background.luminance() < 0.5f) Color(0xFF6C6C70) else Color.White
    val indicatorX by animateDpAsState(if (bySurname) halfWidth else 0.dp, tween(220), label = "pillIndicator")
    @Composable
    fun Half(selected: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
        val tint by animateColorAsState(
            if (isAppleStyle) scheme.onSurface else if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
            tween(220), label = "pillTint"
        )
        Box(
            modifier = Modifier
                .size(width = halfWidth, height = halfHeight)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = description, tint = tint, modifier = Modifier.size(20.dp))
        }
    }
    Box(modifier = modifier.clip(RoundedCornerShape(50)).background(if (isAppleStyle) appleFill() else scheme.surfaceVariant)) {
        Box(
            modifier = Modifier
                .offset { IntOffset(indicatorX.roundToPx(), 0) }
                .size(width = halfWidth, height = halfHeight)
                .then(
                    if (isAppleStyle) Modifier.padding(2.dp).background(thumb, RoundedCornerShape(50))
                    else Modifier.background(scheme.primaryContainer)
                )
        )
        Row {
            Half(!bySurname, Icons.Filled.Person, AppStrings.current.people.byFirstName, onFirstName)
            Half(bySurname, Icons.Filled.FamilyRestroom, AppStrings.current.people.bySurname, onSurname)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleScreen(onPersonClick: (String) -> Unit = {}, onBack: () -> Unit = {}, onBirthdayNotificationsClick: () -> Unit = {}) {
    val viewModel = viewModel { PeopleViewModel() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val trainerPersonIds = state.trainerPersonIds
    val sortMode = SortMode.entries.firstOrNull { it.name == state.sortMode } ?: SortMode.FIRST_NAME
    val listState = rememberLazyListState()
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

    var cardsVisible by remember { mutableStateOf(false) }
    val todayIso = remember { kotlin.time.Clock.System.todayIn(TimeZone.currentSystemDefault()).toString() }

    LaunchedEffect(Unit) {
        viewModel.loadPeople()
    }
    LaunchedEffect(state.people) { if (state.people.isNotEmpty()) cardsVisible = true }

    Scaffold(topBar = {
        PlatformTopBar(
            title = AppStrings.current.otherScreen.people,
            onBack = onBack,
            actions = listOf(
                BarAction(Icons.Filled.Notifications, AppStrings.current.notifications.birthdayNotificationsTitle, onClick = onBirthdayNotificationsClick),
                BarAction(Icons.Filled.Search, AppStrings.current.commonActions.search) { showSearch = !showSearch }
            )
        )
    }) { padding ->
        val scope = rememberCoroutineScope()
        fun changeSort(mode: SortMode) {
            if (mode != sortMode) viewModel.setSortMode(mode.name)
        }

        SwipeToReload(
            isRefreshing = state.isLoading,
            onRefresh = { scope.launch { viewModel.loadPeople() } },
            modifier = Modifier.padding(padding)
        ) {
            val error = state.error
            SkeletonCrossfade(state.isLoading && state.people.isEmpty()) { showSkeleton ->
            if (showSkeleton) {
                SkeletonList()
            } else if (error != null && state.people.isEmpty()) {
                ErrorState(error = error, onRetry = { scope.launch { viewModel.loadPeople() } })
            } else {
                val people = state.people

                Column(modifier = Modifier) {
            // search field
            AnimatedVisibility(
                visible = showSearch,
                enter = fadeIn(tween(160)) + expandVertically(tween(160)),
                exit = fadeOut(tween(120)) + shrinkVertically(tween(120))
            ) {
                SearchField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = AppStrings.current.people.searchByName,
                    onTrailingClick = { if (searchQuery.isNotBlank()) searchQuery = "" else showSearch = false },
                    trailingDescription = AppStrings.current.commonActions.cancel,
                    modifier = Modifier.padding(start = Spacing.default, end = Spacing.default, top = Spacing.small),
                    focusRequester = focusRequester
                )
            }

            // sort controls
            Row(modifier = Modifier
                .fillMaxWidth()
                .padding(start = Spacing.default, end = Spacing.default, top = Spacing.small), verticalAlignment = Alignment.CenterVertically) {
                val alphabetic = sortMode != SortMode.BIRTHDAY
                SegmentedToggle(
                    labels = listOf(AppStrings.current.people.alphabetical, AppStrings.current.profile.birthdays),
                    selectedIndex = if (alphabetic) 0 else 1,
                    onSelect = { i -> if (i == 0) { if (!alphabetic) changeSort(SortMode.SURNAME) } else changeSort(SortMode.BIRTHDAY) }
                )
                Spacer(modifier = Modifier.weight(1f))
                AnimatedVisibility(
                    visible = alphabetic,
                    enter = fadeIn(tween(160)) + expandHorizontally(tween(200), expandFrom = Alignment.End),
                    exit = fadeOut(tween(120)) + shrinkHorizontally(tween(160), shrinkTowards = Alignment.End)
                ) {
                    NameSortPill(
                        bySurname = sortMode == SortMode.SURNAME,
                        onFirstName = { changeSort(SortMode.FIRST_NAME) },
                        onSurname = { changeSort(SortMode.SURNAME) }
                    )
                }
            }

            // groups (cohorts) filter with multi-selection (default: show all)
            var showTrainersOnly by remember { mutableStateOf(false) }
            var selectedGroups by remember { mutableStateOf<Set<String>>(emptySet()) }
            val groups = remember(people) {
                people.flatMap { p -> p.cohortMembershipsList.mapNotNull { it.cohort } }
                    .mapNotNull { c ->
                        // only include visible cohorts
                        if (c.isVisible == false) return@mapNotNull null
                        val id = c.id ?: return@mapNotNull null
                        val name = c.name ?: id
                        id to name
                    }
                    .distinctBy { it.first }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = Spacing.default, end = Spacing.default, top = 10.dp, bottom = Spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(Spacing.small),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 'Vše' clears selection (empty = show all)
                QuickChip(AppStrings.current.commonActions.all, selectedGroups.isEmpty() && !showTrainersOnly, { selectedGroups = emptySet(); showTrainersOnly = false })
                QuickChip(AppStrings.current.profile.trainers, showTrainersOnly, { showTrainersOnly = !showTrainersOnly })
                groups.forEach { (id, name) ->
                    QuickChip(name, selectedGroups.contains(id), {
                        selectedGroups = if (selectedGroups.contains(id)) selectedGroups - id else selectedGroups + id
                    })
                }
            }

            val appliedSort = remember { object { var mode = sortMode } }
            val displayed by produceState(
                initialValue = emptyList<Person>(),
                people, sortMode, selectedGroups, groups, searchQuery, showTrainersOnly, trainerPersonIds
            ) {
                val sorted = withContext(Dispatchers.Default) {
                val trainerFiltered = if (showTrainersOnly) people.filter { p -> p.id in trainerPersonIds } else people
                val filtered = if (selectedGroups.isEmpty() || selectedGroups.size == groups.size) trainerFiltered else trainerFiltered.filter { p ->
                    p.cohortMembershipsList
                        .mapNotNull { it.cohort }
                        .filter { it.isVisible != false }
                        .any { it.id?.let { id -> selectedGroups.contains(id) } == true }
                }
                val searched = if (searchQuery.isBlank()) filtered else filtered.filter { p ->
                    val q = normalizeForSearch(searchQuery.trim())
                    listOf(p.firstName, p.lastName)
                        .filterNotNull()
                        .any { normalizeForSearch(it).contains(q) }
                }
                when (sortMode) {
                    SortMode.SURNAME -> searched
                        .map { p -> listOf(p.lastName, p.firstName, p.suffixTitle).filterNotNull().filter { it.isNotBlank() }.joinToString(" ").lowercase() to p }
                        .sortedBy { it.first }
                        .map { it.second }
                    SortMode.FIRST_NAME -> searched
                        .map { p -> listOf(p.firstName, p.lastName, p.suffixTitle).filterNotNull().filter { it.isNotBlank() }.joinToString(" ").lowercase() to p }
                        .sortedBy { it.first }
                        .map { it.second }
                    SortMode.BIRTHDAY -> searched
                        .map { daysUntilNextBirthday(it.birthDate) to it }
                        .sortedBy { it.first }
                        .map { it.second }
                }
                }
                // the lazy list anchors to the previously first item by key; reset to the top in the same
                // frame the re-sorted list is applied, otherwise that person stays on top and others appear above
                if (appliedSort.mode != sortMode) {
                    appliedSort.mode = sortMode
                    listState.requestScrollToItem(0)
                }
                value = sorted
            }
            // manual refresh removed; initial load happens in LaunchedEffect

            if (displayed.isEmpty()) {
                EmptyState(title = AppStrings.current.people.noPeopleToShow, icon = Icons.Outlined.PersonSearch, fullPage = true)
            } else {
                LazyColumn(state = listState) {
                    itemsIndexed(displayed, key = { _, p -> p.id }) { index, p ->
                        StaggeredItem(index = index, visible = cardsVisible, baseDelayMs = 30, modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = tween(320, easing = FastOutSlowInEasing))) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Spacing.default, vertical = 4.dp)
                                .pressClickable(0.99f) { onPersonClick(p.id) },
                            shape = RoundedCornerShape(16.dp),
                            colors = surfaceCardColors(),
                            border = cardLineBorder()
                        ) {
                            Row(modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                val cohortColors = remember(p.id, p.cohortMembershipsList) {
                                    p.cohortMembershipsList
                                        .filter { m ->
                                            val since = m.since
                                            (since == null || since <= todayIso) && m.until.isNullOrBlank()
                                        }
                                        .mapNotNull { it.cohort }
                                        .filter { it.isVisible != false }
                                        .mapNotNull { c ->
                                            c.colorRgb?.let { hex ->
                                                try { parseColorOrDefault(hex) } catch (_: Exception) { null }
                                            }
                                        }
                                }
                                // ring around the avatar: segments in colours of all current cohorts (no end date)
                                val ringFallback = MaterialTheme.colorScheme.primary
                                val personName = listOfNotNull(p.firstName, p.lastName)
                                    .filter { it.isNotBlank() }.joinToString(" ")

                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .drawBehind {
                                            val stroke = 2.dp.toPx()
                                            val inset = stroke / 2
                                            val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                                            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
                                            if (cohortColors.size <= 1) {
                                                drawArc(cohortColors.firstOrNull() ?: ringFallback, 0f, 360f, false, topLeft, arcSize, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                                            } else {
                                                val sweep = 360f / cohortColors.size
                                                val gap = 6f
                                                cohortColors.forEachIndexed { i, c ->
                                                    drawArc(c, -90f + i * sweep + gap / 2, sweep - gap, false, topLeft, arcSize, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    InitialsAvatar(
                                        name = personName.ifBlank { p.id },
                                        size = 32.dp,
                                        fontSize = 12.sp,
                                        imageUrl = p.imageUrl,
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                val daysLeft = remember(p.birthDate) { daysUntilNextBirthday(p.birthDate) }
                                val turningAge = remember(p.birthDate) { turningAgeOnNextBirthday(p.birthDate) }
                                Column(modifier = Modifier.weight(1f)) {
                                            val isBirthdayToday = daysLeft == 0
                                            val isTrainer = p.id in trainerPersonIds
                                    val base = listOf(p.prefixTitle, p.firstName, p.lastName).filterNotNull().filter { it.isNotBlank() }.joinToString(" ")
                                    val name = if (!p.suffixTitle.isNullOrBlank()) "$base, ${p.suffixTitle}" else base
                                    Text(
                                        name.ifBlank { p.id },
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isBirthdayToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    p.birthDate?.let { raw ->
                                        val yearStr = raw.trim().take(4).takeIf { it.all { c -> c.isDigit() } }
                                        val subtitleColor = if (isBirthdayToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (isBirthdayToday) {
                                                Icon(
                                                    imageVector = Icons.Filled.Cake,
                                                    contentDescription = null,
                                                    tint = subtitleColor,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                            }
                                            val agePart = if (sortMode == SortMode.BIRTHDAY) turningAge?.let { AppStrings.current.profile.turnsAge.replace("%d", it.toString()) } ?: "" else ""
                                            val subtitle = listOf(yearStr ?: raw, agePart).filter { it.isNotEmpty() }.joinToString(" · ")
                                            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = subtitleColor)
                                            if (isTrainer) {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    AppStrings.current.profile.trainer,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                    if (p.birthDate == null && isTrainer) {
                                        Text(
                                            AppStrings.current.profile.trainer,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                if (sortMode == SortMode.BIRTHDAY && daysLeft != Int.MAX_VALUE && daysLeft > 0) {
                                    Text("${daysLeft}d", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 8.dp))
                                }
                            }
                        }
                        } // StaggeredItem
                    }
                }
            }
                }
            }
            }
        }
    }
}

internal fun formatDateString(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val s = raw.trim()
    val datePrefix = ISO_DATE_PREFIX_REGEX.find(s)?.value
    val ld = if (datePrefix != null) {
        try { LocalDate.parse(datePrefix) } catch (_: Exception) { null }
    } else {
        parseToLocal(s)?.date
    } ?: return null
    return formatShortDate(ld)
}

private val ISO_DATE_REGEX = Regex("\\d{4}-\\d{2}-\\d{2}")

internal fun daysUntilNextBirthday(raw: String?): Int {
    if (raw.isNullOrBlank()) return Int.MAX_VALUE
    val s = raw.trim()
    val datePrefix = ISO_DATE_REGEX.find(s)?.value
    val ld = if (datePrefix != null) {
        try { LocalDate.parse(datePrefix) } catch (_: Exception) { null }
    } else {
        parseToLocal(s)?.date
    } ?: return Int.MAX_VALUE

    val today = kotlin.time.Clock.System.todayIn(TimeZone.currentSystemDefault())
    val month = ld.month.number
    val day = ld.day
    val candidate = try {
        LocalDate(today.year, month, day)
    } catch (_: Exception) {
        if (month == 2 && day == 29) LocalDate(today.year, 2, 28) else return Int.MAX_VALUE
    }

    var next = if (candidate < today) candidate.plus(1, DateTimeUnit.YEAR) else candidate
    if (next.month.number == 2 && next.day == 29) {
        val y = next.year
        val isLeap = (y % 4 == 0 && (y % 100 != 0 || y % 400 == 0))
        if (!isLeap) next = LocalDate(y, 2, 28)
    }
    return (next.toEpochDays() - today.toEpochDays()).toInt()
}
