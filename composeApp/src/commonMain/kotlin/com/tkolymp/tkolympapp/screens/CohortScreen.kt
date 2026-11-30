package com.tkolymp.tkolympapp.screens

import com.tkolymp.tkolympapp.components.PlatformTopBar
import com.tkolymp.tkolympapp.components.skeleton.SkeletonDetail
import com.tkolymp.tkolympapp.components.cardLineBorder
import com.tkolymp.tkolympapp.components.surfaceCardColors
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeaderWithImage(
                    title = cohort.name ?: AppStrings.current.dialogs.noName,
                    imageUrl = withImageWidth(cohort.imageUrl, 480),
                    shape = HeaderImageShape.RoundedRect,
                    keepImageRatio = true,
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

                if (state.competitions.isNotEmpty()) {
                    CohortCompetitionsCard(state.competitions, onOpenFederationEvent)
                }

                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = surfaceCardColors(), border = cardLineBorder()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("${AppStrings.current.people.cohortMembers} (${cohort.members.size})", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        if (cohort.members.isEmpty()) {
                            Text(
                                AppStrings.current.people.noCohortMembers,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        cohort.members.forEach { m ->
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
}

/** Upcoming competitions of the group's members. */
@Composable
private fun CohortCompetitionsCard(competitions: List<CohortCompetition>, onOpen: ((String) -> Unit)?, modifier: Modifier = Modifier) {
    Card(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = surfaceCardColors(), border = cardLineBorder()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text("${AppStrings.current.club.cohortCompetitions} (${competitions.size})", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            competitions.forEach { c ->
                val date = try { formatShortDate(LocalDate.parse(c.date)) } catch (_: Exception) { c.date }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .then(if (onOpen != null) Modifier.clickable { onOpen(c.eventId) } else Modifier)
                        .padding(vertical = 6.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(c.name?.takeIf { it.isNotBlank() } ?: AppStrings.current.dialogs.noName, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        listOfNotNull(date, c.location?.takeIf { it.isNotBlank() }).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (c.competitors.isNotEmpty()) {
                        Text(c.competitors.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private val previewCompetitions = listOf(CohortCompetition("1", "Taneční liga", "Olomouc", "2026-12-05", listOf("Jan Novák - Jana Nováková")))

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
