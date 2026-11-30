package com.tkolymp.tkolympapp.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.management.ConflictEvent
import com.tkolymp.shared.management.EventConflict
import com.tkolymp.shared.utils.formatTimesWithDateAlways
import com.tkolymp.shared.viewmodels.EventConflictsViewModel
import com.tkolymp.tkolympapp.SwipeToReload
import com.tkolymp.tkolympapp.components.EmptyState
import com.tkolymp.tkolympapp.components.ErrorBanner
import com.tkolymp.tkolympapp.components.ErrorState
import com.tkolymp.tkolympapp.components.Icon
import com.tkolymp.tkolympapp.components.PlatformTopBar
import com.tkolymp.tkolympapp.components.RowDivider
import com.tkolymp.tkolympapp.components.Scaffold
import com.tkolymp.tkolympapp.components.ScheduleCard
import com.tkolymp.tkolympapp.components.pressClickable
import com.tkolymp.tkolympapp.components.skeleton.SkeletonDetail
import com.tkolymp.tkolympapp.ui.theme.AppTheme
import com.tkolymp.tkolympapp.ui.theme.Spacing
import com.tkolymp.tkolympapp.util.SkeletonCrossfade
import kotlinx.coroutines.launch

/** Administrators: overlapping events of one person, each openable. */
@Composable
fun EventConflictsScreen(onBack: () -> Unit, onOpenEvent: (Long) -> Unit, bottomPadding: Dp = 0.dp) {
    val vm = viewModel { EventConflictsViewModel() }
    val state by vm.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val strings = AppStrings.current.club
    LaunchedEffect(Unit) { vm.load() }

    Scaffold(topBar = { PlatformTopBar(title = strings.conflictsTitle, onBack = onBack) }) { padding ->
        SwipeToReload(
            isRefreshing = state.isLoading,
            onRefresh = { scope.launch { vm.load() } },
            modifier = Modifier.padding(top = padding.calculateTopPadding(), bottom = bottomPadding)
        ) {
            SkeletonCrossfade(!state.isLoaded && state.error == null) { showSkeleton ->
                val error = state.error
                when {
                    showSkeleton -> SkeletonDetail()
                    !state.isLoaded && error != null -> ErrorState(error = error, onRetry = { scope.launch { vm.load() } })
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.default),
                        verticalArrangement = Arrangement.spacedBy(Spacing.small)
                    ) {
                        if (error != null) item { ErrorBanner(error = error) }
                        if (state.conflicts.isEmpty()) {
                            item { EmptyState(title = strings.conflictsEmpty, fullPage = true) }
                        } else {
                            item {
                                Text(
                                    strings.conflictsHint,
                                    modifier = Modifier.padding(vertical = Spacing.small),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        items(state.conflicts) { EventConflictCard(it, onOpenEvent) }
                    }
                }
            }
        }
    }
}

@Composable
private fun EventConflictCard(conflict: EventConflict, onOpenEvent: (Long) -> Unit, modifier: Modifier = Modifier) {
    ScheduleCard(modifier) {
        Text(
            conflict.personName?.takeIf { it.isNotBlank() } ?: AppStrings.current.dialogs.noName,
            modifier = Modifier.padding(start = Spacing.default, end = Spacing.default, top = Spacing.default),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        ConflictEventRow(conflict.first, onOpenEvent)
        RowDivider()
        ConflictEventRow(conflict.second, onOpenEvent)
    }
}

@Composable
private fun ConflictEventRow(event: ConflictEvent, onOpenEvent: (Long) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .pressClickable(0.995f) { onOpenEvent(event.id) }
            .padding(horizontal = Spacing.default, vertical = Spacing.small),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(event.name?.takeIf { it.isNotBlank() } ?: AppStrings.current.dialogs.noName, style = MaterialTheme.typography.bodyLarge)
            Text(
                formatTimesWithDateAlways(event.since, event.until),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val previewConflict = EventConflict(
    "1", "Jan Novák",
    ConflictEvent(1, "Lekce", "2026-12-01T16:00:00Z", "2026-12-01T16:45:00Z"),
    ConflictEvent(2, "Skupinový trénink", "2026-12-01T16:30:00Z", "2026-12-01T18:00:00Z"),
)

@Preview(name = "EventConflictCard — Light")
@Composable
private fun EventConflictCardPreviewLight() {
    AppTheme(darkTheme = false) { EventConflictCard(previewConflict, {}) }
}

@Preview(name = "EventConflictCard — Dark")
@Composable
private fun EventConflictCardPreviewDark() {
    AppTheme(darkTheme = true) { EventConflictCard(previewConflict, {}) }
}
