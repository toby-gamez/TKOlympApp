package com.tkolymp.tkolympapp.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.Modifier

/**
 * Loads [url] and fills its bounds (crop), or with [keepAspectRatio] sizes itself to the picture's ratio within the max bounds of [modifier]. [fallback] is drawn while loading, on failure
 * and when [url] is null, so callers always get a sensible picture.
 */
@Composable
expect fun RemoteImage(
    url: String?,
    modifier: Modifier = Modifier,
    keepAspectRatio: Boolean = false,
    fadeIn: Boolean = false,
    fallback: @Composable () -> Unit,
)

/** Modifier for a loaded picture: with [enabled] it goes from transparent to opaque when it first appears. */
@Composable
internal fun fadeInModifier(enabled: Boolean): Modifier {
    if (!enabled) return Modifier
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) { alpha.animateTo(1f, tween(durationMillis = 400)) }
    return Modifier.graphicsLayer { this.alpha = alpha.value }
}

