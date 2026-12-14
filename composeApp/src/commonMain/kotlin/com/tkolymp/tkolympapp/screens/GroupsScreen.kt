package com.tkolymp.tkolympapp.screens

import com.tkolymp.tkolympapp.components.PlatformTopBar
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.text.font.FontWeight
import com.tkolymp.tkolympapp.components.skeleton.SkeletonCohortList
import com.tkolymp.tkolympapp.components.cardLineBorder
import com.tkolymp.tkolympapp.components.pressClickable
import com.tkolymp.tkolympapp.components.surfaceCardColors
import com.tkolymp.tkolympapp.ui.theme.Spacing
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.tkolymp.tkolympapp.components.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import com.tkolymp.tkolympapp.components.Icon
import com.tkolymp.tkolympapp.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.tkolymp.tkolympapp.components.Scaffold
import androidx.compose.material3.Text
import com.tkolymp.tkolympapp.components.TopAppBar
import androidx.compose.runtime.Composable
import com.tkolymp.tkolympapp.util.SkeletonVisibility
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import com.tkolymp.tkolympapp.util.StaggeredItem
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.viewmodels.GroupsViewModel
import com.tkolymp.tkolympapp.SwipeToReload
import com.tkolymp.tkolympapp.components.parseColorOrDefault
import com.tkolymp.tkolympapp.platform.RemoteImage
import com.tkolymp.shared.utils.withImageWidth
import androidx.compose.ui.draw.clip
import kotlinx.coroutines.launch
import com.tkolymp.tkolympapp.components.ErrorBanner
import com.tkolymp.tkolympapp.components.BarChart
import com.tkolymp.tkolympapp.components.SegmentedToggle
import com.tkolymp.shared.club.StatBucket
import com.tkolymp.shared.viewmodels.GroupComparison
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupsScreen(onBack: () -> Unit = {}, onOpenCohort: ((String) -> Unit)? = null, bottomPadding: Dp = 0.dp) {
    val vm = viewModel { GroupsViewModel() }
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.load() }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(selectedTab, state.cohorts) {
        if (selectedTab == 1 && state.comparison.isEmpty()) vm.loadComparison()
    }

    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    var cardsVisible by remember { mutableStateOf(false) }
    LaunchedEffect(state.cohorts) { if (state.cohorts.isNotEmpty()) cardsVisible = true }

    Scaffold(
        topBar = {
            PlatformTopBar(title = AppStrings.current.otherScreen.trainingGroups, onBack = onBack)
        }
    ) { padding ->
        SwipeToReload(
            isRefreshing = state.isLoading,
            onRefresh = { scope.launch { vm.load() } },
            modifier = Modifier.padding(top = padding.calculateTopPadding(), bottom = bottomPadding)
        ) {
            Column(Modifier.fillMaxSize()) {
            SegmentedToggle(
                labels = listOf(AppStrings.current.club.groupsTabList, AppStrings.current.club.groupsTabComparison),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                fillWidth = true,
                modifier = Modifier.fillMaxWidth().padding(start = Spacing.default, end = Spacing.default, top = Spacing.small)
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.Top,
                horizontalAlignment = Alignment.Start
            ) {
            // Loading state is represented by the SwipeToReload indicator,
            // so we no longer show an additional inline progress row here.

            state.error?.let { err -> ErrorBanner(error = err) }

            SkeletonVisibility(state.isLoading && state.cohorts.isEmpty()) {
                SkeletonCohortList()
            }

            if (selectedTab == 1) {
                GroupsComparison(state.comparison, isLoading = state.comparisonLoading)
            } else Column(
                modifier = Modifier.padding(start = Spacing.default, end = Spacing.default, top = Spacing.medium),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                state.cohorts.forEachIndexed { i, cohort ->
                    StaggeredItem(index = i, visible = cardsVisible, baseDelayMs = 50) {
                        val color = try { parseColorOrDefault(cohort.colorRgb) } catch (_: Exception) { MaterialTheme.colorScheme.primary }
                        val open = cohort.id?.let { id -> onOpenCohort?.let { open -> { open(id) } } }
                        Card(
                            modifier = Modifier.fillMaxWidth().let { if (open != null) it.pressClickable(0.985f, open) else it },
                            shape = RoundedCornerShape(16.dp),
                            colors = surfaceCardColors(),
                            border = cardLineBorder()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                val swatch = @Composable { Box(Modifier.size(44.dp).background(color, CircleShape)) }
                                val imageUrl = cohort.imageUrl
                                if (imageUrl != null) {
                                    RemoteImage(
                                        url = withImageWidth(imageUrl, 128),
                                        modifier = Modifier.size(44.dp).clip(CircleShape),
                                        fallback = { swatch() }
                                    )
                                } else {
                                    swatch()
                                }
                                Text(
                                    text = cohort.name ?: AppStrings.current.dialogs.noName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                if (open != null) {
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(Spacing.default))
        }
            }
        }
    }
}

/** One card per group (and the whole club) with its age, STT and LAT distribution. */
@Composable
private fun GroupsComparison(rows: List<GroupComparison>, isLoading: Boolean, modifier: Modifier = Modifier) {
    val c = AppStrings.current.club
    Column(
        modifier = modifier.padding(start = Spacing.default, end = Spacing.default, top = Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (rows.isEmpty() && isLoading) SkeletonCohortList()
        rows.forEach { row ->
            val color = row.cohort?.let { try { parseColorOrDefault(it.colorRgb) } catch (_: Exception) { null } }
                ?: MaterialTheme.colorScheme.onSurfaceVariant
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = surfaceCardColors(), border = cardLineBorder()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(12.dp).background(color, CircleShape))
                        Text(
                            text = row.cohort?.let { it.name ?: AppStrings.current.dialogs.noName } ?: c.groupsWholeClub,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${c.groupsMembers}: ${row.stats.dancers}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ComparisonChart(c.cohortStatsAge, row.stats.age)
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        ComparisonChart(c.cohortStatsStt, row.stats.standard, Modifier.weight(1f))
                        ComparisonChart(c.cohortStatsLat, row.stats.latin, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonChart(title: String, buckets: List<StatBucket>, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        BarChart(data = buckets.map { it.label to it.count }, labelEvery = 1, chartHeight = 56.dp)
    }
}
