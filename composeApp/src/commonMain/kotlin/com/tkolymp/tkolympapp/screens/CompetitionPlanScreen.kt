package com.tkolymp.tkolympapp.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import com.tkolymp.tkolympapp.components.surfaceCardColors
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tkolymp.shared.competitionplan.PlanOption
import com.tkolymp.shared.competitionplan.PlanStatus
import com.tkolymp.shared.competitionplan.PlanTarget
import com.tkolymp.shared.competitionplan.PlannedCompetition
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.viewmodels.CompetitionPlanState
import com.tkolymp.shared.viewmodels.CompetitionPlanViewModel
import com.tkolymp.shared.viewmodels.PLAN_FEDERATIONS
import com.tkolymp.shared.viewmodels.PLAN_MONTH_OPTIONS
import com.tkolymp.tkolympapp.SwipeToReload
import com.tkolymp.tkolympapp.components.EmptyState
import com.tkolymp.tkolympapp.components.ErrorState
import com.tkolymp.tkolympapp.components.FilterChip
import com.tkolymp.tkolympapp.components.Icon
import com.tkolymp.tkolympapp.components.InfoPill
import com.tkolymp.tkolympapp.components.PlatformTopBar
import com.tkolymp.tkolympapp.components.RowDivider
import com.tkolymp.tkolympapp.components.Scaffold
import com.tkolymp.tkolympapp.components.ScheduleCard
import com.tkolymp.tkolympapp.components.SearchField
import com.tkolymp.tkolympapp.components.platform.PlatformBottomSheet
import com.tkolymp.tkolympapp.components.skeleton.SkeletonRows
import com.tkolymp.tkolympapp.components.successColor
import com.tkolymp.tkolympapp.components.successContainerColor
import com.tkolymp.tkolympapp.ui.theme.AppTheme
import com.tkolymp.tkolympapp.ui.theme.Spacing

/** Which list the target picker shows. */
private enum class PickerKind { PERSON, COUPLE, COHORT }

@Composable
fun CompetitionPlanScreen(
    onBack: () -> Unit = {},
    onOpenFederationEvent: (id: Long) -> Unit = {},
    bottomPadding: Dp = 0.dp
) {
    val viewModel = viewModel { CompetitionPlanViewModel() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { if (state.competitions.isEmpty() && !state.isLoading) viewModel.load() }
    var picker by remember { mutableStateOf<PickerKind?>(null) }

    Scaffold(
        topBar = { PlatformTopBar(title = AppStrings.current.competitionPlan.title, onBack = onBack) }
    ) { padding ->
        SwipeToReload(
            isRefreshing = state.isLoading && state.competitions.isNotEmpty(),
            onRefresh = { viewModel.load() },
            modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding(), bottom = bottomPadding)
        ) {
            CompetitionPlanContent(
                state = state,
                onPickMine = { viewModel.selectTarget(PlanTarget.Mine) },
                onPick = { kind -> viewModel.loadOptions(); picker = kind },
                onSelectMonths = viewModel::selectMonths,
                onSelectFederation = viewModel::selectFederation,
                onRetry = { viewModel.load() },
                onOpenEvent = onOpenFederationEvent
            )
        }
    }

    picker?.let { kind ->
        val options = state.options
        val list = when (kind) {
            PickerKind.PERSON -> options?.people
            PickerKind.COUPLE -> options?.couples
            PickerKind.COHORT -> options?.cohorts
        }
        PlatformBottomSheet(onDismissRequest = { picker = null }) {
            TargetPicker(
                title = pickerTitle(kind),
                options = list,
                onSelect = { option ->
                    picker = null
                    viewModel.selectTarget(
                        when (kind) {
                            PickerKind.PERSON -> PlanTarget.Person(option.id, option.name)
                            PickerKind.COUPLE -> PlanTarget.Couple(option.id, option.name)
                            PickerKind.COHORT -> PlanTarget.Cohort(option.id, option.name)
                        }
                    )
                }
            )
        }
    }
}

private fun pickerTitle(kind: PickerKind): String = with(AppStrings.current.competitionPlan) {
    when (kind) {
        PickerKind.PERSON -> person
        PickerKind.COUPLE -> couple
        PickerKind.COHORT -> cohort
    }
}

@Composable
private fun CompetitionPlanContent(
    state: CompetitionPlanState,
    onPickMine: () -> Unit,
    onPick: (PickerKind) -> Unit,
    onSelectMonths: (Int) -> Unit,
    onSelectFederation: (String?) -> Unit,
    onRetry: () -> Unit,
    onOpenEvent: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = AppStrings.current.competitionPlan
    val groups = remember(state.visible) { state.visible.groupBy { (it.eventId ?: it.competitionId) to it.date }.toList() }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item(key = "filters") {
            Column(Modifier.padding(vertical = Spacing.small), verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                Text(
                    strings.info,
                    Modifier.padding(horizontal = Spacing.default),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ChipRow {
                    val t = state.target
                    FilterChip(selected = t is PlanTarget.Mine, onClick = onPickMine, label = { Text(strings.mine) })
                    FilterChip(selected = t is PlanTarget.Person, onClick = { onPick(PickerKind.PERSON) },
                        label = { Text((t as? PlanTarget.Person)?.name ?: strings.person, maxLines = 1) })
                    FilterChip(selected = t is PlanTarget.Couple, onClick = { onPick(PickerKind.COUPLE) },
                        label = { Text((t as? PlanTarget.Couple)?.name ?: strings.couple, maxLines = 1) })
                    FilterChip(selected = t is PlanTarget.Cohort, onClick = { onPick(PickerKind.COHORT) },
                        label = { Text((t as? PlanTarget.Cohort)?.name ?: strings.cohort, maxLines = 1) })
                }
                ChipRow {
                    PLAN_MONTH_OPTIONS.forEach { m ->
                        FilterChip(selected = state.months == m, onClick = { onSelectMonths(m) }, label = { Text(strings.monthsLabel.replace("%d", m.toString())) })
                    }
                }
                ChipRow {
                    FilterChip(selected = state.federation == null, onClick = { onSelectFederation(null) }, label = { Text(strings.allFederations) })
                    PLAN_FEDERATIONS.forEach { code ->
                        val count = state.competitions.count { it.federation == code }
                        FilterChip(
                            selected = state.federation == code,
                            onClick = { onSelectFederation(code) },
                            label = { Text(if (state.isLoading) federationLabel(code) else "${federationLabel(code)} ($count)") }
                        )
                    }
                }
            }
        }
        val error = state.error
        when {
            state.isLoading && state.competitions.isEmpty() -> item(key = "loading") { SkeletonRows() }
            error != null && state.competitions.isEmpty() -> item(key = "error") { ErrorState(error, onRetry = onRetry) }
            groups.isEmpty() -> item(key = "empty") { EmptyState(strings.empty, icon = Icons.Outlined.EditCalendar) }
            else -> groups.forEach { (key, rows) ->
                // One lazy item per row: a card holding thousands of rows composed eagerly exhausted the heap.
                val groupKey = "${key.first}_${key.second}"
                item(key = "h_$groupKey") {
                    PlanCardSlice(top = true, bottom = false) { PlanEventHeader(rows.first(), onClick = rows.first().eventId?.let { id -> { onOpenEvent(id) } }) }
                }
                itemsIndexed(rows, key = { i, r -> "r_${groupKey}_${r.competitionId}_${r.competitorName}_$i" }) { i, row ->
                    PlanCardSlice(top = false, bottom = i == rows.lastIndex) { RowDivider(); PlanRow(row) }
                }
            }
        }
    }
}

/** One horizontal slice of a card, so a long card can be split across lazy items without losing its outline. */
@Composable
private fun PlanCardSlice(top: Boolean, bottom: Boolean, content: @Composable () -> Unit) {
    val r = 16.dp
    val shape = RoundedCornerShape(topStart = if (top) r else 0.dp, topEnd = if (top) r else 0.dp, bottomStart = if (bottom) r else 0.dp, bottomEnd = if (bottom) r else 0.dp)
    Column(
        Modifier.padding(horizontal = Spacing.default).padding(top = if (top) 6.dp else 0.dp, bottom = if (bottom) 6.dp else 0.dp)
            .fillMaxWidth().clip(shape).background(surfaceCardColors().containerColor)
    ) { content() }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.default),
        horizontalArrangement = Arrangement.spacedBy(Spacing.small)
    ) { content() }
}

/** Date tile, event name, place and federation; opens the event detail. */
@Composable
private fun PlanEventHeader(c: PlannedCompetition, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val parts = formatIsoDate(c.date).split(". ")
    Row(
        modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            Text(parts.getOrElse(0) { "" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimary)
            Text(AppStrings.current.danceOrg.monthShort(parts.getOrNull(1)?.toIntOrNull() ?: 0), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary)
        }
        Column(Modifier.weight(1f)) {
            Text(c.eventName ?: "–", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2)
            val sub = listOfNotNull(federationLabel(c.federation), c.place?.takeIf { it.isNotBlank() }).joinToString(" · ")
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        if (onClick != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PlanRow(c: PlannedCompetition, modifier: Modifier = Modifier) {
    val strings = AppStrings.current
    Row(
        modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(c.categoryName?.let { strings.competition.formatType(it) } ?: "–", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 2)
            val sub = listOfNotNull(
                c.competitorName?.takeIf { it.isNotBlank() && c.status == PlanStatus.REGISTERED },
                c.checkInEnd?.take(5)?.let { "${strings.competition.checkIn} $it" }
            ).joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
        when (c.status) {
            PlanStatus.REGISTERED -> InfoPill(strings.competitionPlan.statusRegistered, successContainerColor(), successColor())
            PlanStatus.CANCELLED -> InfoPill(strings.competitionPlan.statusCancelled, MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
            PlanStatus.SUGGESTED -> InfoPill(strings.competitionPlan.statusSuggested, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

/** Searchable list of people, couples or cohorts; [options] null while it loads. */
@Composable
private fun TargetPicker(title: String, options: List<PlanOption>?, onSelect: (PlanOption) -> Unit, modifier: Modifier = Modifier) {
    val strings = AppStrings.current.competitionPlan
    var query by remember { mutableStateOf("") }
    Column(modifier.fillMaxWidth().padding(bottom = Spacing.default), verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
        Text(title, Modifier.padding(horizontal = Spacing.default), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        SearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = strings.search,
            onTrailingClick = { query = "" },
            trailingDescription = AppStrings.current.cancel,
            modifier = Modifier.padding(horizontal = Spacing.default)
        )
        when {
            options == null -> SkeletonRows()
            else -> {
                val filtered = remember(options, query) {
                    val q = query.trim()
                    if (q.isEmpty()) options else options.filter { it.name.contains(q, ignoreCase = true) }
                }
                if (filtered.isEmpty()) {
                    Text(strings.nothingFound, Modifier.fillMaxWidth().padding(Spacing.default), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                        items(filtered, key = { it.id }) { option ->
                            Box(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onSelect(option) }.padding(horizontal = Spacing.default, vertical = 12.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(option.name, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}

private val previewState = CompetitionPlanState(
    competitions = listOf(
        PlannedCompetition(1, "csts", "2027-01-16", "09:30:00", "CUP", "Adult Latin C", 10, "Zimní pohár", "Olomouc", "Jan Novák – Eva Malá", PlanStatus.SUGGESTED),
        PlannedCompetition(2, "csts", "2027-01-16", "13:00:00", "CUP", "Adult Standard C", 10, "Zimní pohár", "Olomouc", "Jan Novák – Eva Malá", PlanStatus.REGISTERED),
        PlannedCompetition(3, "wdsf", "2027-02-06", null, "RANKING", "Adult Latin", 11, "WDSF Open", "Praha", "Jan Novák – Eva Malá", PlanStatus.SUGGESTED)
    )
)

@Composable
private fun PreviewContent() = CompetitionPlanContent(previewState, {}, {}, {}, {}, {}, {})

@Preview(name = "CompetitionPlanContent — Light")
@Composable
private fun CompetitionPlanPreviewLight() {
    AppTheme(darkTheme = false) { PreviewContent() }
}

@Preview(name = "CompetitionPlanContent — Dark")
@Composable
private fun CompetitionPlanPreviewDark() {
    AppTheme(darkTheme = true) { PreviewContent() }
}
