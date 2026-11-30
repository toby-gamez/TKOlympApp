package com.tkolymp.tkolympapp.screens

import com.tkolymp.tkolympapp.components.PlatformTopBar
import com.tkolymp.tkolympapp.components.readableColumn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.tkolymp.tkolympapp.components.skeleton.SkeletonList
import com.tkolymp.tkolympapp.components.Button
import com.tkolymp.tkolympapp.components.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import com.tkolymp.tkolympapp.components.FilterChip
import com.tkolymp.tkolympapp.components.Icon
import com.tkolymp.tkolympapp.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.tkolymp.tkolympapp.components.OutlinedTextField
import com.tkolymp.tkolympapp.components.Scaffold
import com.tkolymp.tkolympapp.components.Slider
import com.tkolymp.tkolympapp.components.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.tkolymp.tkolympapp.components.TopAppBar
import androidx.compose.runtime.Composable
import com.tkolymp.tkolympapp.util.SkeletonCrossfade
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.people.Person
import com.tkolymp.shared.viewmodels.BirthdayNotificationViewModel
import com.tkolymp.tkolympapp.SwipeToReload
import com.tkolymp.tkolympapp.components.ErrorState
import com.tkolymp.tkolympapp.components.GroupedCheckRow
import com.tkolymp.tkolympapp.components.GroupedChoiceRow
import com.tkolymp.tkolympapp.components.GroupedSection
import com.tkolymp.tkolympapp.components.GroupedSwitchRow
import com.tkolymp.tkolympapp.components.SectionLabel
import com.tkolymp.tkolympapp.ui.theme.Spacing
import com.tkolymp.tkolympapp.util.normalizeForSearch
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BirthdayNotificationsScreen(onBack: () -> Unit = {}) {
    val viewModel = viewModel { BirthdayNotificationViewModel() }
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.load() }

    val d = state.draft

    Scaffold(
        topBar = {
            PlatformTopBar(title = AppStrings.current.notifications.birthdayNotificationsTitle, onBack = onBack)
        },
        snackbarHost = {},
        bottomBar = {
            Button(
                onClick = {
                    viewModel.save()
                    onBack()
                },
                modifier = Modifier
                    .readableColumn()
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(AppStrings.current.commonActions.save)
            }
        }
    ) { padding ->
        SwipeToReload(
            isRefreshing = state.isLoading,
            onRefresh = { viewModel.load() },
            modifier = Modifier.padding(padding)
        ) {
            val error = state.error
            SkeletonCrossfade(state.isLoading) { showSkeleton ->
            if (showSkeleton) {
                SkeletonList()
            } else if (error != null && state.nonTrainerPeople.isEmpty() && state.availableGroups.isEmpty()) {
                ErrorState(error = error, onRetry = { viewModel.load() })
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    // ── Enable toggle ────────────────────────────────────────────
                    item {
                        GroupedSection(modifier = Modifier.padding(top = Spacing.default)) {
                            item {
                                GroupedSwitchRow(
                                    title = AppStrings.current.notifications.birthdayNotificationsEnabled,
                                    checked = d.enabled,
                                    onCheckedChange = { viewModel.updateDraft(d.copy(enabled = it)) }
                                )
                            }
                        }
                    }

                    // ── Enabled-section (all conditional content in one animated item) ──
                    item {
                        AnimatedVisibility(
                            visible = d.enabled,
                            enter = fadeIn(tween(220)) + expandVertically(tween(220)),
                            exit = fadeOut(tween(160)) + shrinkVertically(tween(160))
                        ) {
                            Column {
                                // ── Všichni (shortcut) ───────────────────────────────
                                GroupedSection(modifier = Modifier.padding(top = 20.dp)) {
                                    item {
                                        GroupedSwitchRow(
                                            title = AppStrings.current.notifications.birthdayNotifyAllLabel,
                                            checked = d.notifyAll,
                                            onCheckedChange = { viewModel.updateDraft(d.copy(notifyAll = it)) }
                                        )
                                    }
                                }

                                // ── Granular options (hidden when notifyAll) ──────────
                                AnimatedVisibility(
                                    visible = !d.notifyAll,
                                    enter = fadeIn(tween(180)) + expandVertically(tween(180)),
                                    exit = fadeOut(tween(140)) + shrinkVertically(tween(140))
                                ) {
                                    Column {
                                        // ── Skupiny ──────────────────────────────────
                                        if (state.availableGroups.isNotEmpty()) {
                                            GroupedSection(header = AppStrings.current.notifications.birthdaySelectGroups) {
                                                item {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .horizontalScroll(rememberScrollState())
                                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        state.availableGroups.forEach { cohort ->
                                                            val cid = cohort.id ?: return@forEach
                                                            val selected = d.selectedCohortIds.contains(cid)
                                                            FilterChip(
                                                                selected = selected,
                                                                onClick = {
                                                                    val ids = if (selected)
                                                                        d.selectedCohortIds - cid
                                                                    else
                                                                        d.selectedCohortIds + cid
                                                                    viewModel.updateDraft(d.copy(selectedCohortIds = ids, notifyAll = false))
                                                                },
                                                                label = { Text(cohort.name ?: cid) }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        // ── Trenéři ──────────────────────────────────
                                        if (state.trainerPersonIds.isNotEmpty()) {
                                            val allTrainersSelected = state.trainerPersonIds.all { it in d.selectedPersonIds }
                                            GroupedSection(modifier = Modifier.padding(top = 20.dp)) {
                                                item {
                                                    GroupedCheckRow(
                                                        title = AppStrings.current.notifications.birthdayFilterTrainers,
                                                        checked = allTrainersSelected,
                                                        onCheckedChange = { isChecked ->
                                                            val newIds = if (isChecked)
                                                                d.selectedPersonIds + state.trainerPersonIds
                                                            else
                                                                d.selectedPersonIds - state.trainerPersonIds
                                                            viewModel.updateDraft(d.copy(selectedPersonIds = newIds, notifyTrainers = false, notifyAll = false))
                                                        }
                                                    )
                                                }
                                            }
                                        }

                                        // ── Konkrétní sportovci ───────────────────────
                                        SectionLabel(AppStrings.current.notifications.birthdaySelectPeople)
                                        var searchQuery by remember { mutableStateOf("") }
                                        OutlinedTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.default),
                                            singleLine = true,
                                            placeholder = { Text(AppStrings.current.people.searchByName) }
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        val displayed = remember(state.nonTrainerPeople, searchQuery) {
                                            if (searchQuery.isBlank()) state.nonTrainerPeople
                                            else {
                                                val q = normalizeForSearch(searchQuery.trim())
                                                state.nonTrainerPeople.filter { p ->
                                                    listOfNotNull(p.firstName, p.lastName).any {
                                                        normalizeForSearch(it).contains(q)
                                                    }
                                                }
                                            }
                                        }
                                        if (displayed.isNotEmpty()) {
                                            GroupedSection {
                                                displayed.forEach { person ->
                                                    item {
                                                        GroupedCheckRow(
                                                            title = birthdayPersonName(person),
                                                            checked = d.selectedPersonIds.contains(person.id),
                                                            onCheckedChange = { isChecked ->
                                                                val ids = if (isChecked)
                                                                    d.selectedPersonIds + person.id
                                                                else
                                                                    d.selectedPersonIds - person.id
                                                                viewModel.updateDraft(d.copy(selectedPersonIds = ids, notifyAll = false))
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // ── WHEN section ─────────────────────────────────────
                                val daysOptions = listOf(
                                    0 to AppStrings.current.notifications.birthdayDayOfLabel,
                                    1 to AppStrings.current.notifications.birthdayDayBeforeLabel,
                                    2 to "2 ${AppStrings.current.notifications.birthdayFewDaysBeforeLabel}",
                                    3 to "3 ${AppStrings.current.notifications.birthdayFewDaysBeforeLabel}",
                                    7 to "7 ${AppStrings.current.notifications.birthdayDaysBeforeLabel}"
                                )
                                GroupedSection(header = AppStrings.current.notifications.birthdayWhenLabel) {
                                    daysOptions.forEach { (days, label) ->
                                        item {
                                            GroupedChoiceRow(
                                                title = label,
                                                selected = d.daysBefore == days,
                                                onClick = { viewModel.updateDraft(d.copy(daysBefore = days)) }
                                            )
                                        }
                                    }
                                }

                                // ── HOUR section ─────────────────────────────────────
                                GroupedSection(
                                    header = "${AppStrings.current.notifications.birthdayNotificationHourLabel}: ${d.notificationHour}:00",
                                    modifier = Modifier.padding(bottom = Spacing.default)
                                ) {
                                    item {
                                        Slider(
                                            value = d.notificationHour.toFloat(),
                                            onValueChange = { viewModel.updateDraft(d.copy(notificationHour = it.toInt())) },
                                            valueRange = 6f..22f,
                                            steps = 15,
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

private fun birthdayPersonName(person: Person): String = buildString {
    listOfNotNull(person.prefixTitle, person.firstName, person.lastName)
        .filter { it.isNotBlank() }
        .joinTo(this, " ")
    if (!person.suffixTitle.isNullOrBlank()) append(", ${person.suffixTitle}")
}.ifBlank { person.id }
