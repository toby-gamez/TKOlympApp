package com.tkolymp.tkolympapp.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import com.tkolymp.tkolympapp.components.Card
import com.tkolymp.tkolympapp.components.LinearProgressIndicator
import com.tkolymp.shared.attendance.TrainerSeasonSummary
import com.tkolymp.tkolympapp.components.surfaceCardColors
import com.tkolymp.tkolympapp.components.cardLineBorder
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.utils.formatFullCalendarDate
import com.tkolymp.shared.viewmodels.AttendanceDay
import com.tkolymp.shared.viewmodels.TrainerAttendanceViewModel
import com.tkolymp.tkolympapp.SwipeToReload
import com.tkolymp.tkolympapp.components.AppTopBar
import com.tkolymp.tkolympapp.components.AttendanceEventCard
import com.tkolymp.tkolympapp.components.ErrorState
import com.tkolymp.tkolympapp.ui.theme.AppTheme
import com.tkolymp.tkolympapp.ui.theme.Spacing
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** Trainer screen listing past events with unfilled attendance, grouped by day, newest first. */
@Composable
fun AttendanceFillScreen(
    onBack: () -> Unit,
    onOpenEvent: (Long) -> Unit,
    bottomPadding: Dp = 0.dp
) {
    val viewModel = viewModel { TrainerAttendanceViewModel() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val s = AppStrings.current.attendanceFill
    var confirmDay by remember { mutableStateOf<AttendanceDay?>(null) }

    LaunchedEffect(Unit) { viewModel.load() }
    LaunchedEffect(state.saveFailed) {
        if (state.saveFailed) {
            snackbar.showSnackbar(s.saveFailed)
            viewModel.dismissSaveError()
        }
    }

    Scaffold(
        topBar = { AppTopBar(title = s.screenTitle, onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.padding(bottom = bottomPadding)) }
    ) { padding ->
        SwipeToReload(
            isRefreshing = state.isLoading,
            onRefresh = { scope.launch { viewModel.load(forceRefresh = true) } },
            modifier = Modifier.padding(top = padding.calculateTopPadding(), bottom = bottomPadding)
        ) {
            when {
                state.isLoading && state.events.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                state.error != null && state.events.isEmpty() -> ErrorState(message = state.error?.message)
                // Everything filled in: still show the season summary above the "all done" message.
                state.days.isEmpty() -> Column(Modifier.fillMaxSize()) {
                    state.summary?.let { summary ->
                        AttendanceSummaryCard(summary, Modifier.padding(horizontal = Spacing.default, vertical = Spacing.medium))
                    }
                    AttendanceAllFilled(Modifier.weight(1f))
                }
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = Spacing.default, vertical = Spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(Spacing.small)
                ) {
                    state.summary?.let { summary -> item(key = "season_summary") { AttendanceSummaryCard(summary) } }
                    state.days.forEach { day ->
                        item(key = "day_${day.date}") {
                            AttendanceDayHeader(day = day, onMarkDay = { confirmDay = day })
                        }
                        items(day.events, key = { "event_${it.id}" }) { event ->
                            AttendanceEventCard(
                                event = event,
                                saving = state.saving,
                                onSetStatus = viewModel::setStatus,
                                onAllAttended = { viewModel.markEventAttended(event.id) },
                                onOpenEvent = { onOpenEvent(event.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    confirmDay?.let { day ->
        AlertDialog(
            onDismissRequest = { confirmDay = null },
            title = { Text(s.confirmDayTitle.replace("{n}", day.pendingLessonCount.toString())) },
            text = { Text(s.confirmDayText.replace("{date}", dayLabel(day.date))) },
            confirmButton = {
                TextButton(onClick = { viewModel.markDayAttended(day.date); confirmDay = null }) {
                    Text(AppStrings.current.commonActions.confirm)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDay = null }) { Text(AppStrings.current.commonActions.cancel) }
            }
        )
    }
}

private fun dayLabel(date: LocalDate): String = formatFullCalendarDate(date, AppStrings.currentLanguage.code, false)

@Composable
private fun AttendanceDayHeader(day: AttendanceDay, onMarkDay: () -> Unit, modifier: Modifier = Modifier) {
    val s = AppStrings.current.attendanceFill
    Row(
        modifier = modifier.fillMaxWidth().padding(top = Spacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.small)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(dayLabel(day.date), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (day.pendingCount > 0) {
                Text(
                    s.pendingPeople.replace("{n}", day.pendingCount.toString()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        if (day.pendingLessonCount > 0) {
            FilledTonalButton(onClick = onMarkDay, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Filled.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(s.markDayAttended, modifier = Modifier.padding(start = Spacing.xs))
            }
        }
    }
}

@Composable
private fun AttendanceSummaryCard(summary: TrainerSeasonSummary, modifier: Modifier = Modifier) {
    val s = AppStrings.current.attendanceFill
    Card(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = surfaceCardColors(), border = cardLineBorder()) {
        Column(Modifier.padding(Spacing.default), verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
            Text(s.summaryTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SummaryValue(s.summaryLessons, summary.lessonCount.toString())
                SummaryValue(s.summaryGroups, summary.groupCount.toString())
                SummaryValue(s.summaryUnfilledEvents, summary.unfilledEvents.toString())
            }
            summary.filledRatio?.let { ratio ->
                Text("${s.summaryFilled}: ${(ratio * 100).roundToInt()} %", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun SummaryValue(label: String, value: String) {
    Column {
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AttendanceAllFilled(modifier: Modifier = Modifier) {
    val s = AppStrings.current.attendanceFill
    Column(
        modifier = modifier.fillMaxSize().padding(Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.medium, Alignment.CenterVertically)
    ) {
        Icon(Icons.Filled.TaskAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
        Text(s.allFilled, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(s.allFilledHint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Preview(name = "AttendanceAllFilled — Light")
@Composable
private fun AttendanceAllFilledPreviewLight() {
    AppTheme(darkTheme = false) { AttendanceAllFilled() }
}

@Preview(name = "AttendanceAllFilled — Dark")
@Composable
private fun AttendanceAllFilledPreviewDark() {
    AppTheme(darkTheme = true) { AttendanceAllFilled() }
}
