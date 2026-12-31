package com.logicfolio.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import com.logicfolio.app.theme.LocalReducedMotion
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Optional test-only recomposition probe. */
internal val LocalRecomposeProbe = staticCompositionLocalOf<((String) -> Unit)?> { null }

/** A fixed edge displacement keeps the same material weight from icons to full-width cards. */
object PressScale : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        PressScaleNode(interactionSource)

    override fun equals(other: Any?): Boolean = other === this

    override fun hashCode(): Int = 0x50524553
}

internal fun pressScale(longSidePx: Float, density: Float): Float =
    1f - (7.5f * density / longSidePx.coerceAtLeast(1f)).coerceAtMost(0.125f)

/** Only the first press and the last matching release or cancellation change the target. */
internal class ActivePresses {
    private val contacts = mutableSetOf<PressInteraction.Press>()

    fun changed(event: Interaction): Boolean {
        val wasEmpty = contacts.isEmpty()
        when (event) {
            is PressInteraction.Press -> contacts.add(event)
            is PressInteraction.Release -> contacts.remove(event.press)
            is PressInteraction.Cancel -> contacts.remove(event.press)
        }
        return wasEmpty != contacts.isEmpty()
    }
}

private val pressIn = spring<Float>(dampingRatio = 1f, stiffness = 1600f)
private val pressOut = spring<Float>(dampingRatio = 0.46f, stiffness = 600f)
private val quickTap = tween<Float>(durationMillis = 70)

private class PressScaleNode(
    private val interactionSource: InteractionSource,
) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private var depth = Animatable(0f)

    override fun onAttach() {
        coroutineScope.launch {
            val contacts = ActivePresses()
            var motion: Job? = null
            interactionSource.interactions.collect { event ->
                if (!contacts.changed(event)) return@collect
                motion?.cancel()
                motion = launch {
                    when {
                        currentValueOf(LocalReducedMotion) -> {
                            if (depth.value != 0f) depth.animateTo(0f, snap())
                        }
                        event is PressInteraction.Press -> depth.animateTo(1f, pressIn, initialVelocity = 0f)
                        event is PressInteraction.Release -> {
                            if (depth.value < 0.95f) depth.animateTo(1f, quickTap)
                            depth.animateTo(0f, pressOut, initialVelocity = 0f)
                        }
                        else -> depth.animateTo(0f, pressIn, initialVelocity = 0f)
                    }
                }
            }
        }
    }

    override fun onDetach() {
        if (depth.value != 0f) depth = Animatable(0f)
    }

    override fun ContentDrawScope.draw() {
        val fraction = depth.value
        if (fraction == 0f || currentValueOf(LocalReducedMotion)) {
            drawContent()
        } else {
            val factor = pressScale(size.maxDimension, density)
            scale(scale = 1f - (1f - factor) * fraction) {
                this@draw.drawContent()
            }
        }
    }
}
