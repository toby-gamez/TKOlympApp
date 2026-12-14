package com.tkolymp.tkolympapp.screens

import com.tkolymp.tkolympapp.components.PlatformTopBar
import com.tkolymp.tkolympapp.components.skeleton.SkeletonDetail
import com.tkolymp.tkolympapp.components.cardLineBorder
import com.tkolymp.tkolympapp.components.surfaceCardColors
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
            // Lazy: a group can have dozens of members, each with an avatar to load. The members card is drawn as
            // one segment per row (cardSegment) so it still looks like a single card.
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp)
            ) {
                item(key = "header", contentType = "header") {
                // The member slices must touch, so the spacing between sections lives inside this item.
                Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

                }
                }

                item(key = "membersTitle", contentType = "membersTitle") {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .cardSegment(top = true, bottom = cohort.members.isEmpty())
                            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = if (cohort.members.isEmpty()) 12.dp else 0.dp)
                    ) {
                        Text("${AppStrings.current.people.cohortMembers} (${cohort.members.size})", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        if (cohort.members.isEmpty()) {
                            Text(
                                AppStrings.current.people.noCohortMembers,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                itemsIndexed(cohort.members, key = { i, m -> "member-${m.id}-$i" }, contentType = { _, _ -> "member" }) { i, m ->
                    val last = i == cohort.members.lastIndex
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .cardSegment(top = false, bottom = last)
                            .padding(start = 12.dp, end = 12.dp, bottom = if (last) 12.dp else 0.dp)
                    ) {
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

/**
 * Draws this lazy item as one horizontal slice of a surface card (same fill, 1dp line and 16dp corners as
 * [surfaceCardColors]/[cardLineBorder]): side lines always, the top edge and corners on the [top] slice, the bottom
 * edge and corners on the [bottom] slice. Stacked without spacing, the slices read as one card.
 */
@Composable
private fun Modifier.cardSegment(top: Boolean, bottom: Boolean): Modifier {
    val fill = MaterialTheme.colorScheme.surface
    val line = cardLineBorder().brush
    return drawBehind {
        val r = 16.dp.toPx()
        val stroke = 1.dp.toPx()
        val half = stroke / 2
        val shape = Path().apply {
            addRoundRect(
                RoundRect(
                    left = 0f, top = 0f, right = size.width, bottom = size.height,
                    topLeftCornerRadius = if (top) CornerRadius(r) else CornerRadius.Zero,
                    topRightCornerRadius = if (top) CornerRadius(r) else CornerRadius.Zero,
                    bottomRightCornerRadius = if (bottom) CornerRadius(r) else CornerRadius.Zero,
                    bottomLeftCornerRadius = if (bottom) CornerRadius(r) else CornerRadius.Zero,
                )
            )
        }
        drawPath(shape, fill)
        // Outline: inset by half a stroke, open at the edges that continue into the next slice.
        val w = size.width
        val h = size.height
        val outline = Path().apply {
            if (top) {
                moveTo(half, h)
                lineTo(half, r)
                arcTo(Rect(half, half, 2 * r - half, 2 * r - half), 180f, 90f, false)
                lineTo(w - r, half)
                arcTo(Rect(w - 2 * r + half, half, w - half, 2 * r - half), 270f, 90f, false)
                lineTo(w - half, if (bottom) h - r else h)
            } else {
                moveTo(half, 0f)
                lineTo(half, if (bottom) h - r else h)
                moveTo(w - half, 0f)
                lineTo(w - half, if (bottom) h - r else h)
            }
            if (bottom) {
                moveTo(w - half, h - r)
                arcTo(Rect(w - 2 * r + half, h - 2 * r + half, w - half, h - half), 0f, 90f, false)
                lineTo(r, h - half)
                arcTo(Rect(half, h - 2 * r + half, 2 * r - half, h - half), 90f, 90f, false)
                if (top) lineTo(half, r) else lineTo(half, h - r)
            }
        }
        drawPath(outline, line, style = Stroke(stroke))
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
