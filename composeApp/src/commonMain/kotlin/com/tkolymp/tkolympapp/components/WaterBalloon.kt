package com.tkolymp.tkolympapp.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tkolymp.tkolympapp.util.Motion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Motion of a selection pill that behaves like a water balloon: it sets off slowly, stretches as it speeds up,
 * squashes against the edge it arrives at and wobbles to rest. Positions are item indices.
 */
internal class WaterBalloon(initial: Int) {
    val position = Animatable(initial.toFloat())

    /** > 0 is short and tall, < 0 long and thin. */
    val squash = Animatable(0f)

    /** Direction of travel; the leading edge stays put while the trailing one deforms. */
    var forward by mutableStateOf(true)
        private set

    suspend fun moveTo(index: Int) {
        val target = index.toFloat()
        if (position.value == target) return
        forward = target > position.value
        val slide = tween<Float>(Motion.SlideMs, easing = CubicBezierEasing(0.5f, 0f, 0.7f, 0.85f))
        coroutineScope {
            launch { squash.animateTo(-0.5f, slide) }
            position.animateTo(target, slide)
        }
        squash.animateTo(1f, tween(Motion.ImpactMs, easing = LinearOutSlowInEasing))
        squash.animateTo(0f, spring(dampingRatio = 0.25f, stiffness = Spring.StiffnessLow))
    }
}
