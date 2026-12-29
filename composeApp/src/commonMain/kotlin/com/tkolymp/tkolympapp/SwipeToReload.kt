package com.tkolymp.tkolympapp

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.tkolymp.tkolympapp.ui.theme.isAppleStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeToReload(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * iOS: colour of the gap revealed above the content while pulling. Screens whose content starts with a
     * coloured header (e.g. the red event hero) pass that colour so the header seems to stretch, as in native apps.
     */
    revealColor: Color = Color.Unspecified,
    /** iOS: spinner colour; defaults to the system grey, pass e.g. white over a coloured [revealColor]. */
    indicatorColor: Color = Color.Unspecified,
    content: @Composable () -> Unit
) {
    if (isAppleStyle) {
        AppleRefreshContainer(isRefreshing, onRefresh, modifier, revealColor, indicatorColor, content)
        return
    }
    val state = rememberPullToRefreshState()
    // Always fill available size so the pull-to-refresh indicator is centered against a
    // stable width, even when `content` is momentarily empty (e.g. before data loads) —
    // otherwise the Box shrinks to zero width and the indicator renders at the left edge
    // before jumping to center once real content lays out.
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize(),
        state = state,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = state,
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    ) {
        content()
    }
}

/** Distance the content has to be pulled to trigger, and where it rests while refreshing (UIRefreshControl ≈ 60pt). */
private val AppleRefreshThreshold = 64.dp

/** Spokes of the UIKit activity indicator. */
private const val SPOKES = 8

/**
 * iOS pull-to-refresh, UIRefreshControl-style:
 * - the content itself slides down with the finger, revealing the spinner in the gap above it (nothing floats over the content);
 * - while pulling, the spinner's spokes appear one by one; a light haptic tick when the threshold is crossed;
 * - on release past the threshold the content rests [AppleRefreshThreshold] down while the spinner spins,
 *   then slides back up when loading ends;
 * - only a user's pull shows it: a screen's own initial/background load (`isRefreshing` without a pull)
 *   leaves the content in place, like UIKit, where the refresh control appears only for a pull.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppleRefreshContainer(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier,
    revealColor: Color,
    indicatorColor: Color,
    content: @Composable () -> Unit,
) {
    val state = rememberPullToRefreshState()
    val haptics = LocalHapticFeedback.current
    val latestRefreshing by rememberUpdatedState(isRefreshing)
    // True from the user's release until the load it started has finished.
    var userRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(userRefreshing) {
        if (!userRefreshing) return@LaunchedEffect
        val started = kotlin.time.TimeSource.Monotonic.markNow()
        // The view model may flip isLoading a frame later, or (served from cache) not at all.
        withTimeoutOrNull(400) { snapshotFlow { latestRefreshing }.first { it } }
        snapshotFlow { latestRefreshing }.first { !it }
        // Keep the spinner up for a beat, as UIKit does, so a cache hit doesn't just flash.
        val shownMs = started.elapsedNow().inWholeMilliseconds
        if (shownMs < 700) delay(700 - shownMs)
        userRefreshing = false
    }

    // Haptic tick once per pull, when the threshold is crossed.
    LaunchedEffect(state) {
        var armed = true
        snapshotFlow { state.distanceFraction }.collect { f ->
            if (armed && f >= 1f && !userRefreshing) {
                haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                armed = false
            } else if (f <= 0.05f) {
                armed = true
            }
        }
    }

    val thresholdPx = with(LocalDensity.current) { AppleRefreshThreshold.toPx() }
    PullToRefreshBox(
        isRefreshing = userRefreshing,
        onRefresh = {
            userRefreshing = true
            onRefresh()
        },
        modifier = modifier.fillMaxSize().clipToBounds().drawBehind {
            // Drawn here, not as the indicator's background: this reads the pull while drawing, like the content's
            // translation below, so the two move in the same frame. The indicator is resized by recomposition, which
            // can come frames later and left the page surface showing in the gap.
            val gap = state.distanceFraction.coerceAtLeast(0f) * thresholdPx
            if (revealColor != Color.Unspecified && gap > 0f) drawRect(revealColor, size = Size(size.width, gap))
        },
        state = state,
        threshold = AppleRefreshThreshold,
        indicator = {
            AppleRefreshIndicator(
                state = state,
                refreshing = userRefreshing,
                indicatorColor = indicatorColor,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    ) {
        // The content follows the pull (and rests at the threshold while refreshing).
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = state.distanceFraction.coerceAtLeast(0f) * thresholdPx }) {
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppleRefreshIndicator(
    state: PullToRefreshState,
    refreshing: Boolean,
    indicatorColor: Color,
    modifier: Modifier,
) {
    val fraction = state.distanceFraction.coerceAtLeast(0f)
    if (fraction <= 0f && !refreshing) return
    // Spinner sits centred in the revealed gap (which is fraction × threshold tall).
    Box(
        modifier
            .fillMaxWidth()
            .height(AppleRefreshThreshold * fraction),
        contentAlignment = Alignment.Center
    ) {
        AppleProgressSpinner(
            // Spokes appear from 20% to 100% of the pull, all visible once spinning.
            progress = if (refreshing) 1f else ((fraction - 0.2f) / 0.8f).coerceIn(0f, 1f),
            spinning = refreshing,
            color = if (indicatorColor != Color.Unspecified) indicatorColor else MaterialTheme.colorScheme.onSurfaceVariant,
            // Grows a little with the pull, then shrinks away as the content slides back up after a refresh.
            modifier = Modifier
                .size(26.dp)
                .graphicsLayer {
                    val s = fraction.coerceIn(0.4f, 1f)
                    scaleX = s; scaleY = s
                    alpha = fraction.coerceIn(0f, 1f)
                }
        )
    }
}

/**
 * UIActivityIndicatorView (medium) drawn in Compose: [SPOKES] rounded spokes. [progress] reveals them one by one
 * clockwise from 12 o'clock (the UIRefreshControl pull); [spinning] runs the stepped fade rotation.
 */
@Composable
private fun AppleProgressSpinner(progress: Float, spinning: Boolean, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    val step = if (spinning) {
        val transition = rememberInfiniteTransition(label = "refresh-spinner")
        val t by transition.animateFloat(
            initialValue = 0f,
            targetValue = SPOKES.toFloat(),
            animationSpec = infiniteRepeatable(tween(durationMillis = 800, easing = LinearEasing), RepeatMode.Restart),
            label = "refresh-spinner-step"
        )
        t.toInt()
    } else 0
    val visible = (progress * SPOKES).toInt().let { if (progress > 0f && it == 0) 1 else it }
    Canvas(modifier) {
        val stroke = size.minDimension * 0.095f
        val outer = size.minDimension / 2f
        val inner = outer * 0.48f
        for (i in 0 until SPOKES) {
            if (!spinning && i >= visible) continue
            val alpha = if (spinning) {
                // Head spoke opaque, trailing ones fading out (UIKit's look).
                val age = (step - i + SPOKES) % SPOKES
                1f - age * (0.75f / (SPOKES - 1))
            } else 0.8f
            rotate(degrees = i * (360f / SPOKES), pivot = center) {
                drawLine(
                    color = color.copy(alpha = color.alpha * alpha),
                    start = Offset(center.x, center.y - inner),
                    end = Offset(center.x, center.y - outer + stroke / 2f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}
