package com.tkolymp.tkolympapp.screens

import com.tkolymp.tkolympapp.components.PlatformTopBar
import com.tkolymp.tkolympapp.components.skeleton.SkeletonDetail
import com.tkolymp.tkolympapp.components.cardLineBorder
import com.tkolymp.tkolympapp.components.surfaceCardColors
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.outlined.Groups
import com.tkolymp.tkolympapp.components.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import com.tkolymp.tkolympapp.components.Icon
import com.tkolymp.tkolympapp.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.tkolymp.tkolympapp.components.Scaffold
import com.tkolymp.tkolympapp.components.SuggestionChip
import androidx.compose.material3.Text
import com.tkolymp.tkolympapp.components.TopAppBar
import androidx.compose.runtime.Composable
import com.tkolymp.tkolympapp.util.SkeletonCrossfade
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tkolymp.shared.club.CohortCompetition
import com.tkolymp.shared.club.CohortStats
import com.tkolymp.shared.club.CohortTraining
import com.tkolymp.shared.club.StatBucket
import com.tkolymp.shared.utils.formatTimes
import com.tkolymp.shared.utils.formatFullCalendarDate
import com.tkolymp.shared.utils.parseToLocal
import com.tkolymp.tkolympapp.components.RowDivider
import com.tkolymp.tkolympapp.components.ScheduleCard
import com.tkolymp.tkolympapp.components.ScheduleRow
import com.tkolymp.tkolympapp.components.ScheduleTag
import androidx.compose.ui.graphics.Color
import com.tkolymp.tkolympapp.components.BarChart
import com.tkolymp.tkolympapp.components.CountdownCard
import com.tkolymp.tkolympapp.components.SectionLabel
import com.tkolymp.tkolympapp.components.TextButton
import com.tkolymp.tkolympapp.util.cozyContentSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.utils.formatShortDate
import com.tkolymp.tkolympapp.ui.theme.AppTheme
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.tooling.preview.Preview
import kotlinx.datetime.LocalDate
import com.tkolymp.shared.utils.withImageWidth
import com.tkolymp.shared.viewmodels.CohortViewModel
import com.tkolymp.tkolympapp.SwipeToReload
import com.tkolymp.tkolympapp.components.ErrorState
import com.tkolymp.tkolympapp.components.HeaderIconFallback
import com.tkolymp.tkolympapp.components.HeaderImageShape
import com.tkolymp.tkolympapp.components.HeaderWithImage
import com.tkolymp.tkolympapp.components.InitialsAvatar
import com.tkolymp.tkolympapp.components.parseColorOrDefault
import com.tkolymp.tkolympapp.platform.HtmlText
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CohortScreen(
    cohortId: String,
    onBack: () -> Unit = {},
    onOpenPerson: ((String) -> Unit)? = null,
    onOpenFederationEvent: ((String) -> Unit)? = null,
    onOpenEvent: ((String) -> Unit)? = null,
    bottomPadding: Dp = 0.dp,
) {
    val vm = viewModel { CohortViewModel() }
    val state by vm.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    LaunchedEffect(cohortId) { vm.load(cohortId) }
    val cohort = state.cohort

    Scaffold(
        topBar = {
            PlatformTopBar(title = cohort?.name ?: AppStrings.current.otherScreen.trainingGroups, onBack = onBack)
        }
    ) { padding ->
        SwipeToReload(
            isRefreshing = state.isLoading,
            onRefresh = { scope.launch { vm.load(cohortId) } },
            modifier = Modifier.padding(top = padding.calculateTopPadding(), bottom = bottomPadding)
        ) {
            SkeletonCrossfade(cohort == null && state.isLoading && state.error == null) { showSkeleton ->
            if (showSkeleton) {
                SkeletonDetail()
            } else if (cohort == null) {
                state.error?.let { ErrorState(error = it, onRetry = { scope.launch { vm.load(cohortId) } }) }
            } else {
            val accent = try { parseColorOrDefault(cohort.colorRgb) } catch (_: Exception) { MaterialTheme.colorScheme.primary }
            // Lazy: a group can have dozens of members, each with an avatar to load. The members card is drawn as
            // one segment per row (cardSegment) so it still looks like a single card.
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp)
            ) {
                item(key = "header", contentType = "header") {
                // The member slices must touch, so the spacing between sections lives inside this item.
                Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeaderWithImage(
                        title = cohort.name ?: AppStrings.current.dialogs.noName,
                        imageUrl = withImageWidth(cohort.imageUrl, 480),
                        shape = HeaderImageShape.Circle,
                        fallback = { HeaderIconFallback(Icons.Outlined.Groups, square = true) }
                    ) {
                        cohort.groupName?.takeIf { it.isNotBlank() }?.let { SuggestionChip(onClick = {}, label = { Text(it) }) }
                        cohort.location?.takeIf { it.isNotBlank() }?.let { loc ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Place, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(loc, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }

                    val description = cohort.description?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() }?.joinToString("\n")?.trim()
                    if (!description.isNullOrBlank()) {
                        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = surfaceCardColors(), border = cardLineBorder()) {
                            // The bar is drawn behind the content: HtmlText is a WebView and must not be
                            // measured with intrinsic sizes (it is drawn at zero height and crashes the renderer).
                            HtmlText(
                                html = description,
                                textColor = MaterialTheme.colorScheme.onSurface,
                                linkColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .drawBehind {
                                        drawRoundRect(
                                            color = accent,
                                            topLeft = Offset(12.dp.toPx(), 12.dp.toPx()),
                                            size = Size(6.dp.toPx(), (size.height - 24.dp.toPx()).coerceAtLeast(0f)),
                                            cornerRadius = CornerRadius(3.dp.toPx())
                                        )
                                    }
                                    .padding(start = 30.dp, top = 12.dp, end = 12.dp, bottom = 12.dp)
                            )
                        }
                    }

                    if (!state.stats.isEmpty) CohortStatsCard(state.stats)
                    if (state.trainings.isNotEmpty()) CohortTrainingsCard(state.trainings, accent, onOpenEvent)
                    if (state.competitions.isNotEmpty()) {
                        CohortCompetitionsCard(state.competitions, onOpenFederationEvent)
                    }
                    if (state.pastCompetitions.isNotEmpty()) {
                        CohortCompetitionsCard(state.pastCompetitions, onOpenFederationEvent, title = AppStrings.current.club.cohortPastCompetitions, key = "cohort_past_competitions")
                    }

                }
                }

                item(key = "membersTitle", contentType = "membersTitle") {
                    SectionLabel("${AppStrings.current.people.cohortMembers} (${cohort.members.size})", horizontalPadding = 0.dp)
                }
                if (cohort.members.isEmpty()) {
                    item(key = "membersEmpty", contentType = "membersEmpty") {
                        Column(Modifier.fillMaxWidth().cardSegment(top = true, bottom = true).padding(12.dp)) {
                            Text(
                                AppStrings.current.people.noCohortMembers,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                itemsIndexed(cohort.members, key = { i, m -> "member-${m.id}-$i" }, contentType = { _, _ -> "member" }) { i, m ->
                    val last = i == cohort.members.lastIndex
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .cardSegment(top = i == 0, bottom = last)
                            .padding(start = 12.dp, end = 12.dp, top = if (i == 0) 12.dp else 0.dp, bottom = if (last) 12.dp else 0.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .then(if (onOpenPerson != null) Modifier.clickable { onOpenPerson(m.id) } else Modifier)
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            InitialsAvatar(name = m.name, size = 36.dp, fontSize = 13.sp, imageUrl = withImageWidth(m.imageUrl, 96))
                            Spacer(Modifier.width(12.dp))
                            Text(m.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            if (m.isTrainer) Text(AppStrings.current.profile.trainer, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            }
            }
        }
    }
}

/**
 * Draws this lazy item as one horizontal slice of a surface card (same fill, 1dp line and 16dp corners as
 * [surfaceCardColors]/[cardLineBorder]): side lines always, the top edge and corners on the [top] slice, the bottom
 * edge and corners on the [bottom] slice. Stacked without spacing, the slices read as one card.
 */
@Composable
private fun Modifier.cardSegment(top: Boolean, bottom: Boolean): Modifier {
    val fill = MaterialTheme.colorScheme.surface
    val line = cardLineBorder().brush
    return drawBehind {
        val r = 16.dp.toPx()
        val stroke = 1.dp.toPx()
        val half = stroke / 2
        val shape = Path().apply {
            addRoundRect(
                RoundRect(
                    left = 0f, top = 0f, right = size.width, bottom = size.height,
                    topLeftCornerRadius = if (top) CornerRadius(r) else CornerRadius.Zero,
                    topRightCornerRadius = if (top) CornerRadius(r) else CornerRadius.Zero,
                    bottomRightCornerRadius = if (bottom) CornerRadius(r) else CornerRadius.Zero,
                    bottomLeftCornerRadius = if (bottom) CornerRadius(r) else CornerRadius.Zero,
                )
            )
        }
        drawPath(shape, fill)
        // Outline: inset by half a stroke, open at the edges that continue into the next slice.
        val w = size.width
        val h = size.height
        val outline = Path().apply {
            if (top) {
                moveTo(half, h)
                lineTo(half, r)
                arcTo(Rect(half, half, 2 * r - half, 2 * r - half), 180f, 90f, false)
                lineTo(w - r, half)
                arcTo(Rect(w - 2 * r + half, half, w - half, 2 * r - half), 270f, 90f, false)
                lineTo(w - half, if (bottom) h - r else h)
            } else {
                moveTo(half, 0f)
                lineTo(half, if (bottom) h - r else h)
                moveTo(w - half, 0f)
                lineTo(w - half, if (bottom) h - r else h)
            }
            if (bottom) {
                moveTo(w - half, h - r)
                arcTo(Rect(w - 2 * r + half, h - 2 * r + half, w - half, h - half), 0f, 90f, false)
                lineTo(r, h - half)
                arcTo(Rect(half, h - 2 * r + half, 2 * r - half, h - half), 90f, 90f, false)
                if (top) lineTo(half, r) else lineTo(half, h - r)
            }
        }
        drawPath(outline, line, style = Stroke(stroke))
    }
}

private const val COLLAPSED_COUNT = 3

/** Age, STT and LAT class distribution of the members, as in the web app. */
@Composable
private fun CohortStatsCard(stats: CohortStats, modifier: Modifier = Modifier) {
    val c = AppStrings.current.club
    Card(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = surfaceCardColors(), border = cardLineBorder()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChart(c.cohortStatsAge, stats.age)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                StatChart(c.cohortStatsStt, stats.standard, Modifier.weight(1f))
                StatChart(c.cohortStatsLat, stats.latin, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StatChart(title: String, buckets: List<StatBucket>, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        BarChart(data = buckets.map { it.label to it.count }, labelEvery = 1, chartHeight = 56.dp)
    }
}

/** Day / month rows in the person screen's design ([CountdownCard] under a [SectionLabel]); collapsed to the first few. */
@Composable
private fun CohortCardList(title: String, count: Int, key: String, modifier: Modifier = Modifier, row: @Composable (Int) -> Unit) {
    val c = AppStrings.current.competition
    var expanded by rememberSaveable(key) { mutableStateOf(false) }
    Column(modifier) {
        SectionLabel("$title ($count)", horizontalPadding = 0.dp)
        Column(Modifier.cozyContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(if (expanded) count else minOf(count, COLLAPSED_COUNT)) { row(it) }
            if (count > COLLAPSED_COUNT) {
                TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (expanded) c.showLess else c.showAll.replace("{n}", count.toString()))
                }
            }
        }
    }
}

private fun dateParts(iso: String): Pair<String, String> {
    val parts = iso.take(10).split("-")
    val day = parts.getOrNull(2)?.trimStart('0')?.ifEmpty { "0" } ?: "–"
    val unit = listOfNotNull(parts.getOrNull(1)?.toIntOrNull()?.let { AppStrings.current.danceOrg.monthShort(it) }, parts.getOrNull(0)).joinToString(" ")
    return day to unit
}

/** Upcoming competitions of the group's members. */
@Composable
private fun CohortCompetitionsCard(competitions: List<CohortCompetition>, onOpen: ((String) -> Unit)?, modifier: Modifier = Modifier, title: String = AppStrings.current.club.cohortCompetitions, key: String = "cohort_competitions") {
    CohortCardList(title, competitions.size, key, modifier) { i ->
        val c = competitions[i]
        val (day, unit) = dateParts(c.date)
        CountdownCard(
            days = day,
            daysUnit = unit,
            title = c.name?.takeIf { it.isNotBlank() } ?: AppStrings.current.dialogs.noName,
            meta = c.location?.takeIf { it.isNotBlank() }.orEmpty(),
            footnote = c.competitors.joinToString(", ").takeIf { it.isNotBlank() },
            onClick = onOpen?.let { open -> { open(c.eventId) } }
        )
    }
}

/** Upcoming trainings and lessons of the group, in the person screen's schedule-row design. A lesson is titled by who is signed up. */
@Composable
private fun CohortTrainingsCard(trainings: List<CohortTraining>, accent: Color, onOpen: ((String) -> Unit)?, modifier: Modifier = Modifier) {
    var visibleCount by rememberSaveable("cohort_trainings") { mutableStateOf(COLLAPSED_COUNT) }
    Column(modifier) {
        SectionLabel("${AppStrings.current.club.cohortTrainings} (${trainings.size})", horizontalPadding = 0.dp)
        ScheduleCard {
            trainings.take(visibleCount).forEachIndexed { i, t ->
                if (i > 0) RowDivider()
                val isLesson = t.type.equals("lesson", ignoreCase = true)
                val title = (if (isLesson) t.registered.joinToString(", ").takeIf { it.isNotBlank() } else null)
                    ?: t.name?.takeIf { it.isNotBlank() } ?: "-"
                val dateText = parseToLocal(t.since)?.date?.let { formatFullCalendarDate(it, AppStrings.currentLanguage.code, true) }
                ScheduleRow(
                    time = formatTimes(t.since, null),
                    mark = if (isLesson) MaterialTheme.colorScheme.primary else accent,
                    title = title,
                    subtitle = listOfNotNull(dateText, t.trainers.joinToString(", ").takeIf { it.isNotBlank() }, t.location?.takeIf { it.isNotBlank() }).joinToString(" · ").ifBlank { null },
                    tag = if (t.isCancelled) ScheduleTag.Cancelled(AppStrings.current.calendarView.cancelledTag) else ScheduleTag.None,
                    onClick = { onOpen?.invoke(t.eventId) },
                    strikeThrough = t.isCancelled
                )
            }
            if (visibleCount < trainings.size) {
                RowDivider()
                Text(
                    AppStrings.current.events.showMoreTrainings,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().clickable { visibleCount += 10 }.padding(horizontal = 14.dp, vertical = 14.dp)
                )
            }
        }
    }
}

private val previewCompetitions = listOf(CohortCompetition("1", "Taneční liga", "Olomouc", "2026-12-05", listOf("Jan Novák - Jana Nováková")))
private val previewStats = CohortStats(
    age = listOf(StatBucket("?", 0), StatBucket("D2", 1), StatBucket("J1", 4), StatBucket("J2", 7), StatBucket("MI", 16)),
    standard = listOf(StatBucket("?", 0), StatBucket("D", 3), StatBucket("C", 3), StatBucket("B", 12)),
    latin = listOf(StatBucket("?", 1), StatBucket("D", 2), StatBucket("C", 3), StatBucket("B", 16)),
)

@Preview(name = "CohortCompetitionsCard — Light")
@Composable
private fun CohortCompetitionsCardPreviewLight() {
    AppTheme(darkTheme = false) { CohortCompetitionsCard(previewCompetitions, {}) }
}

@Preview(name = "CohortCompetitionsCard — Dark")
@Composable
private fun CohortCompetitionsCardPreviewDark() {
    AppTheme(darkTheme = true) { CohortCompetitionsCard(previewCompetitions, {}) }
}

@Preview(name = "CohortStatsCard — Light")
@Composable
private fun CohortStatsCardPreviewLight() {
    AppTheme(darkTheme = false) { CohortStatsCard(previewStats) }
}

@Preview(name = "CohortStatsCard — Dark")
@Composable
private fun CohortStatsCardPreviewDark() {
    AppTheme(darkTheme = true) { CohortStatsCard(previewStats) }
}
