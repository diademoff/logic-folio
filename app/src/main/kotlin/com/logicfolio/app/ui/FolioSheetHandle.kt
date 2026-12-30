package com.logicfolio.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

/**
 * Interactive grabber row for [FolioSheet] with a 5-stop smooth top-fade gradient and a single
 * cached [Path] that bends smoothly from a horizontal pill (`104 dp`) into a downward chevron
 * (`42 dp`) as [bend] progresses from `0f` to `1f`. Zero draw-phase allocations.
 */
@Composable
internal fun FolioSheetHandleRow(
    bend: () -> Float,
    surfaceColor: Color,
    grabberColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .drawWithCache {
                val fade = Brush.verticalGradient(
                    0.00f to surfaceColor.copy(alpha = 0.94f),
                    0.30f to surfaceColor.copy(alpha = 0.80f),
                    0.55f to surfaceColor.copy(alpha = 0.50f),
                    0.80f to surfaceColor.copy(alpha = 0.18f),
                    1.00f to Color.Transparent,
                )
                onDrawBehind { drawRect(fade) }
            },
        contentAlignment = Alignment.Center,
    ) {
        Spacer(
            modifier = Modifier
                .size(104.dp, 16.dp)
                .drawWithCache {
                    val path = Path()
                    val strokePx = 4.5.dp.toPx()
                    val stroke = Stroke(strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val barHalf = (104.dp.toPx() - strokePx) / 2f
                    val arrowHalf = (42.dp.toPx() - strokePx) / 2f
                    val depthPx = 9.dp.toPx()
                    onDrawBehind {
                        val b = bend().coerceIn(0f, 1f)
                        val half = lerp(barHalf, arrowHalf, b)
                        val depth = depthPx * b
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        path.reset()
                        path.moveTo(cx - half, cy - depth / 2f)
                        path.lineTo(cx, cy + depth / 2f)
                        path.lineTo(cx + half, cy - depth / 2f)
                        drawPath(path = path, color = grabberColor, style = stroke)
                    }
                },
        )
    }
}
