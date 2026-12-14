package com.tkolymp.tkolympapp.screens

// rememberDatePickerState imported above
import com.tkolymp.tkolympapp.components.SegmentedToggle
import com.tkolymp.tkolympapp.ui.theme.isAppleStyle
import com.tkolymp.tkolympapp.components.platform.PlatformDatePickerDialog
import com.tkolymp.tkolympapp.components.platform.PlatformTimePickerDialog
import com.tkolymp.tkolympapp.components.PlatformTopBar
import com.tkolymp.tkolympapp.components.cardLineBorder
import com.tkolymp.tkolympapp.components.surfaceCardColors
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Event
import com.tkolymp.tkolympapp.components.Button
import com.tkolymp.tkolympapp.components.Card
import com.tkolymp.tkolympapp.components.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import com.tkolymp.tkolympapp.components.FilterChip
import androidx.compose.material3.FilterChipDefaults
import com.tkolymp.tkolympapp.components.Icon
import com.tkolymp.tkolympapp.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.tkolymp.tkolympapp.components.OutlinedTextField
import com.tkolymp.tkolympapp.components.Scaffold
import com.tkolymp.tkolympapp.components.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import com.tkolymp.tkolympapp.components.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import com.tkolymp.tkolympapp.components.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import com.tkolymp.tkolympapp.util.settleIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.personalevents.PersonalEvent
import com.tkolymp.shared.personalevents.TrainingType
import com.tkolymp.shared.viewmodels.AppError
import com.tkolymp.tkolympapp.components.ErrorBanner
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import kotlin.time.Duration.Companion.hours

private fun formatLocalDate(d: kotlinx.datetime.LocalDate?): String {
    return d?.let { "${it.day}. ${it.month.number}. ${it.year}" } ?: ""
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonalEventEditScreen(eventId: String? = null, onSaved: () -> Unit = {}, onBack: () -> Unit = {}, bottomPadding: Dp = 0.dp) {
    val service = ServiceLocator.personalEventService
    val title = remember(eventId) { mutableStateOf(if (eventId.isNullOrBlank()) AppStrings.current.personalEvents.defaultTitle else "") }
    val startIso = remember { mutableStateOf(kotlin.time.Clock.System.now().toString()) }
    val endIso = remember { mutableStateOf(kotlin.time.Clock.System.now().plus(1.hours).toString()) }
    val trainingType = remember { mutableStateOf(TrainingType.GENERAL) }
    val isRecurring = remember { mutableStateOf(true) }
    val weekday = remember { mutableStateOf<Int?>(null) }
    val recurrenceStartIso = remember { mutableStateOf("") }
    val recurrenceEndIso = remember { mutableStateOf("") }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }
    var showRecurrenceStartDatePicker by remember { mutableStateOf(false) }
    var showRecurrenceEndDatePicker by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<AppError?>(null) }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(eventId) {
        if (!eventId.isNullOrBlank()) {
            val ev = service.getAll().find { it.id == eventId }
            if (ev != null) {
                title.value = ev.title
                trainingType.value = ev.type
                startIso.value = ev.startIso
                endIso.value = ev.endIso
                weekday.value = ev.recurrenceDayOfWeek
                    ?: try { Instant.parse(ev.startIso).toLocalDateTime(TimeZone.currentSystemDefault()).date.dayOfWeek.isoDayNumber.takeIf { it in 1..5 } } catch (_: Exception) { null }
                recurrenceStartIso.value = ev.recurrenceStartIso ?: ""
                recurrenceEndIso.value = ev.recurrenceEndIso ?: ""
                isRecurring.value = ev.recurrenceDayOfWeek != null
            }
        }
    }

    Scaffold(topBar = {
        PlatformTopBar(title = if (eventId.isNullOrBlank()) AppStrings.current.personalEvents.newTraining else AppStrings.current.personalEvents.editTraining, onBack = onBack)
    }) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding).settleIn().padding(horizontal = 12.dp).imePadding().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val focusManager = LocalFocusManager.current
            Card(modifier = Modifier.fillMaxWidth(), colors = surfaceCardColors(), border = cardLineBorder()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = title.value,
                        onValueChange = { title.value = it },
                        label = { Text(AppStrings.current.personalEvents.trainingTitle) },
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = { Icon(imageVector = Icons.Default.Event, contentDescription = null) }
                    )

                    Text(AppStrings.current.personalEvents.trainingTypeLabel, style = MaterialTheme.typography.bodyMedium)
                    if (isAppleStyle) {
                        // iOS: native segmented control (UISegmentedControl) instead of Material segmented buttons.
                        val types = listOf(TrainingType.STT, TrainingType.LAT, TrainingType.GENERAL)
                        SegmentedToggle(
                            labels = listOf(
                                AppStrings.current.personalEvents.trainingTypeSTT,
                                AppStrings.current.personalEvents.trainingTypeLAT,
                                AppStrings.current.personalEvents.trainingTypeGeneral
                            ),
                            selectedIndex = types.indexOf(trainingType.value),
                            onSelect = { i -> trainingType.value = types[i] },
                            fillWidth = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            val types = listOf(TrainingType.STT, TrainingType.LAT, TrainingType.GENERAL)
                            val labels = listOf(
                                AppStrings.current.personalEvents.trainingTypeSTT,
                                AppStrings.current.personalEvents.trainingTypeLAT,
                                AppStrings.current.personalEvents.trainingTypeGeneral
                            )
                            types.forEachIndexed { index, t ->
                                SegmentedButton(
                                    selected = (trainingType.value == t),
                                    onClick = { trainingType.value = t },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = types.size),
                                    icon = {}
                                ) { Text(labels[index], style = MaterialTheme.typography.labelSmall) }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = try {
                            val tm = Instant.parse(startIso.value).toLocalDateTime(TimeZone.currentSystemDefault()).time
                            "${tm.hour.toString().padStart(2,'0')}:${tm.minute.toString().padStart(2,'0')}"
                        } catch (_: Exception) { "" },
                        onValueChange = {},
                        label = { Text(AppStrings.current.personalEvents.startTime) },
                        modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) { focusManager.clearFocus(); showStartTimePicker = true } },
                        readOnly = true,
                        leadingIcon = { Icon(imageVector = Icons.Default.AccessTime, contentDescription = null) }
                    )
                    if (showStartTimePicker) {
                        PlatformTimePickerDialog(
                        initialHour = (try { kotlin.time.Instant.parse(startIso.value).toLocalDateTime(TimeZone.currentSystemDefault()).time } catch (_: Exception) { LocalTime(0,0) }).hour,
                        initialMinute = (try { kotlin.time.Instant.parse(startIso.value).toLocalDateTime(TimeZone.currentSystemDefault()).time } catch (_: Exception) { LocalTime(0,0) }).minute,
                        onConfirm = { h, m ->
                            val today = kotlin.time.Clock.System.todayIn(TimeZone.currentSystemDefault())
                            startIso.value = LocalDateTime(today, LocalTime(h, m)).toInstant(TimeZone.currentSystemDefault()).toString()
                            showStartTimePicker = false
                        },
                        onDismiss = { showStartTimePicker = false },
                    ) {
                            val t = try { kotlin.time.Instant.parse(startIso.value).toLocalDateTime(TimeZone.currentSystemDefault()).time } catch (_: Exception) { LocalTime(0,0) }
                            val timeState = rememberTimePickerState(initialHour = t.hour, initialMinute = t.minute)
                            androidx.compose.material3.AlertDialog(
                                onDismissRequest = { showStartTimePicker = false },
                                confirmButton = {
                                    Button(onClick = {
                                        val h = timeState.hour; val m = timeState.minute
                                        val today = kotlin.time.Clock.System.todayIn(TimeZone.currentSystemDefault())
                                        val iso = LocalDateTime(today, LocalTime(h,m)).toInstant(TimeZone.currentSystemDefault()).toString()
                                        startIso.value = iso
                                        showStartTimePicker = false
                                    }) { Text(AppStrings.current.ok) }
                                },
                                text = { TimePicker(state = timeState) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = try {
                            val tm2 = Instant.parse(endIso.value).toLocalDateTime(TimeZone.currentSystemDefault()).time
                            "${tm2.hour.toString().padStart(2,'0')}:${tm2.minute.toString().padStart(2,'0')}"
                        } catch (_: Exception) { "" },
                        onValueChange = {},
                        label = { Text(AppStrings.current.personalEvents.endTime) },
                        modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) { focusManager.clearFocus(); showEndTimePicker = true } },
                        readOnly = true,
                        leadingIcon = { Icon(imageVector = Icons.Default.AccessTime, contentDescription = null) }
                    )
                    if (showEndTimePicker) {
                        PlatformTimePickerDialog(
                        initialHour = (try { Instant.parse(endIso.value).toLocalDateTime(TimeZone.currentSystemDefault()).time } catch (_: Exception) { LocalTime(0,0) }).hour,
                        initialMinute = (try { Instant.parse(endIso.value).toLocalDateTime(TimeZone.currentSystemDefault()).time } catch (_: Exception) { LocalTime(0,0) }).minute,
                        onConfirm = { h, m ->
                            val today = kotlin.time.Clock.System.todayIn(TimeZone.currentSystemDefault())
                            endIso.value = LocalDateTime(today, LocalTime(h, m)).toInstant(TimeZone.currentSystemDefault()).toString()
                            showEndTimePicker = false
                        },
                        onDismiss = { showEndTimePicker = false },
                    ) {
                            val t2 = try { Instant.parse(endIso.value).toLocalDateTime(TimeZone.currentSystemDefault()).time } catch (_: Exception) { LocalTime(0,0) }
                            val timeState2 = rememberTimePickerState(initialHour = t2.hour, initialMinute = t2.minute)
                            androidx.compose.material3.AlertDialog(
                                onDismissRequest = { showEndTimePicker = false },
                                confirmButton = {
                                    Button(onClick = {
                                        val h = timeState2.hour; val m = timeState2.minute
                                        val today = kotlin.time.Clock.System.todayIn(TimeZone.currentSystemDefault())
                                        val iso = LocalDateTime(today, LocalTime(h,m)).toInstant(TimeZone.currentSystemDefault()).toString()
                                        endIso.value = iso
                                        showEndTimePicker = false
                                    }) { Text(AppStrings.current.ok) }
                                },
                                text = { TimePicker(state = timeState2) }
                            )
                        }
                    }

                    Text(AppStrings.current.personalEvents.weekday)
                    // show only Monday..Friday and highlight selection with background
                    val dayNames = (1..5).map { AppStrings.current.labels.weekdayShort(it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        dayNames.forEachIndexed { idx, d ->
                            val sel = idx + 1
                            FilterChip(
                                selected = (weekday.value == sel),
                                onClick = {
                                    weekday.value = sel
                                    if (recurrenceStartIso.value.isBlank()) {
                                        val today = kotlin.time.Clock.System.todayIn(TimeZone.currentSystemDefault())
                                        recurrenceStartIso.value = LocalDateTime(today, LocalTime(0,0)).toInstant(TimeZone.currentSystemDefault()).toString()
                                    }
                                    if (recurrenceEndIso.value.isBlank()) {
                                        val today = kotlin.time.Clock.System.todayIn(TimeZone.currentSystemDefault())
                                        var juneYear = today.year
                                        var juneLast = LocalDate(juneYear, 6, 30)
                                        if (juneLast < today) juneYear += 1
                                        juneLast = LocalDate(juneYear, 6, 30)
                                        val targetDow = when (sel) {
                                            1 -> DayOfWeek.MONDAY
                                            2 -> DayOfWeek.TUESDAY
                                            3 -> DayOfWeek.WEDNESDAY
                                            4 -> DayOfWeek.THURSDAY
                                            5 -> DayOfWeek.FRIDAY
                                            else -> DayOfWeek.MONDAY
                                        }
                                        var dEpoch = LocalDateTime(juneLast, LocalTime(0,0)).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
                                        val dayMillis = 24L * 60L * 60L * 1000L
                                        var candidate = Instant.fromEpochMilliseconds(dEpoch).toLocalDateTime(TimeZone.currentSystemDefault()).date
                                        while (candidate.dayOfWeek != targetDow) {
                                            dEpoch -= dayMillis
                                            candidate = Instant.fromEpochMilliseconds(dEpoch).toLocalDateTime(TimeZone.currentSystemDefault()).date
                                        }
                                        recurrenceEndIso.value = LocalDateTime(candidate, LocalTime(0,0)).toInstant(TimeZone.currentSystemDefault()).toString()
                                    }
                                },
                                modifier = Modifier.padding(6.dp),
                                label = { Text(d) },
                                colors = FilterChipDefaults.filterChipColors()
                            )
                        }
                    }

                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Checkbox(checked = isRecurring.value, onCheckedChange = { isRecurring.value = it })
                        Text(AppStrings.current.personalEvents.repeatWeekly, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }

            if (isRecurring.value) {
                Card(modifier = Modifier.fillMaxWidth(), colors = surfaceCardColors(), border = cardLineBorder()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val recStartDate = try { if (recurrenceStartIso.value.isBlank()) null else Instant.parse(recurrenceStartIso.value).toLocalDateTime(TimeZone.currentSystemDefault()).date } catch (_: Exception) { null }
                        val recStartMillis = recStartDate?.let { LocalDateTime(it, LocalTime(0,0)).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds() }
                        val recStartState = rememberDatePickerState(initialSelectedDateMillis = recStartMillis)
                        LaunchedEffect(recStartState.selectedDateMillis) {
                            val selMillis = recStartState.selectedDateMillis
                            if (selMillis != null) {
                                val sel = Instant.fromEpochMilliseconds(selMillis).toLocalDateTime(TimeZone.currentSystemDefault()).date
                                recurrenceStartIso.value = LocalDateTime(sel, LocalTime(0,0)).toInstant(TimeZone.currentSystemDefault()).toString()
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = try {
                                    if (recurrenceStartIso.value.isBlank()) "" else formatLocalDate(Instant.parse(recurrenceStartIso.value).toLocalDateTime(TimeZone.currentSystemDefault()).date)
                                } catch (_: Exception) { "" },
                                onValueChange = {},
                                label = { Text(AppStrings.current.personalEvents.recurrenceStart) },
                                modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) { focusManager.clearFocus(); showRecurrenceStartDatePicker = true } },
                                readOnly = true,
                                leadingIcon = { Icon(imageVector = Icons.Default.Event, contentDescription = null) }
                            )
                        }
                        if (showRecurrenceStartDatePicker) {
                            PlatformDatePickerDialog(
                            initialDate = recStartDate,
                            onConfirm = { sel ->
                                recurrenceStartIso.value = LocalDateTime(sel, LocalTime(0,0)).toInstant(TimeZone.currentSystemDefault()).toString()
                                showRecurrenceStartDatePicker = false
                            },
                            onDismiss = { showRecurrenceStartDatePicker = false },
                        ) {
                                DatePickerDialog(onDismissRequest = { showRecurrenceStartDatePicker = false }, confirmButton = {
                                    Button(onClick = {
                                        val selMillis = recStartState.selectedDateMillis
                                        if (selMillis != null) {
                                            val sel = Instant.fromEpochMilliseconds(selMillis).toLocalDateTime(TimeZone.currentSystemDefault()).date
                                            recurrenceStartIso.value = LocalDateTime(sel, LocalTime(0,0)).toInstant(TimeZone.currentSystemDefault()).toString()
                                        }
                                        showRecurrenceStartDatePicker = false
                                    }) { Text(AppStrings.current.ok) }
                                }) { DatePicker(state = recStartState) }
                            }
                        }

                        val recEndDate = try { if (recurrenceEndIso.value.isBlank()) null else Instant.parse(recurrenceEndIso.value).toLocalDateTime(TimeZone.currentSystemDefault()).date } catch (_: Exception) { null }
                        val recEndMillis = recEndDate?.let { LocalDateTime(it, LocalTime(0,0)).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds() }
                        val recEndState = rememberDatePickerState(initialSelectedDateMillis = recEndMillis)
                        LaunchedEffect(recEndState.selectedDateMillis) {
                            val selMillis = recEndState.selectedDateMillis
                            if (selMillis != null) {
                                val sel = Instant.fromEpochMilliseconds(selMillis).toLocalDateTime(TimeZone.currentSystemDefault()).date
                                recurrenceEndIso.value = LocalDateTime(sel, LocalTime(0,0)).toInstant(TimeZone.currentSystemDefault()).toString()
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = try {
                                    if (recurrenceEndIso.value.isBlank()) "" else formatLocalDate(Instant.parse(recurrenceEndIso.value).toLocalDateTime(TimeZone.currentSystemDefault()).date)
                                } catch (_: Exception) { "" },
                                onValueChange = {},
                                label = { Text(AppStrings.current.personalEvents.recurrenceEnd) },
                                modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) { focusManager.clearFocus(); showRecurrenceEndDatePicker = true } },
                                readOnly = true,
                                leadingIcon = { Icon(imageVector = Icons.Default.Event, contentDescription = null) }
                            )
                        }
                        if (showRecurrenceEndDatePicker) {
                            PlatformDatePickerDialog(
                            initialDate = recEndDate,
                            onConfirm = { sel ->
                                recurrenceEndIso.value = LocalDateTime(sel, LocalTime(0,0)).toInstant(TimeZone.currentSystemDefault()).toString()
                                showRecurrenceEndDatePicker = false
                            },
                            onDismiss = { showRecurrenceEndDatePicker = false },
                        ) {
                                DatePickerDialog(onDismissRequest = { showRecurrenceEndDatePicker = false }, confirmButton = {
                                    Button(onClick = {
                                        val selMillis = recEndState.selectedDateMillis
                                        if (selMillis != null) {
                                            val sel = Instant.fromEpochMilliseconds(selMillis).toLocalDateTime(TimeZone.currentSystemDefault()).date
                                            recurrenceEndIso.value = LocalDateTime(sel, LocalTime(0,0)).toInstant(TimeZone.currentSystemDefault()).toString()
                                        }
                                        showRecurrenceEndDatePicker = false
                                    }) { Text(AppStrings.current.ok) }
                                }) { DatePicker(state = recEndState) }
                            }
                        }
                    }
                }
            }

            Button(onClick = {
                val id = eventId ?: (kotlin.time.Clock.System.now().toEpochMilliseconds().toString() + "_${(0..Int.MAX_VALUE).random()}")
                // For non-recurring events with a selected weekday, shift the date to the
                // nearest occurrence of that weekday in the current week (Mon=1..Fri=5).
                val tz = TimeZone.currentSystemDefault()
                val resolvedStart: String
                val resolvedEnd: String
                val resolvedWeekday = weekday.value
                if (!isRecurring.value && resolvedWeekday != null) {
                    val targetDow = resolvedWeekday
                    val today = kotlin.time.Clock.System.todayIn(tz)
                    // Pick the nearest occurrence of targetDow that is today or in the future.
                    val currentDow = today.dayOfWeek.isoDayNumber // 1=Mon..7=Sun
                    val daysAhead = (targetDow - currentDow + 7) % 7
                    val targetDate = today.plus(daysAhead, kotlinx.datetime.DateTimeUnit.DAY)
                    val startTime = try { kotlin.time.Instant.parse(startIso.value).toLocalDateTime(tz).time } catch (_: Exception) { LocalTime(0, 0) }
                    val endTime = try { kotlin.time.Instant.parse(endIso.value).toLocalDateTime(tz).time } catch (_: Exception) { LocalTime(1, 0) }
                    resolvedStart = LocalDateTime(targetDate, startTime).toInstant(tz).toString()
                    resolvedEnd = LocalDateTime(targetDate, endTime).toInstant(tz).toString()
                } else {
                    resolvedStart = startIso.value
                    resolvedEnd = endIso.value
                }
                val ev = PersonalEvent(
                    id = id,
                    title = title.value,
                    type = trainingType.value,
                    startIso = resolvedStart,
                    endIso = resolvedEnd,
                    recurrenceDayOfWeek = if (isRecurring.value) weekday.value else null,
                    recurrenceStartIso = recurrenceStartIso.value.ifBlank { null },
                    recurrenceEndIso = recurrenceEndIso.value.ifBlank { null }
                )
                // save asynchronously to avoid blocking composition
                coroutineScope.launch {
                    kotlin.runCatching { service.save(ev) }
                        .onSuccess {
                            saveError = null
                            onSaved()
                        }
                        .onFailure { ex ->
                            saveError = AppError.generic(ex.message ?: AppStrings.current.errorMessages.errorUpdating, ex)
                        }
                }
            }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Text(AppStrings.current.personalEvents.saveTraining)
            }
            saveError?.let { err ->
                ErrorBanner(error = err, onRetry = null)
            }
        }
    }
}
