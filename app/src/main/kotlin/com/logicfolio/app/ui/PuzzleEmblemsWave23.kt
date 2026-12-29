package com.logicfolio.app.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal data class EmblemPalette(
    val ink: Color,
    val accent: Color,
    val secondary: Color,
    val tertiary: Color,
    val grid: Color,
)

/** Clean 2D Warm Paper & Ink geometric emblems (no outer frames) for Waves 2 & 3 (16 games). */
internal fun DrawScope.drawWave23Emblem(name: String, pal: EmblemPalette): Boolean {
    val w = size.width
    val h = size.height
    val s = Stroke(width = w * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val thin = Stroke(width = w * 0.048f, cap = StrokeCap.Round, join = StrokeJoin.Round)

    when (name) {
        "lightup" -> {
            // Sunburst bulb radiating 8 warm beams
            drawCircle(pal.secondary, w * 0.19f, Offset(w * 0.50f, h * 0.50f))
            for (i in 0..7) {
                val a = i * PI / 4.0
                val x1 = (w * 0.50f + cos(a) * w * 0.27f).toFloat()
                val y1 = (h * 0.50f + sin(a) * h * 0.27f).toFloat()
                val x2 = (w * 0.50f + cos(a) * w * 0.39f).toFloat()
                val y2 = (h * 0.50f + sin(a) * h * 0.39f).toFloat()
                drawLine(pal.accent, Offset(x1, y1), Offset(x2, y2), s.width * 0.85f, StrokeCap.Round)
            }
        }
        "pattern" -> {
            // Nonogram pixel staircase blocks
            val cell = w * 0.19f
            val x0 = w * 0.21f
            val y0 = h * 0.21f
            val filled = listOf(0 to 1, 1 to 0, 1 to 1, 1 to 2, 2 to 0, 2 to 2)
            for ((r, c) in filled) {
                val col = if (r == 1 && c == 1) pal.accent else pal.ink
                drawRoundRect(col, Offset(x0 + c * cell, y0 + r * cell), Size(cell * 0.84f, cell * 0.84f), CornerRadius(w * 0.04f))
            }
        }
        "unruly" -> {
            // 2x3 balanced black & white checkerboard tiles
            val bw = w * 0.24f
            val x0 = w * 0.14f
            val y0 = h * 0.26f
            for (r in 0..1) {
                for (c in 0..2) {
                    val dark = (r + c) % 2 == 0
                    val rectTop = Offset(x0 + c * bw, y0 + r * bw)
                    val sz = Size(bw * 0.86f, bw * 0.86f)
                    if (dark) {
                        drawRoundRect(if (c == 1) pal.accent else pal.ink, rectTop, sz, CornerRadius(w * 0.05f))
                    } else {
                        drawRoundRect(pal.grid, rectTop, sz, CornerRadius(w * 0.05f), style = thin)
                    }
                }
            }
        }
        "mosaic" -> {
            // 3x3 mosaic cluster with highlighted center clue
            val cell = w * 0.21f
            val x0 = w * 0.18f
            val y0 = h * 0.18f
            val pts = listOf(0 to 0, 0 to 1, 1 to 0, 1 to 2, 2 to 1, 2 to 2)
            for ((r, c) in pts) {
                drawRoundRect(pal.ink, Offset(x0 + c * cell, y0 + r * cell), Size(cell * 0.82f, cell * 0.82f), CornerRadius(w * 0.04f))
            }
            drawCircle(pal.accent, w * 0.09f, Offset(w * 0.50f, h * 0.50f))
        }
        "range" -> {
            // Cross sightlines radiating from a central beacon to 4 wall blocks
            drawLine(pal.accent, Offset(w * 0.22f, h * 0.50f), Offset(w * 0.78f, h * 0.50f), s.width, StrokeCap.Round)
            drawLine(pal.accent, Offset(w * 0.50f, h * 0.22f), Offset(w * 0.50f, h * 0.78f), s.width, StrokeCap.Round)
            drawCircle(pal.secondary, w * 0.12f, Offset(w * 0.50f, h * 0.50f))
            val b = w * 0.13f
            drawRect(pal.ink, Offset(w * 0.14f, h * 0.50f - b / 2f), Size(b, b))
            drawRect(pal.ink, Offset(w * 0.73f, h * 0.50f - b / 2f), Size(b, b))
            drawRect(pal.ink, Offset(w * 0.50f - b / 2f, h * 0.14f), Size(b, b))
        }
        "singles" -> {
            // Hitori: 2x2 paired circles with one shaded out
            val r = w * 0.11f
            drawCircle(pal.ink, r, Offset(w * 0.32f, h * 0.32f), style = s)
            drawCircle(pal.accent, r, Offset(w * 0.68f, h * 0.32f))
            drawCircle(pal.tertiary, r, Offset(w * 0.32f, h * 0.68f), style = s)
            drawCircle(pal.ink, r, Offset(w * 0.68f, h * 0.68f), style = s)
        }
        "magnets" -> {
            // Classic two-pole bar magnet (+/-)
            drawRoundRect(pal.accent, Offset(w * 0.18f, h * 0.34f), Size(w * 0.32f, h * 0.32f), CornerRadius(w * 0.08f))
            drawRoundRect(pal.ink, Offset(w * 0.50f, h * 0.34f), Size(w * 0.32f, h * 0.32f), CornerRadius(w * 0.08f))
            // Plus & minus notches
            drawLine(pal.secondary, Offset(w * 0.28f, h * 0.50f), Offset(w * 0.40f, h * 0.50f), thin.width, StrokeCap.Round)
            drawLine(pal.secondary, Offset(w * 0.34f, h * 0.44f), Offset(w * 0.34f, h * 0.56f), thin.width, StrokeCap.Round)
            drawLine(pal.secondary, Offset(w * 0.60f, h * 0.50f), Offset(w * 0.72f, h * 0.50f), thin.width, StrokeCap.Round)
        }
        "undead" -> {
            // Diagonal mirror reflecting a sight ray toward a spectral dot
            drawLine(pal.ink, Offset(w * 0.36f, h * 0.24f), Offset(w * 0.66f, h * 0.54f), s.width * 1.15f, StrokeCap.Round)
            drawLine(pal.accent, Offset(w * 0.20f, h * 0.39f), Offset(w * 0.51f, h * 0.39f), thin.width, StrokeCap.Round)
            drawLine(pal.accent, Offset(w * 0.51f, h * 0.39f), Offset(w * 0.51f, h * 0.74f), thin.width, StrokeCap.Round)
            drawCircle(pal.tertiary, w * 0.10f, Offset(w * 0.51f, h * 0.76f))
        }
        "keen" -> {
            // L-shaped arithmetic cage with + and × glyphs
            val cage = Path().apply {
                moveTo(w * 0.22f, h * 0.22f)
                lineTo(w * 0.54f, h * 0.22f)
                lineTo(w * 0.54f, h * 0.50f)
                lineTo(w * 0.78f, h * 0.50f)
                lineTo(w * 0.78f, h * 0.78f)
                lineTo(w * 0.22f, h * 0.78f)
                close()
            }
            drawPath(cage, pal.ink, style = s)
            drawLine(pal.accent, Offset(w * 0.33f, h * 0.36f), Offset(w * 0.43f, h * 0.36f), thin.width, StrokeCap.Round)
            drawLine(pal.accent, Offset(w * 0.38f, h * 0.31f), Offset(w * 0.38f, h * 0.41f), thin.width, StrokeCap.Round)
            drawCircle(pal.secondary, w * 0.06f, Offset(w * 0.65f, h * 0.64f))
        }
        "towers" -> {
            // Three ascending architectural skyline bars
            drawRoundRect(pal.grid, Offset(w * 0.18f, h * 0.54f), Size(w * 0.18f, h * 0.26f), CornerRadius(w * 0.04f))
            drawRoundRect(pal.ink, Offset(w * 0.41f, h * 0.36f), Size(w * 0.18f, h * 0.44f), CornerRadius(w * 0.04f))
            drawRoundRect(pal.accent, Offset(w * 0.64f, h * 0.20f), Size(w * 0.18f, h * 0.60f), CornerRadius(w * 0.04f))
        }
        "unequal" -> {
            // Crisp > inequality chevron between two stone dots
            val chev = Path().apply {
                moveTo(w * 0.38f, h * 0.30f)
                lineTo(w * 0.62f, h * 0.50f)
                lineTo(w * 0.38f, h * 0.70f)
            }
            drawPath(chev, pal.accent, style = s)
            drawCircle(pal.ink, w * 0.09f, Offset(w * 0.22f, h * 0.50f))
            drawCircle(pal.secondary, w * 0.07f, Offset(w * 0.78f, h * 0.50f))
        }
        "filling" -> {
            // Clustered 3-polyomino + single stone
            val c = w * 0.21f
            drawRoundRect(pal.accent, Offset(w * 0.20f, h * 0.24f), Size(c, c), CornerRadius(w * 0.05f))
            drawRoundRect(pal.accent, Offset(w * 0.43f, h * 0.24f), Size(c, c), CornerRadius(w * 0.05f))
            drawRoundRect(pal.accent, Offset(w * 0.43f, h * 0.47f), Size(c, c), CornerRadius(w * 0.05f))
            drawRoundRect(pal.tertiary, Offset(w * 0.20f, h * 0.54f), Size(c, c), CornerRadius(w * 0.05f))
            drawRoundRect(pal.ink, Offset(w * 0.66f, h * 0.54f), Size(c * 0.78f, c * 0.78f), CornerRadius(w * 0.05f))
        }
        "rect" -> {
            // Mondrian split into three proportional rectangles
            drawRoundRect(pal.accent, Offset(w * 0.18f, h * 0.20f), Size(w * 0.34f, h * 0.60f), CornerRadius(w * 0.05f), style = s)
            drawRoundRect(pal.ink, Offset(w * 0.56f, h * 0.20f), Size(w * 0.26f, h * 0.28f), CornerRadius(w * 0.05f), style = s)
            drawRoundRect(pal.secondary, Offset(w * 0.56f, h * 0.52f), Size(w * 0.26f, h * 0.28f), CornerRadius(w * 0.05f))
        }
        "dominosa" -> {
            // Vertical domino tile with 1 & 2 pips
            drawRoundRect(pal.ink, Offset(w * 0.30f, h * 0.16f), Size(w * 0.40f, h * 0.68f), CornerRadius(w * 0.09f), style = s)
            drawLine(pal.ink, Offset(w * 0.30f, h * 0.50f), Offset(w * 0.70f, h * 0.50f), thin.width)
            drawCircle(pal.accent, w * 0.06f, Offset(w * 0.50f, h * 0.33f))
            drawCircle(pal.secondary, w * 0.055f, Offset(w * 0.42f, h * 0.62f))
            drawCircle(pal.secondary, w * 0.055f, Offset(w * 0.58f, h * 0.72f))
        }
        "palisade" -> {
            // Fenced stepped region partition
            val fence = Path().apply {
                moveTo(w * 0.22f, h * 0.24f)
                lineTo(w * 0.56f, h * 0.24f)
                lineTo(w * 0.56f, h * 0.50f)
                lineTo(w * 0.78f, h * 0.50f)
                lineTo(w * 0.78f, h * 0.76f)
                lineTo(w * 0.22f, h * 0.76f)
                close()
            }
            drawPath(fence, pal.accent, style = s)
            drawLine(pal.ink, Offset(w * 0.56f, h * 0.50f), Offset(w * 0.22f, h * 0.50f), thin.width)
        }
        "map" -> {
            // Four-color interlocking organic map patches
            drawRoundRect(pal.accent, Offset(w * 0.18f, h * 0.20f), Size(w * 0.30f, h * 0.34f), CornerRadius(w * 0.07f))
            drawRoundRect(pal.secondary, Offset(w * 0.52f, h * 0.20f), Size(w * 0.30f, h * 0.24f), CornerRadius(w * 0.07f))
            drawRoundRect(pal.tertiary, Offset(w * 0.18f, h * 0.58f), Size(w * 0.24f, h * 0.22f), CornerRadius(w * 0.07f))
            drawRoundRect(pal.ink, Offset(w * 0.46f, h * 0.48f), Size(w * 0.36f, h * 0.32f), CornerRadius(w * 0.07f))
        }
        else -> return false
    }
    return true
}
