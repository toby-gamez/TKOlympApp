package com.tkolymp.tkolympapp.screens

import com.tkolymp.tkolympapp.components.Button
import com.tkolymp.tkolympapp.components.Card
import com.tkolymp.tkolympapp.components.FilterChip
import com.tkolymp.tkolympapp.components.Icon
import com.tkolymp.tkolympapp.components.LinearProgressIndicator
import com.tkolymp.tkolympapp.components.Scaffold
import com.tkolymp.tkolympapp.components.platform.PlatformBottomSheet
import com.tkolymp.tkolympapp.components.PlatformTopBar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.people.ScoreboardEntry
import com.tkolymp.shared.viewmodels.LeaderboardGroup
import com.tkolymp.shared.viewmodels.LeaderboardPersonDetail
import com.tkolymp.shared.viewmodels.LeaderboardScoreCategory
import com.tkolymp.shared.viewmodels.LeaderboardScorePart
import com.tkolymp.shared.viewmodels.LeaderboardViewModel
import com.tkolymp.tkolympapp.SwipeToReload
import com.tkolymp.tkolympapp.components.AppTopBar
import com.tkolymp.tkolympapp.components.BarAction
import com.tkolymp.tkolympapp.components.platform.DialogAction
import com.tkolymp.tkolympapp.components.platform.PlatformAlertDialog
import com.tkolymp.tkolympapp.components.ErrorState
import com.tkolymp.shared.utils.withImageWidth
import com.tkolymp.tkolympapp.components.InitialsAvatar
import com.tkolymp.tkolympapp.components.QuickChip
import com.tkolymp.tkolympapp.components.cardLineBorder
import com.tkolymp.tkolympapp.components.pressClickable
import com.tkolymp.tkolympapp.components.skeleton.SkeletonLeaderboard
import com.tkolymp.tkolympapp.components.surfaceCardColors
import com.tkolymp.tkolympapp.ui.theme.AppTheme
import com.tkolymp.tkolympapp.ui.theme.BrandLightPrimary
import com.tkolymp.tkolympapp.ui.theme.Spacing
import com.tkolymp.tkolympapp.util.SkeletonCrossfade
import com.tkolymp.tkolympapp.util.StaggeredItem
import com.tkolymp.tkolympapp.util.parseEventColor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaderboardScreen(onBack: () -> Unit = {}, onOpenPerson: ((String) -> Unit)? = null, bottomPadding: Dp = 0.dp) {
    val viewModel = viewModel { LeaderboardViewModel() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var currentPersonId by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var showScoringInfo by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.loadLeaderboard()
        try {
            currentPersonId = withContext(Dispatchers.Default) { ServiceLocator.userService.getCachedPersonId() }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { /* no highlight */ }
    }

    Scaffold(
        topBar = {
            PlatformTopBar(
                title = AppStrings.current.leaderboard.leaderboardTitle,
                onBack = onBack,
                actions = listOf(BarAction(Icons.Filled.Info, "Info") { showScoringInfo = true })
            )
        }
    ) { padding ->
        SwipeToReload(
            isRefreshing = state.isLoading,
            onRefresh = { scope.launch { viewModel.loadLeaderboard() } },
            modifier = Modifier.padding(top = padding.calculateTopPadding(), bottom = bottomPadding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                LeaderboardFilters(
                    seasons = state.seasons.map { it.label },
                    selectedSeason = state.selectedSeason.label,
                    onSeasonSelect = { label -> state.seasons.find { it.label == label }?.let(viewModel::selectSeason) },
                    groups = state.groups,
                    selectedGroups = state.selectedGroups,
                    onToggleGroup = viewModel::toggleGroup,
                    onClearGroups = viewModel::clearGroups
                )
                SkeletonCrossfade(state.isLoading && state.rankings.isEmpty()) { showSkeleton ->
                    when {
                        showSkeleton -> SkeletonLeaderboard()
                        state.error != null -> ErrorState(message = state.error?.message)
                        else -> LeaderboardList(
                            displayed = state.displayed,
                            allRankings = state.rankings,
                            currentPersonId = currentPersonId,
                            onEntryClick = viewModel::openPerson
                        )
                    }
                }
            }
        }
    }

    if (showScoringInfo) {
        PlatformAlertDialog(
            onDismissRequest = { showScoringInfo = false },
            title = AppStrings.current.leaderboard.scoringTitle,
            text = AppStrings.current.leaderboard.scoringInfo,
            confirm = DialogAction(AppStrings.current.ok) { showScoringInfo = false }
        )
    }

    state.selectedPerson?.let { detail ->
        // Native sheet on iOS (grabber, detents, Liquid Glass); its content runs in its own Compose host, so
        // everything it needs is passed in.
        PlatformBottomSheet(onDismissRequest = viewModel::closePerson) {
            LeaderboardPersonSheet(
                detail = detail,
                onOpenProfile = detail.entry.personId?.let { id ->
                    onOpenPerson?.let { open -> { viewModel.closePerson(); open(id) } }
                }
            )
        }
    }
}

@Composable
private fun LeaderboardFilters(
    seasons: List<String>,
    selectedSeason: String,
    onSeasonSelect: (String) -> Unit,
    groups: List<LeaderboardGroup>,
    selectedGroups: Set<String>,
    onToggleGroup: (String) -> Unit,
    onClearGroups: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth().padding(top = Spacing.small), verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.default),
            horizontalArrangement = Arrangement.spacedBy(Spacing.small),
            verticalAlignment = Alignment.CenterVertically
        ) {
            seasons.forEach { label ->
                QuickChip(label = label, selected = label == selectedSeason, onClick = { onSeasonSelect(label) })
            }
        }
        if (groups.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.default),
                horizontalArrangement = Arrangement.spacedBy(Spacing.small),
                verticalAlignment = Alignment.CenterVertically
            ) {
                QuickChip(
                    label = AppStrings.current.commonActions.all,
                    selected = selectedGroups.isEmpty() || groups.all { it.id in selectedGroups },
                    onClick = onClearGroups
                )
                groups.forEach { g ->
                    QuickChip(label = g.name, selected = g.id in selectedGroups, onClick = { onToggleGroup(g.id) })
                }
            }
        }
    }
}

@Composable
private fun LeaderboardList(
    displayed: List<ScoreboardEntry>,
    allRankings: List<ScoreboardEntry>,
    currentPersonId: String?,
    onEntryClick: (ScoreboardEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    val myEntry = remember(allRankings, currentPersonId) {
        currentPersonId?.let { pid -> allRankings.find { it.personId == pid } }
    }
    var entranceVisible by remember { mutableStateOf(false) }
    LaunchedEffect(displayed.isNotEmpty()) { if (displayed.isNotEmpty()) entranceVisible = true }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 14.dp, bottom = if (myEntry != null) 84.dp else Spacing.default),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            val hasPodium = displayed.size >= 3
            if (hasPodium) {
                item {
                    // 2nd, 1st, 3rd — the winner stands tallest in the middle
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.default),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        listOf(1, 0, 2).forEach { i ->
                            val item = displayed[i]
                            PodiumColumn(
                                name = nameOf(item),
                                imageUrl = item.imageUrl,
                                place = i + 1,
                                rank = item.ranking ?: (i + 1),
                                points = formatScore(item.totalScore),
                                onClick = { onEntryClick(item) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(Modifier.height(Spacing.small))
                }
            }
            val rest = if (hasPodium) displayed.drop(3) else displayed
            itemsIndexed(rest, key = { _, item -> item.personId ?: item.hashCode() }) { index, item ->
                val rank = item.ranking ?: ((if (hasPodium) 3 else 0) + index + 1)
                StaggeredItem(index = index, visible = entranceVisible, baseDelayMs = 40, durationMs = 250, modifier = Modifier.animateItem()) {
                    LeaderboardRow(
                        entry = item,
                        rank = rank,
                        isCurrent = item.personId != null && item.personId == currentPersonId,
                        onClick = { onEntryClick(item) },
                        modifier = Modifier.padding(horizontal = Spacing.default)
                    )
                }
            }
        }

        myEntry?.let { entry ->
            val rank = entry.ranking ?: (allRankings.indexOf(entry) + 1)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = Spacing.default, vertical = Spacing.small)
                    .pressClickable(0.99f) { onEntryClick(entry) },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = BrandLightPrimary)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = Spacing.medium),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("$rank. ${nameOf(entry)}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(formatScore(entry.totalScore), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

/** One ranking row: rank, avatar, name, a compact per-category split and the total. */
@Composable
private fun LeaderboardRow(
    entry: ScoreboardEntry,
    rank: Int,
    isCurrent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val name = nameOf(entry)
    Card(
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).pressClickable(0.99f, onClick),
        shape = RoundedCornerShape(16.dp),
        colors = if (isCurrent) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)) else surfaceCardColors(),
        border = cardLineBorder()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.medium)
        ) {
            Text("$rank.", modifier = Modifier.widthIn(min = Spacing.xl + Spacing.xs), maxLines = 1, softWrap = false, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            InitialsAvatar(name = name, size = 34.dp, fontSize = 12.sp, imageUrl = withImageWidth(entry.imageUrl, 96))
            Column(modifier = Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val split = remember(entry) { com.tkolymp.shared.viewmodels.LeaderboardLogic.breakdown(entry) }
                if (split.isNotEmpty()) {
                    Text(
                        split.joinToString("  ·  ") { "${categoryLabel(it.category)} ${formatScore(it.points)}" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(formatScore(entry.totalScore), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Detail sheet for one person: rank, total, per-category bars, cohorts and a link to the profile. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LeaderboardPersonSheet(
    detail: LeaderboardPersonDetail,
    onOpenProfile: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val strings = AppStrings.current
    val name = nameOf(detail.entry)
    Column(
        modifier = modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Spacing.large).padding(bottom = Spacing.large),
        verticalArrangement = Arrangement.spacedBy(Spacing.default)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.default)) {
            InitialsAvatar(
                name = name,
                size = 56.dp,
                fontSize = 18.sp,
                imageUrl = withImageWidth(detail.entry.imageUrl, 160),
                modifier = if (onOpenProfile != null) {
                    Modifier.pressClickable(0.95f, CircleShape, onOpenProfile)
                } else Modifier
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    strings.leaderboard.rankOutOf.replace("{rank}", detail.rank.toString()).replace("{total}", detail.totalPeople.toString()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(formatScore(detail.entry.totalScore), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                Text(strings.stats.totalScore, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (detail.parts.isNotEmpty()) {
            Text(strings.leaderboard.scoreBreakdown, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            detail.parts.forEach { part -> ScorePartRow(part) }
        }

        if (detail.groups.isNotEmpty()) {
            Text(strings.leaderboard.groupsLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.small), verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                detail.groups.forEach { g ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f), RoundedCornerShape(10.dp))
                            .padding(horizontal = Spacing.medium, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(parseEventColor(g.colorRgb, null)))
                        Text(g.name, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        if (onOpenProfile != null) {
            Button(onClick = onOpenProfile, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(strings.leaderboard.openProfile)
            }
        }
    }
}

@Composable
private fun ScorePartRow(part: LeaderboardScorePart, modifier: Modifier = Modifier) {
    val percent = kotlin.math.round(part.share * 100).toInt()
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(categoryLabel(part.category), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(
                AppStrings.current.leaderboard.shareOfTotal.replace("{n}", percent.toString()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(Spacing.medium))
            Text(formatScore(part.points), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
        LinearProgressIndicator(
            progress = { part.share.toFloat() },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = categoryColor(part.category),
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            drawStopIndicator = {}
        )
    }
}

private fun categoryLabel(c: LeaderboardScoreCategory): String {
    val s = AppStrings.current.stats
    return when (c) {
        LeaderboardScoreCategory.LESSON -> s.lessonScore
        LeaderboardScoreCategory.GROUP -> s.groupScore
        LeaderboardScoreCategory.EVENT -> s.eventScore
        LeaderboardScoreCategory.COMPETITION -> s.competitionScore
        LeaderboardScoreCategory.MANUAL -> s.manualScore
    }
}

@Composable
private fun categoryColor(c: LeaderboardScoreCategory): Color = when (c) {
    LeaderboardScoreCategory.LESSON -> MaterialTheme.colorScheme.primary
    LeaderboardScoreCategory.GROUP -> MaterialTheme.colorScheme.tertiary
    LeaderboardScoreCategory.EVENT -> MaterialTheme.colorScheme.secondary
    LeaderboardScoreCategory.COMPETITION -> MaterialTheme.colorScheme.error
    LeaderboardScoreCategory.MANUAL -> MaterialTheme.colorScheme.outline
}

private fun nameOf(item: ScoreboardEntry) = listOfNotNull(item.personFirstName, item.personLastName).joinToString(" ")

private fun formatScore(v: Double?): String {
    if (v == null) return "-"
    if (v % 1.0 == 0.0) return v.toLong().toString()
    val scaled = kotlin.math.round(v * 10).toLong()
    return "${scaled / 10}.${kotlin.math.abs(scaled % 10)}"
}

/** One step of the podium: ringed avatar, name and a block whose height reflects the position; [rank] is the real (possibly filtered-out-of) ranking shown. */
@Composable
private fun PodiumColumn(name: String, imageUrl: String?, place: Int, rank: Int, points: String, onClick: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val first = place == 1
    val avatarSize = if (first) 72.dp else 58.dp
    val blockHeight = when (place) { 1 -> 96.dp; 2 -> 72.dp; else -> 56.dp }
    Column(
        modifier = modifier.then(if (onClick != null) Modifier.pressClickable(0.97f, onClick) else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier.size(avatarSize).border(3.dp, if (first) BrandLightPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f), CircleShape).padding(5.dp),
            contentAlignment = Alignment.Center
        ) {
            InitialsAvatar(name = name, size = avatarSize - 10.dp, fontSize = 16.sp, imageUrl = withImageWidth(imageUrl, 160))
        }
        Text(name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(blockHeight)
                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                .background(if (first) BrandLightPrimary else MaterialTheme.colorScheme.surface)
                .then(if (first) Modifier else Modifier.border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f), RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 4.dp, bottomEnd = 4.dp))),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("$rank.", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = if (first) Color.White else MaterialTheme.colorScheme.onSurface)
            Text(points, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = if (first) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private val previewEntry = ScoreboardEntry(
    ranking = 4, personId = "1", personFirstName = "Jana", personLastName = "Nováková",
    totalScore = 182.0, lessonTotalScore = 120.0, groupTotalScore = 40.0, eventTotalScore = 7.0, manualTotalScore = 5.0, competitionTotalScore = 10.0
)

private val previewDetail = LeaderboardPersonDetail(
    entry = previewEntry,
    rank = 4,
    totalPeople = 57,
    parts = com.tkolymp.shared.viewmodels.LeaderboardLogic.breakdown(previewEntry),
    groups = listOf(LeaderboardGroup("1", "Hobby", "#3F51B5"), LeaderboardGroup("2", "Výkonnostní", "#E91E63"))
)

@Preview(name = "LeaderboardPersonSheet — Light")
@Composable
private fun LeaderboardPersonSheetPreviewLight() {
    AppTheme(darkTheme = false) { LeaderboardPersonSheet(detail = previewDetail, onOpenProfile = {}) }
}

@Preview(name = "LeaderboardPersonSheet — Dark")
@Composable
private fun LeaderboardPersonSheetPreviewDark() {
    AppTheme(darkTheme = true) { LeaderboardPersonSheet(detail = previewDetail, onOpenProfile = {}) }
}

@Preview(name = "LeaderboardRow — Light")
@Composable
private fun LeaderboardRowPreviewLight() {
    AppTheme(darkTheme = false) { LeaderboardRow(entry = previewEntry, rank = 4, isCurrent = false, onClick = {}) }
}

@Preview(name = "LeaderboardRow — Dark")
@Composable
private fun LeaderboardRowPreviewDark() {
    AppTheme(darkTheme = true) { LeaderboardRow(entry = previewEntry, rank = 4, isCurrent = true, onClick = {}) }
}
