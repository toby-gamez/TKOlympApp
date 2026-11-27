package com.tkolymp.tkolympapp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.tkolymp.tkolympapp.components.AppleActivityIndicator
import com.tkolymp.tkolympapp.ui.theme.isAppleStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeToReload(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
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
            if (isAppleStyle) {
                // UIRefreshControl: a bare activity indicator that fades in as you pull, no disc.
                val shown = if (isRefreshing) 1f else state.distanceFraction.coerceIn(0f, 1f)
                if (shown > 0f) {
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 16.dp)
                            .graphicsLayer { alpha = shown }
                    ) { AppleActivityIndicator(Modifier.size(24.dp)) }
                }
            } else {
                PullToRefreshDefaults.Indicator(
                    state = state,
                    isRefreshing = isRefreshing,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        }
    ) {
        content()
    }
}
