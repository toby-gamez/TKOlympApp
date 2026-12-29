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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import com.tkolymp.shared.viewmodels.TrainerAttendanceLogic
import com.tkolymp.shared.viewmodels.TrainerAttendanceViewModel
import com.tkolymp.tkolympapp.SwipeToReload
import com.tkolymp.tkolympapp.components.CircularProgressIndicator
import com.tkolymp.tkolympapp.components.FilledTonalButton
import com.tkolymp.tkolympapp.components.Icon
import com.tkolymp.tkolympapp.components.PlatformTopBar
import com.tkolymp.tkolympapp.components.Scaffold
import com.tkolymp.tkolympapp.components.SnackbarHost
import com.tkolymp.tkolympapp.components.platform.DialogAction
import com.tkolymp.tkolympapp.components.platform.DialogActionStyle
import com.tkolymp.tkolympapp.components.platform.PlatformAlertDialog
import com.tkolymp.tkolympapp.components.AttendanceEventFooter
import com.tkolymp.tkolympapp.components.AttendanceEventHeader
import com.tkolymp.tkolympapp.components.AttendancePersonRow
import com.tkolymp.tkolympapp.components.AttendanceShowAllRow
import com.tkolymp.tkolympapp.components.ErrorState
import com.tkolymp.tkolympapp.ui.theme.AppTheme
import com.tkolymp.tkolympapp.ui.theme.Spacing
import com.tkolymp.tkolympapp.util.FadeVisibility
import com.tkolymp.tkolympapp.util.cozyContentSize
import com.tkolymp.tkolympapp.util.cozyItem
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
    // Non-lesson event whose "rest attended" waits for confirmation; read back from state for the live count.
    var confirmEventId by remember { mutableStateOf<Long?>(null) }
    // Big events the trainer unfolded; screen-local, a reload folds them again.
    var expandedEvents by remember { mutableStateOf(emptySet<Long>()) }

    LaunchedEffect(Unit) { viewModel.load() }
    LaunchedEffect(state.saveFailed) {
        if (state.saveFailed) {
            snackbar.showSnackbar(s.saveFailed)
            viewModel.dismissSaveError()
        }
    }

    Scaffold(
        topBar = { PlatformTopBar(title = s.screenTitle, onBack = onBack) },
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
                // One lazy item per piece of an event (header, each person, show-all, footer), so a 50-person group
                // is composed as it scrolls into view; cardSegment draws the pieces as one card.
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = Spacing.default, vertical = Spacing.medium)
                ) {
                    state.summary?.let { summary -> item(key = "season_summary") { AttendanceSummaryCard(summary, cozyItem()) } }
                    state.days.forEach { day ->
                        item(key = "day_${day.date}") {
                            AttendanceDayHeader(day = day, onMarkDay = { confirmDay = day }, modifier = cozyItem().padding(top = Spacing.small))
                        }
                        day.events.forEach { event ->
                            val folded = TrainerAttendanceLogic.foldedRowCount(event, state.initialPending[event.id])
                            val expanded = event.id in expandedEvents
                            val rows = if (folded != null && !expanded) event.rows.take(folded) else event.rows
                            item(key = "event_${event.id}_head") {
                                AttendanceEventHeader(
                                    event = event,
                                    onMarkAttended = {
                                        if (event.isLesson) viewModel.markEventAttended(event.id) else confirmEventId = event.id
                                    },
                                    onOpenEvent = { onOpenEvent(event.id) },
                                    modifier = cozyItem().padding(top = Spacing.small)
                                )
                            }
                            items(rows, key = { "event_${event.id}_row_${it.registrationId}" }) { row ->
                                AttendancePersonRow(
                                    row = row,
                                    isSaving = row.registrationId in state.saving,
                                    onSetStatus = { status -> viewModel.setStatus(row.registrationId, status) },
                                    modifier = cozyItem()
                                )
                            }
                            if (folded != null) item(key = "event_${event.id}_more") {
                                AttendanceShowAllRow(
                                    modifier = cozyItem(),
                                    total = event.rows.size,
                                    expanded = expanded,
                                    onToggle = {
                                        expandedEvents = if (expanded) expandedEvents - event.id else expandedEvents + event.id
                                    }
                                )
                            }
                            item(key = "event_${event.id}_foot") { AttendanceEventFooter(cozyItem()) }
                        }
                    }
                }
            }
        }
    }

    confirmEventId?.let { id -> state.events.firstOrNull { it.id == id } }?.let { event ->
        PlatformAlertDialog(
            onDismissRequest = { confirmEventId = null },
            title = s.confirmDayTitle.replace("{n}", event.pendingCount.toString()),
            text = s.confirmEventText.replace("{event}", event.name.ifBlank { s.untitledEvent }),
            confirm = DialogAction(AppStrings.current.commonActions.confirm, prominent = true) {
                viewModel.markEventAttended(event.id); confirmEventId = null
            },
            dismiss = DialogAction(AppStrings.current.commonActions.cancel, style = DialogActionStyle.Cancel) { confirmEventId = null }
        )
    }

    confirmDay?.let { day ->
        PlatformAlertDialog(
            onDismissRequest = { confirmDay = null },
            title = s.confirmDayTitle.replace("{n}", day.pendingLessonCount.toString()),
            text = s.confirmDayText.replace("{date}", dayLabel(day.date)),
            confirm = DialogAction(AppStrings.current.commonActions.confirm, prominent = true) {
                viewModel.markDayAttended(day.date); confirmDay = null
            },
            dismiss = DialogAction(AppStrings.current.commonActions.cancel, style = DialogActionStyle.Cancel) { confirmDay = null }
        )
    }
}

private fun dayLabel(date: LocalDate): String = formatFullCalendarDate(date, AppStrings.currentLanguage.code, false)

@Composable
private fun AttendanceDayHeader(day: AttendanceDay, onMarkDay: () -> Unit, modifier: Modifier = Modifier) {
    val s = AppStrings.current.attendanceFill
    Row(
        modifier = modifier.fillMaxWidth().cozyContentSize().padding(top = Spacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.small)
    ) {
        Column(modifier = Modifier.weight(1f).cozyContentSize()) {
            Text(dayLabel(day.date), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (day.pendingCount > 0) {
                Text(
                    s.pendingPeople.replace("{n}", day.pendingCount.toString()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        FadeVisibility(day.pendingLessonCount > 0) {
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
