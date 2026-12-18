package com.tkolymp.tkolympapp.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import com.tkolymp.tkolympapp.util.Motion
import kotlinx.coroutines.launch

/** Whether the system asks for reduced motion; provided by AppTheme so modifier nodes can read it. */
val LocalReduceMotion = staticCompositionLocalOf { false }

/** Colour of the press tint drawn over [pressClickable] surfaces (the theme's onSurface). */
val LocalPressTint = staticCompositionLocalOf { Color.Black }

/**
 * The press feedback of [pressClickable]: a slight shrink plus a tint clipped to [shape].
 *
 * As an indication node it costs nothing until a press happens: no composition, no animation state per card,
 * and the scale is applied while drawing, so a press only redraws. The earlier `composed {}` version kept two
 * animated states alive in every card of every list.
 */
internal class PressIndication(private val pressedScale: Float, private val shape: Shape) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        PressIndicationNode(interactionSource, pressedScale, shape)

    override fun equals(other: Any?): Boolean =
        other is PressIndication && other.pressedScale == pressedScale && other.shape == shape

    override fun hashCode(): Int = 31 * pressedScale.hashCode() + shape.hashCode()
}

private class PressIndicationNode(
    private val interactionSource: InteractionSource,
    private val pressedScale: Float,
    private val shape: Shape,
) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private val scale = Animatable(1f)
    private val tint = Animatable(0f)

    override fun onAttach() {
        coroutineScope.launch {
            var pressed = 0
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> pressed++
                    is PressInteraction.Release, is PressInteraction.Cancel -> pressed = (pressed - 1).coerceAtLeast(0)
                    else -> return@collect
                }
                val down = pressed > 0
                val reduceMotion = currentValueOf(LocalReduceMotion)
                launch { scale.animateTo(if (down && !reduceMotion) pressedScale else 1f, Motion.pressSpring()) }
                launch { tint.animateTo(if (down) 1f else 0f, spring()) }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val s = scale.value
        val t = tint.value
        if (s == 1f && t <= 0f) {
            drawContent()
            return
        }
        scale(s) {
            this@draw.drawContent()
            if (t > 0f) {
                drawOutline(shape.createOutline(size, layoutDirection, this), currentValueOf(LocalPressTint).copy(alpha = 0.10f * t))
            }
        }
    }
}
