package com.logicfolio.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.IndicationNodeFactory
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
import androidx.compose.ui.node.invalidateDraw
import com.logicfolio.app.theme.LocalReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Optional test-only recomposition probe (`null` in production -> zero runtime overhead).
 */
internal val LocalRecomposeProbe = staticCompositionLocalOf<((String) -> Unit)?> { null }

/**
 * App-wide physical press indication replacing stock Material grey ripple.
 *
 * Compresses the pressed surface to `0.96f` using a crisp spring (`0.55 / 1500`) with a 60 ms
 * minimum compression hold so even rapid taps register physically, zero recompositions per press,
 * zero grey ripple tint over the surface, and zero idle frame churn at rest.
 */
object PressScale : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        PressScaleNode(interactionSource)

    override fun equals(other: Any?): Boolean = other === this

    override fun hashCode(): Int = 0x50524553
}

private val PressScaleSpring = spring<Float>(
    dampingRatio = 0.55f,
    stiffness = 1500f,
    visibilityThreshold = 0.001f,
)

private class PressScaleNode(
    private val interactionSource: InteractionSource,
) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {

    private val scaleAnim = Animatable(1f)

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collectLatest { interaction ->
                if (currentValueOf(LocalReducedMotion)) {
                    if (scaleAnim.value != 1f) {
                        scaleAnim.animateTo(1f, androidx.compose.animation.core.snap())
                        invalidateDraw()
                    }
                    return@collectLatest
                }
                when (interaction) {
                    is PressInteraction.Press -> {
                        scaleAnim.animateTo(0.96f, PressScaleSpring) { invalidateDraw() }
                    }
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        delay(60L)
                        scaleAnim.animateTo(1f, PressScaleSpring) { invalidateDraw() }
                    }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val s = scaleAnim.value
        if (s != 1f) {
            scale(scale = s) {
                this@draw.drawContent()
            }
        } else {
            drawContent()
        }
    }
}
