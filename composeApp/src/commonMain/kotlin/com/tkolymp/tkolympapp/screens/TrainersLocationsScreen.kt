package com.tkolymp.tkolympapp.screens

import com.tkolymp.tkolympapp.components.PlatformTopBar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.tkolymp.tkolympapp.components.skeleton.SkeletonList
import com.tkolymp.tkolympapp.components.AppTopBar
import com.tkolymp.tkolympapp.components.SectionLabel
import com.tkolymp.tkolympapp.components.SegmentedToggle
import com.tkolymp.tkolympapp.components.accentColor
import com.tkolymp.tkolympapp.components.cardLineBorder
import com.tkolymp.tkolympapp.components.pressClickable
import com.tkolymp.tkolympapp.components.surfaceCardColors
import com.tkolymp.tkolympapp.ui.theme.BrandLightPrimary
import com.tkolymp.tkolympapp.ui.theme.Spacing
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Place
import com.tkolymp.tkolympapp.components.Card
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import com.tkolymp.tkolympapp.components.Icon
import com.tkolymp.tkolympapp.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.tkolymp.tkolympapp.components.Scaffold
import androidx.compose.material3.Text
import com.tkolymp.tkolympapp.components.TopAppBar
import androidx.compose.runtime.Composable
import com.tkolymp.tkolympapp.util.SkeletonCrossfade
import com.tkolymp.tkolympapp.util.cozyItem
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.rememberCoroutineScope
import com.tkolymp.shared.club.Trainer
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.viewmodels.TrainersLocationsViewModel
import com.tkolymp.tkolympapp.SwipeToReload
import com.tkolymp.tkolympapp.components.InitialsAvatar
import com.tkolymp.tkolympapp.util.StaggeredItem
import kotlinx.coroutines.launch
import com.tkolymp.tkolympapp.components.EmptyState
import com.tkolymp.tkolympapp.components.ErrorState
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.PersonOff

private const val NAME_WEIGHT = 2.5f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrainersLocationsScreen(onBack: () -> Unit = {}, onOpenPerson: ((String) -> Unit)? = null) {
    val vm = viewModel { TrainersLocationsViewModel() }
    val state by vm.state.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(Unit) { vm.load() }

    val scope = rememberCoroutineScope()
    var cardsVisible by remember { mutableStateOf(false) }
    LaunchedEffect(state.clubData) { if (state.clubData != null) cardsVisible = true }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(topBar = {
        PlatformTopBar(title = AppStrings.current.otherScreen.trainersAndSpaces, onBack = onBack)
    }) { padding ->
        SwipeToReload(
            isRefreshing = state.isLoading,
            onRefresh = { scope.launch { vm.load() } },
            modifier = Modifier.padding(padding)
        ) {
            val club = state.clubData
            SkeletonCrossfade(club == null && state.isLoading) { showSkeleton ->
            if (showSkeleton) {
                SkeletonList()
            } else {

            val visibleTrainers = club?.trainers?.filter { t ->
                if (t.isVisible == false) return@filter false
                val p = t.person
                val name = listOfNotNull(p?.firstName?.takeIf { it.isNotBlank() }, p?.lastName?.takeIf { it.isNotBlank() }).joinToString(" ")
                name.isNotBlank()
            } ?: emptyList()

            Column(modifier = Modifier.fillMaxSize()) {
                SegmentedToggle(
                    labels = listOf(AppStrings.current.people.tabOverview, AppStrings.current.people.tabWorkload),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                    fillWidth = true,
                    modifier = Modifier.fillMaxWidth().padding(start = Spacing.default, end = Spacing.default, top = Spacing.small)
                )

                AnimatedContent(targetState = selectedTab, modifier = Modifier.fillMaxSize()) { tab ->
                    when (tab) {
                        1 -> TrainerHeatmapTab(
                            trainers = visibleTrainers,
                            counts = state.trainerLessonCounts
                        )
                        else -> {
                            if (state.error != null) {
                                ErrorState(message = state.error?.message)
                            } else if (club == null || (club.locations.isEmpty() && club.trainers.isEmpty())) {
                                EmptyState(title = AppStrings.current.commonActions.noData, fullPage = true)
                            } else {
                                LazyColumn(modifier = Modifier) {
                                    item(key = "header_locations") {
                                        SectionLabel(AppStrings.current.people.trainingSpaces)
                                    }

                                    val visibleLocations = club.locations.filter { loc ->
                                        val n = loc.name?.trim()
                                        !n.isNullOrBlank() && !n.equals("ZRUŠENO", ignoreCase = true)
                                    }

                                    if (visibleLocations.isNotEmpty()) {
                                        itemsIndexed(visibleLocations, key = { index, loc -> "loc_${index}_${loc.name ?: loc.hashCode()}" }) { index, loc ->
                                            StaggeredItem(index = index, visible = cardsVisible, baseDelayMs = 50, modifier = cozyItem()) {
                                                Card(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = Spacing.default, vertical = 4.dp)
                                                        .pressClickable(0.99f) {
                                                            val q = loc.name ?: return@pressClickable
                                                            val encoded = q.map { c ->
                                                                when {
                                                                    c.isLetterOrDigit() || c in "-_.~" -> c.toString()
                                                                    c == ' ' -> "+"
                                                                    else -> "%${c.code.toString(16).uppercase()}"
                                                                }
                                                            }.joinToString("")
                                                            try { uriHandler.openUri("https://www.google.com/maps/search/?api=1&query=$encoded") } catch (_: Exception) { }
                                                        },
                                                    shape = RoundedCornerShape(16.dp),
                                                    colors = surfaceCardColors(),
                                                    border = cardLineBorder()
                                                ) {
                                                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                                        Box(
                                                            Modifier.size(38.dp).background(MaterialTheme.colorScheme.tertiaryContainer, RoundedCornerShape(10.dp)),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Icon(imageVector = Icons.Filled.Place, contentDescription = AppStrings.current.people.trainingSpaces, tint = accentColor(), modifier = Modifier.size(20.dp))
                                                        }
                                                        Spacer(modifier = Modifier.width(12.dp))
                                                        Text(text = loc.name ?: AppStrings.current.dialogs.noName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        item(key = "no_locations") { EmptyState(title = AppStrings.current.people.noTrainingSpaces, icon = Icons.Outlined.LocationOff) }
                                    }

                                    item(key = "header_trainers") {
                                        SectionLabel(AppStrings.current.profile.trainers)
                                    }

                                    fun formatPrice(amount: Double?, currency: String?): String? {
                                        if (amount == null) return null
                                        val isWhole = amount.rem(1.0) == 0.0
                                        val amtStr = if (isWhole) amount.toInt().toString() else { val s = kotlin.math.round(amount * 100).toLong(); "${s / 100}.${kotlin.math.abs(s % 100).toString().padStart(2, '0')}" }
                                        val cur = currency?.uppercase()
                                        val c = AppStrings.current.profile.couple
                                        return when (cur) {
                                            "EUR" -> "$amtStr € /$c, 45'"
                                            "USD" -> "$$amtStr /$c, 45'"
                                            else -> "$amtStr,- /$c, 45'"
                                        }
                                    }

                                    if (visibleTrainers.isNotEmpty()) {
                                        itemsIndexed(visibleTrainers, key = { index, t -> "trainer_${index}_${t.person?.id ?: t.hashCode()}" }) { index, t ->
                                            StaggeredItem(index = index, visible = cardsVisible, baseDelayMs = 50, modifier = cozyItem()) {
                                                Card(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = Spacing.default, vertical = 4.dp)
                                                        .then(t.person?.id?.let { id -> onOpenPerson?.let { open -> Modifier.pressClickable(0.99f) { open(id) } } } ?: Modifier),
                                                    shape = RoundedCornerShape(16.dp),
                                                    colors = surfaceCardColors(),
                                                    border = cardLineBorder()
                                                ) {
                                                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            val p = t.person
                                                            val name = listOfNotNull(
                                                                p?.prefixTitle?.takeIf { it.isNotBlank() },
                                                                p?.firstName?.takeIf { it.isNotBlank() },
                                                                p?.lastName?.takeIf { it.isNotBlank() }
                                                            ).joinToString(" ")
                                                            val suffix = p?.suffixTitle?.takeIf { it.isNotBlank() }
                                                            val displayName = if (suffix != null) "$name, $suffix" else name
                                                            val avatarName = if (displayName.isBlank()) (p?.id ?: "?") else displayName
                                                            InitialsAvatar(name = avatarName, size = 38.dp, fontSize = 12.sp, imageUrl = p?.imageUrl)
                                                            Spacer(modifier = Modifier.width(12.dp))
                                                            Column {
                                                                Text(text = if (displayName.isBlank()) (p?.id ?: "(${AppStrings.current.profile.trainer})") else displayName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                                                if (t.disciplines.isNotEmpty()) {
                                                                    Text(
                                                                        text = t.disciplines.joinToString(" · ") { com.tkolymp.shared.event.disciplineLabel(it) },
                                                                        style = MaterialTheme.typography.bodySmall,
                                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                    )
                                                                }
                                                            }
                                                        }
                                                        val priceStr = formatPrice(t.guestPrice45Min?.amount, t.guestPrice45Min?.currency)
                                                        if (priceStr != null) {
                                                            Text(text = priceStr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        item(key = "no_trainers") { EmptyState(title = AppStrings.current.people.noTrainers, icon = Icons.Outlined.PersonOff) }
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
}

@Composable
private fun TrainerHeatmapTab(
    trainers: List<Trainer>,
    counts: Map<String, IntArray>
) {
    val dayLabels = AppStrings.current.calendarView.weekDayAbbreviations
    val maxCount = remember(counts) {
        counts.values.flatMap { it.toList() }.maxOrNull()?.coerceAtLeast(1) ?: 1
    }
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surfaceVariant

    if (trainers.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                AppStrings.current.people.heatmapNoData,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(start = Spacing.default, end = Spacing.default, top = 14.dp, bottom = 14.dp),
        shape = RoundedCornerShape(16.dp),
        colors = surfaceCardColors(),
        border = cardLineBorder()
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                AppStrings.current.people.heatmapPeriod,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp)) {
                Spacer(Modifier.weight(NAME_WEIGHT))
                dayLabels.forEach { label ->
                    Text(
                        label,
                        Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            trainers.forEachIndexed { index, trainer ->
                val fullName = listOfNotNull(
                    trainer.person?.firstName?.trim(),
                    trainer.person?.lastName?.trim()
                ).joinToString(" ")
                val dayArray = counts.keys
                    .firstOrNull { it.equals(fullName, ignoreCase = true) }
                    ?.let { counts[it] } ?: IntArray(7)
                val shortName = trainer.person?.let { p ->
                    val f = p.firstName?.trim()?.firstOrNull()?.let { c -> "$c." } ?: ""
                    val l = p.lastName?.trim() ?: ""
                    "$f $l".trim()
                } ?: "(${AppStrings.current.profile.trainer})"

                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(shortName, Modifier.weight(NAME_WEIGHT), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    for (d in 0..6) {
                        val cnt = dayArray[d]
                        val intensity = if (cnt == 0) 0f else 0.15f + (cnt.toFloat() / maxCount) * 0.85f
                        val bg = if (cnt == 0) surface else BrandLightPrimary.copy(alpha = intensity)
                        Box(
                            Modifier.weight(1f).padding(2.dp).height(26.dp).clip(RoundedCornerShape(6.dp)).background(bg),
                            contentAlignment = Alignment.Center
                        ) {
                            if (cnt > 0) {
                                Text(cnt.toString(), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = if (intensity > 0.6f) Color.White else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
            Row(Modifier.padding(top = Spacing.medium), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(surface, BrandLightPrimary.copy(alpha = 0.3f), BrandLightPrimary.copy(alpha = 0.6f), BrandLightPrimary).forEach {
                    Box(Modifier.size(width = 14.dp, height = 10.dp).background(it, RoundedCornerShape(3.dp)))
                }
            }
        }
    }
    }
}
