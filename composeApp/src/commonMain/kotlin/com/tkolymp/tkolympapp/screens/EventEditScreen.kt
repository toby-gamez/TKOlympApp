package com.tkolymp.tkolympapp.screens

import com.tkolymp.tkolympapp.components.platform.DialogActionStyle
import com.tkolymp.tkolympapp.components.SeriesChoiceDialog
import com.tkolymp.tkolympapp.components.ChipRowArrangement
import com.tkolymp.tkolympapp.components.menuContainerColor
import com.tkolymp.tkolympapp.components.menuShadowElevation
import com.tkolymp.tkolympapp.components.menuShape
import com.tkolymp.tkolympapp.components.menuTonalElevation
import com.tkolymp.tkolympapp.components.PlatformSelectField

import com.tkolymp.tkolympapp.components.DropdownTrailingIcon
import com.tkolymp.tkolympapp.components.platform.MenuItem
import com.tkolymp.tkolympapp.components.platform.PlatformDropdownMenu
import com.tkolymp.tkolympapp.components.BarAction
import com.tkolymp.tkolympapp.components.PlatformTopBar
import com.tkolymp.tkolympapp.components.skeleton.SkeletonForm
import com.tkolymp.tkolympapp.components.cardLineBorder
import com.tkolymp.tkolympapp.components.surfaceCardColors
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Place
import com.tkolymp.tkolympapp.components.Card
import com.tkolymp.tkolympapp.components.CircularProgressIndicator
import com.tkolymp.tkolympapp.components.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import com.tkolymp.tkolympapp.components.FilterChip
import com.tkolymp.tkolympapp.components.Icon
import com.tkolymp.tkolympapp.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.tkolymp.tkolympapp.components.OutlinedTextField
import com.tkolymp.tkolympapp.components.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.management.ManagedEventType
import com.tkolymp.shared.viewmodels.EventEditViewModel
import com.tkolymp.tkolympapp.components.DateTimeFields
import com.tkolymp.tkolympapp.components.ErrorBanner
import com.tkolymp.tkolympapp.components.OptionChips
import com.tkolymp.tkolympapp.components.OutlinedTextField
import com.tkolymp.tkolympapp.components.RepeatFields
import com.tkolymp.tkolympapp.components.RichHtmlEditor
import com.tkolymp.tkolympapp.components.platform.DialogAction
import com.tkolymp.tkolympapp.components.platform.PlatformAlertDialog
import com.tkolymp.tkolympapp.components.SwitchRow
import com.tkolymp.tkolympapp.components.TopAppBar
import com.tkolymp.tkolympapp.components.cardLineBorder
import com.tkolymp.tkolympapp.components.rememberRichHtmlEditorState
import com.tkolymp.tkolympapp.components.skeleton.SkeletonForm
import com.tkolymp.tkolympapp.components.surfaceCardColors
import com.tkolymp.tkolympapp.util.SkeletonCrossfade

internal fun ManagedEventType.label(): String {
    val s = AppStrings.current.management
    return when (this) {
        ManagedEventType.LESSON -> s.typeLesson
        ManagedEventType.GROUP -> s.typeGroup
        ManagedEventType.CAMP -> s.typeCamp
        ManagedEventType.RESERVATION -> s.typeReservation
        ManagedEventType.HOLIDAY -> s.typeHoliday
    }
}

/** Trainer / admin form for creating ([instanceId] null) or editing a club event. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventEditScreen(
    instanceId: Long?,
    onSaved: (Long) -> Unit,
    onBack: () -> Unit,
    bottomPadding: Dp = 0.dp,
) {
    val viewModel = viewModel(key = "event_edit_${instanceId ?: "new"}") { EventEditViewModel() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val strings = AppStrings.current.management
    val currentOnSaved by rememberUpdatedState(onSaved)

    val descriptionEditor = rememberRichHtmlEditorState()
    val scrollState = rememberScrollState()
    // Messages are shown at the top; without this a save from further down would seem to do nothing.
    LaunchedEffect(state.validationError, state.error) {
        if (state.validationError != null || state.error != null) scrollState.animateScrollTo(0)
    }

    LaunchedEffect(instanceId) { viewModel.load(instanceId) }
    // Seed the editor once the stored description has been loaded.
    LaunchedEffect(state.isLoaded) {
        if (state.isLoaded) descriptionEditor.loadOnce(state.draft.description)
    }
    LaunchedEffect(state.savedInstanceId) { state.savedInstanceId?.let { if (state.withoutDescription == 0 && state.notSavedDates == null) currentOnSaved(it) } }
    val leave = { state.savedInstanceId?.let { currentOnSaved(it) }; Unit }
    if (state.followingToAsk.isNotEmpty()) {
        SeriesChoiceDialog(
            title = strings.saveSeriesTitle,
            text = strings.repeatsUntil + " " + strings.saveSeriesText,
            following = state.followingToAsk,
            style = DialogActionStyle.Default,
            dismissLabel = AppStrings.current.commonActions.cancel,
            onChoose = viewModel::confirmSave,
            onDismiss = viewModel::dismissSave,
        )
    }
    state.notSavedDates?.let { dates ->
        PlatformAlertDialog(
            onDismissRequest = leave,
            title = AppStrings.current.commonActions.error,
            text = strings.someNotChanged.replace("{dates}", dates),
            confirm = DialogAction(AppStrings.current.commonActions.ok, prominent = true, onClick = leave),
        )
    }
    if (state.withoutDescription > 0) {
        PlatformAlertDialog(
            onDismissRequest = leave,
            title = strings.description,
            text = strings.descriptionNotSaved.replace("{n}", state.withoutDescription.toString()),
            confirm = DialogAction(AppStrings.current.commonActions.ok, prominent = true, onClick = leave),
        )
    }

    Scaffold(
        topBar = {
            PlatformTopBar(
                title = if (state.isEditing) strings.editEvent else strings.newEvent,
                onBack = onBack,
                actions = listOf(
                    BarAction(Icons.Filled.Check, AppStrings.current.commonActions.save, enabled = !state.isLoading && !state.isSaving) { viewModel.save(descriptionEditor.editedHtml(state.draft.description)) }
                )
            )
        },
    ) { padding ->
        SkeletonCrossfade(state.isLoading) { showSkeleton ->
        if (showSkeleton) {
            SkeletonForm(Modifier.padding(padding))
        } else {
        val draft = state.draft
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding(), bottom = bottomPadding)
                .imePadding()
                .verticalScroll(scrollState)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.validationError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            state.error?.let { ErrorBanner(error = it, onRetry = null) }

            Card(modifier = Modifier.fillMaxWidth(), colors = surfaceCardColors(), border = cardLineBorder()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = draft.name,
                        onValueChange = { v -> viewModel.updateDraft { it.copy(name = v) } },
                        label = { Text(strings.name) },
                        singleLine = true,
                        isError = state.validationError == strings.nameRequired,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(strings.type, style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = ChipRowArrangement) {
                        ManagedEventType.entries.forEach { type ->
                            FilterChip(
                                selected = draft.type == type,
                                onClick = { viewModel.updateDraft { it.copy(type = type) } },
                                label = { Text(type.label()) },
                            )
                        }
                    }
                    Text(AppStrings.current.events.disciplineLabel, style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = ChipRowArrangement) {
                        listOf("STANDARD", "LATIN", "CONDITIONING").forEach { d ->
                            FilterChip(
                                selected = d in draft.disciplines,
                                onClick = { viewModel.updateDraft { it.copy(disciplines = if (d in it.disciplines) it.disciplines - d else it.disciplines + d) } },
                                label = { Text(com.tkolymp.shared.event.disciplineLabel(d)) },
                            )
                        }
                    }
                    DateTimeFields(
                        label = strings.start,
                        value = state.start,
                        onDateChange = viewModel::setStartDate,
                        onTimeChange = viewModel::setStartTime,
                    )
                    DateTimeFields(
                        label = strings.end,
                        value = state.end,
                        onDateChange = viewModel::setEndDate,
                        onTimeChange = viewModel::setEndTime,
                    )
                }
            }

            if (!state.isEditing) Card(modifier = Modifier.fillMaxWidth(), colors = surfaceCardColors(), border = cardLineBorder()) {
                RepeatFields(
                    repeat = state.repeat,
                    until = state.repeatUntil,
                    occurrences = state.occurrences,
                    skippedDates = state.skippedDates,
                    onRepeatChange = viewModel::setRepeat,
                    onUntilChange = viewModel::setRepeatUntil,
                    onToggleDate = viewModel::toggleOccurrence,
                    modifier = Modifier.padding(12.dp),
                )
            }

            Card(modifier = Modifier.fillMaxWidth(), colors = surfaceCardColors(), border = cardLineBorder()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    var locationExpanded by remember { mutableStateOf(false) }
                    val locationName = state.options.locations.firstOrNull { it.id == draft.locationId }?.name
                        ?: if (state.isOtherLocation) strings.otherLocation else strings.selectLocation
                    val selectedLocation = when {
                        draft.locationId != null -> state.options.locations.indexOfFirst { it.id == draft.locationId }
                        state.isOtherLocation -> state.options.locations.size
                        else -> -1
                    }
                    PlatformSelectField(
                        label = strings.location,
                        value = locationName,
                        leadingIcon = Icons.Filled.Place,
                        selectedIndex = selectedLocation.takeIf { it >= 0 },
                        items = state.options.locations.map { loc -> MenuItem(loc.name) { viewModel.selectLocation(loc.id) } } +
                            MenuItem(strings.otherLocation) { viewModel.selectOtherLocation() },
                    ) {
                        ExposedDropdownMenuBox(expanded = locationExpanded, onExpandedChange = { locationExpanded = it }) {
                            OutlinedTextField(
                                value = locationName,
                                onValueChange = {},
                                readOnly = true,
                                singleLine = true,
                                label = { Text(strings.location) },
                                leadingIcon = { Icon(Icons.Filled.Place, contentDescription = null) },
                                trailingIcon = { DropdownTrailingIcon(expanded = locationExpanded) },
                                modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                            )
                            ExposedDropdownMenu(expanded = locationExpanded, onDismissRequest = { locationExpanded = false }, shape = menuShape(), containerColor = menuContainerColor(), tonalElevation = menuTonalElevation(), shadowElevation = menuShadowElevation()) {
                                state.options.locations.forEach { loc ->
                                    DropdownMenuItem(
                                        text = { Text(loc.name) },
                                        onClick = { viewModel.selectLocation(loc.id); locationExpanded = false },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(strings.otherLocation) },
                                    onClick = { viewModel.selectOtherLocation(); locationExpanded = false },
                                )
                            }
                        }
                    }
                    if (state.isOtherLocation) OutlinedTextField(
                        value = draft.locationText,
                        onValueChange = viewModel::setLocationText,
                        label = { Text(strings.locationText) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = state.capacityText,
                        onValueChange = viewModel::setCapacityText,
                        label = { Text(strings.capacity) },
                        singleLine = true,
                        isError = state.validationError == strings.invalidCapacity,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth(), colors = surfaceCardColors(), border = cardLineBorder()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OptionChips(
                        label = strings.trainers,
                        options = state.options.trainers,
                        selectedIds = draft.trainerPersonIds,
                        onToggle = viewModel::toggleTrainer,
                    )
                    OptionChips(
                        label = strings.cohorts,
                        options = state.options.cohorts,
                        selectedIds = draft.cohortIds,
                        onToggle = viewModel::toggleCohort,
                        hint = if (state.isEditing) strings.cohortsEditHint else null,
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth(), colors = surfaceCardColors(), border = cardLineBorder()) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    SwitchRow(strings.isVisible, draft.isVisible, { v -> viewModel.updateDraft { it.copy(isVisible = v) } })
                    SwitchRow(strings.isPublic, draft.isPublic, { v -> viewModel.updateDraft { it.copy(isPublic = v) } })
                    SwitchRow(strings.isLocked, draft.isLocked, { v -> viewModel.updateDraft { it.copy(isLocked = v) } })
                    SwitchRow(strings.enableNotes, draft.enableNotes, { v -> viewModel.updateDraft { it.copy(enableNotes = v) } })
                    if (state.isEditing) {
                        SwitchRow(strings.isCancelled, draft.isCancelled, { v -> viewModel.updateDraft { it.copy(isCancelled = v) } })
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth(), colors = surfaceCardColors(), border = cardLineBorder()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    RichHtmlEditor(state = descriptionEditor, label = strings.description, minLines = 5)
                }
            }
        }
        }
        }
    }
}
