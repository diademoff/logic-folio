package com.logicfolio.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.logicfolio.app.R
import com.logicfolio.app.theme.FolioMotion
import com.logicfolio.app.theme.FolioShapes
import com.logicfolio.app.theme.LocalReducedMotion
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val thumbInset = 22.dp
private val elasticReach = 24.dp
private val gripSpring = spring<Float>(dampingRatio = 0.72f, stiffness = 520f)
private val recoilSpring = spring<Float>(dampingRatio = 0.45f, stiffness = 420f)

/** The cursor moves continuously. Only crossing a detent calls the session and plays a tick. */
private class ScrubMotion(private val scope: CoroutineScope, private val reduced: Boolean) {
    val grip = Animatable(0f)
    var over by mutableFloatStateOf(0f)
    var cursor by mutableFloatStateOf(Float.NaN)
    private var recoil: Job? = null

    fun grab() {
        recoil?.cancel()
        if (!reduced) scope.launch { grip.animateTo(1f, gripSpring) }
    }

    fun move(x: Float, width: Float, reach: Float) {
        val bounded = x.coerceIn(0f, width)
        cursor = bounded / width
        over = if (reduced) 0f else FolioMotion.rubberBand(x - bounded, reach)
    }

    fun release(target: Float) {
        if (reduced) {
            cursor = Float.NaN
            return
        }
        scope.launch { grip.animateTo(0f, gripSpring) }
        val from = cursor
        val excess = over
        if (!from.isFinite() || (from == target && excess == 0f)) {
            cursor = Float.NaN
            return
        }
        recoil = scope.launch {
            animate(1f, 0f, animationSpec = recoilSpring) { residual, _ ->
                cursor = (target + (from - target) * residual).coerceIn(0f, 1f)
                over = excess * residual
            }
            cursor = Float.NaN
            over = 0f
        }
    }
}

@Composable
internal fun UndoTimeMachineBar(
    historyPos: Int,
    historyCount: Int,
    onSeek: (Int) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val maxPos = historyCount.coerceAtLeast(1)
    val pos = historyPos.coerceIn(1, maxPos)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reduced = LocalReducedMotion.current
    val currentSeek by rememberUpdatedState(onSeek)
    val currentPos by rememberUpdatedState(pos)
    val scope = rememberCoroutineScope()
    val motion = remember(reduced) { ScrubMotion(scope, reduced) }
    val primary = MaterialTheme.colorScheme.primary
    val trackBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)

    fun visualFraction(position: Int): Float {
        val fraction = (position - 1f) / (maxPos - 1).coerceAtLeast(1)
        return if (rtl) 1f - fraction else fraction
    }

    Surface(
        shape = FolioShapes.md,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${pos - 1} / ${maxPos - 1}",
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 24.dp)
                        .clearAndSetSemantics {}
                        .graphicsLayer {
                            val p = motion.grip.value.coerceIn(0f, 1f)
                            transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0.5f)
                            translationY = -4.dp.toPx() * p
                            translationX = motion.over * 0.18f
                            scaleX = 1f + 0.10f * p
                            scaleY = scaleX
                            alpha = 0.84f + 0.16f * p
                        },
                )
                TextButton(onClick = onDone) {
                    Text(stringResource(R.string.btn_close), style = MaterialTheme.typography.labelLarge)
                }
            }
            val scrubberLabel = stringResource(R.string.cd_undo)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .semantics {
                        contentDescription = "$scrubberLabel: ${pos - 1} / ${maxPos - 1}"
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            current = (pos - 1).toFloat(),
                            range = 0f..(maxPos - 1).coerceAtLeast(1).toFloat(),
                            steps = (maxPos - 2).coerceAtLeast(0),
                        )
                        setProgress { value ->
                            if (!value.isFinite()) return@setProgress false
                            val next = 1 + value.coerceIn(0f, maxPos - 1f).roundToInt()
                            if (next != pos) currentSeek(next)
                            next != pos
                        }
                    }
                    .pointerInput(maxPos, rtl, motion) {
                        val inset = thumbInset.toPx()
                        val reach = elasticReach.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val usable = (size.width - 2f * inset).coerceAtLeast(1f)
                            var last = currentPos
                            var dragging = false
                            motion.grab()
                            try {
                                while (true) {
                                    val change = awaitPointerEvent().changes.singleOrNull() ?: break
                                    if (change.id != down.id || change.isConsumed) break
                                    if (!dragging && change.pressed) {
                                        val delta = change.position - down.position
                                        if (delta.getDistance() < viewConfiguration.touchSlop) continue
                                        if (abs(delta.y) > abs(delta.x)) break
                                        dragging = true
                                    }
                                    change.consume()
                                    motion.move(change.position.x - inset, usable, reach)
                                    val fraction = if (rtl) 1f - motion.cursor else motion.cursor
                                    val next = 1 + (fraction * (maxPos - 1)).roundToInt()
                                    if (last != next) {
                                        last = next
                                        currentSeek(next)
                                    }
                                    if (!change.pressed) break
                                }
                            } finally {
                                motion.release(visualFraction(last))
                            }
                        }
                    }
                    .drawWithCache {
                        val inset = thumbInset.toPx()
                        val usable = (size.width - 2f * inset).coerceAtLeast(1f)
                        val reach = elasticReach.toPx()
                        val bar = 6.dp.toPx()
                        val thumb = 11.dp.toPx()
                        val tickWidth = 1.5.dp.toPx()
                        val ticks = minOf(maxPos, 24)
                        val cy = size.height * 0.5f
                        onDrawBehind {
                            val extra = motion.over
                            val shrink = 1f - 0.18f * abs(extra) / reach
                            val height = bar * (1f + motion.grip.value) * shrink
                            val radius = CornerRadius(height * 0.5f)
                            val fraction = if (motion.cursor.isFinite()) motion.cursor else visualFraction(pos)
                            // Recoil may cross zero. Keep the opposite end anchored.
                            val left = inset + if (fraction == 0f) extra else 0f
                            val right = inset + usable + if (fraction == 1f) extra else 0f
                            val width = (right - left).coerceAtLeast(1f)
                            val thumbX = left + fraction * width
                            val top = cy - height * 0.5f
                            drawRoundRect(trackBg, Offset(left, top), Size(width, height), radius)
                            val fill = if (rtl) right - thumbX else thumbX - left
                            if (fill > 1f) {
                                drawRoundRect(primary, Offset(if (rtl) thumbX else left, top), Size(fill, height), radius)
                            }
                            if (ticks > 1) {
                                for (i in 0 until ticks) {
                                    val x = left + width * i / (ticks - 1)
                                    drawLine(
                                        color = tickColor,
                                        start = Offset(x, top - 7.dp.toPx()),
                                        end = Offset(x, top - 3.dp.toPx()),
                                        strokeWidth = tickWidth,
                                        cap = StrokeCap.Round,
                                    )
                                }
                            }
                            drawCircle(primary, thumb, Offset(thumbX, cy))
                            drawCircle(trackBg, thumb * 0.36f, Offset(thumbX, cy))
                        }
                    },
            )
        }
    }
}
