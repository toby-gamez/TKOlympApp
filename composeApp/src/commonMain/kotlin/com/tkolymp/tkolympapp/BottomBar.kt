package com.tkolymp.tkolympapp

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import com.tkolymp.tkolympapp.components.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tkolymp.tkolympapp.components.InitialsAvatar
import com.tkolymp.tkolympapp.components.WaterBalloon
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import com.tkolymp.shared.language.AppStrings
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlin.math.floor

@Composable
private fun AnimatedNavIcon(selected: Boolean, icon: ImageVector, modifier: Modifier = Modifier) {
    val scale = remember { Animatable(if (selected) 1.2f else 1f) }

    LaunchedEffect(selected) {
        if (selected) {
            scale.animateTo(1.5f, animationSpec = tween(durationMillis = 150))
            scale.animateTo(
                targetValue = 1.2f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        } else {
            scale.animateTo(1f, animationSpec = tween(durationMillis = 200))
        }
    }

    Icon(icon, contentDescription = null, modifier = modifier.scale(scale.value))
}

@Composable
fun AppBottomBar(
    current: String,
    onSelect: (String) -> Unit,
    boardHasUnread: Boolean = false,
    profileName: String? = null,
    profileImageUrl: String? = null,
    modifier: Modifier = Modifier
) {
    // The built-in indicator only expands in place, so it is hidden and one pill is drawn that slides between items.
    val itemColors = NavigationBarItemDefaults.colors(
        indicatorColor = Color.Transparent,
        selectedIconColor = MaterialTheme.colorScheme.primary,
        selectedTextColor = MaterialTheme.colorScheme.onSurface,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    )
    val selectedIndex = listOf("overview", "calendar", "board", "events", "other").indexOf(current)
    // Icon centres and the bar's own origin, both in root coordinates; read only while drawing.
    val iconCenters = remember { mutableStateMapOf<Int, Offset>() }
    var barOrigin by remember { mutableStateOf(Offset.Zero) }
    // Animates the item index, not pixels, so the pill never slides in on first layout.
    val balloon = remember { WaterBalloon(selectedIndex.coerceAtLeast(0)) }
    LaunchedEffect(selectedIndex) {
        if (selectedIndex < 0) return@LaunchedEffect
        // The tap also composes the new screen, one long frame. Starting after it keeps the slide from being skipped.
        withFrameNanos { }
        withFrameNanos { }
        balloon.moveTo(selectedIndex)
    }
    val background = MaterialTheme.colorScheme.background
    val pillColor = MaterialTheme.colorScheme.tertiaryContainer
    fun iconSlot(index: Int) = Modifier.onGloballyPositioned {
        iconCenters[index] = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f)
    }

    Box(
        modifier
            .onGloballyPositioned { barOrigin = it.positionInRoot() }
            .drawBehind {
                drawRect(background)
                if (selectedIndex < 0) return@drawBehind
                // The spring may overshoot, so the fraction is allowed to leave 0..1.
                val from = floor(balloon.position.value).toInt().coerceIn(0, 3)
                val start = iconCenters[from] ?: return@drawBehind
                val end = iconCenters[from + 1] ?: return@drawBehind
                val center = lerp(start, end, balloon.position.value - from) - barOrigin
                // A small pill shows movement far more than the segmented toggle's, so it deforms less.
                val squeezed = 56.dp.toPx() * 0.04f * balloon.squash.value
                val pill = Size(56.dp.toPx() - squeezed, 32.dp.toPx() + 1.dp.toPx() * balloon.squash.value)
                val shift = if (balloon.forward) squeezed / 2 else -squeezed / 2
                drawRoundRect(pillColor, center + Offset(shift - pill.width / 2, -pill.height / 2), pill, CornerRadius(pill.height / 2))
            }
    ) {
        NavigationBar(containerColor = Color.Transparent) {
            val calendarSelected = current == "calendar"

            NavigationBarItem(
                colors = itemColors,
                selected = current == "overview",
                onClick = { onSelect("overview") },
                icon = { AnimatedNavIcon(selected = current == "overview", icon = Icons.Default.Home, modifier = iconSlot(0)) },
                label = { Text(AppStrings.current.navigation.overview) }
            )
            NavigationBarItem(
                colors = itemColors,
                selected = calendarSelected,
                onClick = { onSelect("calendar") },
                icon = { AnimatedNavIcon(selected = calendarSelected, icon = Icons.Default.CalendarMonth, modifier = iconSlot(1)) },
                label = { Text(AppStrings.current.navigation.calendar) }
            )
            NavigationBarItem(
                colors = itemColors,
                selected = current == "board",
                onClick = { onSelect("board") },
                icon = {
                    val boardScale = remember { Animatable(if (current == "board") 1.2f else 1f) }
                    LaunchedEffect(current == "board") {
                        if (current == "board") {
                            boardScale.animateTo(1.5f, animationSpec = tween(durationMillis = 150))
                            boardScale.animateTo(
                                targetValue = 1.2f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                            )
                        } else {
                            boardScale.animateTo(1f, animationSpec = tween(durationMillis = 200))
                        }
                    }
                    BadgedBox(badge = { if (boardHasUnread) Badge() }, modifier = iconSlot(2)) {
                        Icon(Icons.Default.Dashboard, contentDescription = null, modifier = Modifier.scale(boardScale.value))
                    }
                },
                label = { Text(AppStrings.current.navigation.board) }
            )
            NavigationBarItem(
                colors = itemColors,
                selected = current == "events",
                onClick = { onSelect("events") },
                icon = { AnimatedNavIcon(selected = current == "events", icon = Icons.Default.Event, modifier = iconSlot(3)) },
                label = { Text(AppStrings.current.navigation.events) }
            )
            NavigationBarItem(
                colors = itemColors,
                selected = current == "other",
                onClick = { onSelect("other") },
                icon = {
                    if (profileImageUrl != null && profileName != null) {
                        InitialsAvatar(
                            name = profileName,
                            size = 30.dp,
                            fontSize = 11.sp,
                            imageUrl = profileImageUrl,
                            borderColor = if (current == "other") MaterialTheme.colorScheme.primary else null,
                            borderWidth = 2.dp,
                            modifier = iconSlot(4)
                        )
                    } else {
                        AnimatedNavIcon(selected = current == "other", icon = Icons.Default.AccountCircle, modifier = iconSlot(4))
                    }
                },
                label = { Text(AppStrings.current.navigation.profile) }
            )
        }
    }
}

/**
 * The app's bottom navigation. Android renders the Material [AppBottomBar]; iOS renders a stock
 * `UITabBar` (Liquid Glass on iOS 26+). Same contract as [AppBottomBar].
 */
@Composable
expect fun PlatformBottomBar(
    current: String,
    onSelect: (String) -> Unit,
    boardHasUnread: Boolean = false,
    profileName: String? = null,
    profileImageUrl: String? = null,
    modifier: Modifier = Modifier
)
