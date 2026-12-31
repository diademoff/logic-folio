package com.logicfolio.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.logicfolio.app.theme.LocalReducedMotion
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.isActive

/**
 * Zero-recomposition static warm paper ambient backdrop cached in `drawWithCache`.
 * Gives the Gallery depth without wasting 120 Hz battery cycles.
 */
@Composable
fun StaticPaperBackdrop(modifier: Modifier = Modifier) {
    val bg = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    androidx.compose.foundation.layout.Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val c1 = Offset(size.width * 0.16f, size.height * 0.12f)
                val c2 = Offset(size.width * 0.88f, size.height * 0.82f)
                val b1 = Brush.radialGradient(listOf(primary.copy(alpha = 0.08f), Color.Transparent), c1, size.width * 0.72f)
                val b2 = Brush.radialGradient(listOf(secondary.copy(alpha = 0.07f), Color.Transparent), c2, size.width * 0.70f)
                onDrawBehind {
                    drawRect(bg)
                    drawCircle(brush = b1, radius = size.width * 0.72f, center = c1)
                    drawCircle(brush = b2, radius = size.width * 0.70f, center = c2)
                }
            },
    )
}

private data class ConfettiPiece(
    val startX: Float,
    val vxDp: Float,
    val vyDp: Float,
    val sizeDp: Float,
    val spinSpeed: Float,
    val phase: Float,
    val colorSlot: Int,
)

/**
 * 120 FPS density-independent (dp/s) geometric paper confetti overlay fired on victory.
 * Reads animation clock strictly inside `Canvas` draw phase (0 recompositions per frame).
 */
@Composable
fun VictoryConfettiOverlay(
    triggerKey: Int,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    if (reducedMotion || triggerKey <= 0) return

    val c0 = MaterialTheme.colorScheme.primary
    val c1 = MaterialTheme.colorScheme.secondary
    val c2 = MaterialTheme.colorScheme.tertiary
    val c3 = MaterialTheme.colorScheme.primaryContainer
    val c4 = MaterialTheme.colorScheme.secondaryContainer
    val colors = remember(c0, c1, c2, c3, c4) { arrayOf(c0, c1, c2, c3, c4) }

    val pieces = remember(triggerKey) {
        List(44) { i ->
            val f = (i * 0.61803398f) % 1f
            val f2 = ((i * 17 + 7) % 31) / 31f
            ConfettiPiece(
                startX = 0.08f + f * 0.84f,
                vxDp = (f2 - 0.5f) * 180f,
                vyDp = -280f - (i % 7) * 55f,
                sizeDp = 7f + (i % 4) * 2.5f,
                spinSpeed = (if (i % 2 == 0) 1f else -1f) * (160f + (i % 5) * 65f),
                phase = i * 0.7f,
                colorSlot = i % 5,
            )
        }
    }

    val elapsedState = remember(triggerKey) { mutableLongStateOf(0L) }
    val active = remember(triggerKey) { mutableStateOf(true) }
    LaunchedEffect(triggerKey) {
        var firstNs = -1L
        while (isActive) {
            withFrameNanos { ns ->
                if (firstNs < 0L) firstNs = ns
                elapsedState.longValue = (ns - firstNs) / 1_000_000L
            }
            if (elapsedState.longValue > 2700L) break
        }
        active.value = false
    }

    if (!active.value) return
    Canvas(modifier = modifier.fillMaxSize().playMotionRate(true)) {
        val elapsedMs = elapsedState.longValue
        if (elapsedMs > 2700L) return@Canvas
        val t = elapsedMs / 1000f
        val gravityPx = 760.dp.toPx()
        val swayPx = 16.dp.toPx()
        val fade = ((2.7f - t) / 0.7f).coerceIn(0f, 1f)
        for (p in pieces) {
            val px = size.width * p.startX + p.vxDp.dp.toPx() * t + sin(t * 5f + p.phase) * swayPx
            val py = size.height * 0.28f + p.vyDp.dp.toPx() * t + 0.5f * gravityPx * t * t
            if (py > size.height + 40f) continue
            val s = p.sizeDp.dp.toPx()
            val flip = (0.35f + 0.65f * abs(cos(t * 4.5f + p.phase)))
            rotate(degrees = t * p.spinSpeed, pivot = Offset(px, py)) {
                drawRoundRect(
                    color = colors[p.colorSlot].copy(alpha = fade * 0.92f),
                    topLeft = Offset(px - s * 0.65f, py - s * 0.4f * flip),
                    size = Size(s * 1.3f, s * 0.8f * flip),
                    cornerRadius = CornerRadius(s * 0.2f, s * 0.2f),
                )
            }
        }
    }
}
