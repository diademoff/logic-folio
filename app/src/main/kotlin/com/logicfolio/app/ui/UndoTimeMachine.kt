package com.logicfolio.app.ui

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.logicfolio.app.R
import com.logicfolio.app.theme.FolioShapes
import kotlin.math.roundToInt

/**
 * Interactive Undo "Time Machine" scrubber: drag horizontally to smoothly rewind or replay the
 * entire move history of the active puzzle with live vector redraw and per-step haptic ticks.
 */
@Composable
internal fun UndoTimeMachineBar(
    historyPos: Int,
    historyCount: Int,
    onSeek: (Int) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val maxPos = historyCount.coerceAtLeast(1)
    val clampedPos = historyPos.coerceIn(1, maxPos)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val thumbPadPx = with(LocalDensity.current) { 11.dp.toPx() }
    val onSeekState = rememberUpdatedState(onSeek)
    var trackW by remember { mutableFloatStateOf(1f) }

    fun posForX(x: Float): Int {
        val usable = (trackW - thumbPadPx * 2f).coerceAtLeast(1f)
        val raw = ((x - thumbPadPx) / usable).coerceIn(0f, 1f)
        val frac = if (isRtl) 1f - raw else raw
        return (1 + (frac * (maxPos - 1)).roundToInt()).coerceIn(1, maxPos)
    }

    val primary = MaterialTheme.colorScheme.primary
    val trackBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant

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
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${clampedPos - 1} / ${maxPos - 1}",
                    style = MaterialTheme.typography.labelLarge,
                    color = primary,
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
                        contentDescription = "$scrubberLabel: ${clampedPos - 1} / ${maxPos - 1}"
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            current = (clampedPos - 1).toFloat(),
                            range = 0f..(maxPos - 1).coerceAtLeast(1).toFloat(),
                            steps = (maxPos - 2).coerceAtLeast(0),
                        )
                        setProgress { value ->
                            val next = (1 + value.roundToInt()).coerceIn(1, maxPos)
                            if (next == clampedPos) {
                                false
                            } else {
                                onSeekState.value(next)
                                true
                            }
                        }
                    }
                    .onSizeChanged { trackW = it.width.toFloat().coerceAtLeast(1f) }
                    .pointerInput(maxPos, isRtl, thumbPadPx) {
                        detectTapGestures { offset -> onSeekState.value(posForX(offset.x)) }
                    }
                    .pointerInput(maxPos, isRtl, thumbPadPx) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            onSeekState.value(posForX(change.position.x))
                        }
                    }
                    .drawWithCache {
                        val barH = 6.dp.toPx()
                        val thumbR = 11.dp.toPx()
                        val barCorner = CornerRadius(barH * 0.5f, barH * 0.5f)
                        onDrawBehind {
                            val cy = size.height * 0.5f
                            val pad = thumbR
                            val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                            val frac = if (maxPos > 1) (clampedPos - 1f) / (maxPos - 1f) else 0f
                            val visualFrac = if (layoutDirection == LayoutDirection.Rtl) 1f - frac else frac
                            val thumbX = pad + visualFrac * usable

                            drawRoundRect(
                                color = trackBg,
                                topLeft = Offset(pad, cy - barH * 0.5f),
                                size = Size(usable, barH),
                                cornerRadius = barCorner,
                            )
                            val fillLeft = if (layoutDirection == LayoutDirection.Rtl) thumbX else pad
                            val fillW = if (layoutDirection == LayoutDirection.Rtl) (pad + usable - thumbX) else (thumbX - pad)
                            if (fillW > 1f) {
                                drawRoundRect(
                                    color = primary,
                                    topLeft = Offset(fillLeft, cy - barH * 0.5f),
                                    size = Size(fillW, barH),
                                    cornerRadius = barCorner,
                                )
                            }
                            val ticks = minOf(maxPos, 24)
                            if (ticks > 1) {
                                for (i in 0 until ticks) {
                                    val tx = pad + (i.toFloat() / (ticks - 1)) * usable
                                    drawLine(
                                        color = tickColor.copy(alpha = 0.28f),
                                        start = Offset(tx, cy - 10.dp.toPx()),
                                        end = Offset(tx, cy - 6.dp.toPx()),
                                        strokeWidth = 1.5.dp.toPx(),
                                        cap = StrokeCap.Round,
                                    )
                                }
                            }
                            drawCircle(color = primary, radius = thumbR, center = Offset(thumbX, cy))
                            drawCircle(color = trackBg, radius = thumbR * 0.36f, center = Offset(thumbX, cy))
                        }
                    },
            )
        }
    }
}
