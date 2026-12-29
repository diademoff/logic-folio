package com.logicfolio.app.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

/** Clean 2D Warm Paper & Ink geometric emblems (no outer frames) for Waves 4 & 5 (16 games). */
internal fun DrawScope.drawWave45Emblem(name: String, pal: EmblemPalette): Boolean {
    val w = size.width
    val h = size.height
    val s = Stroke(width = w * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val thin = Stroke(width = w * 0.048f, cap = StrokeCap.Round, join = StrokeJoin.Round)

    when (name) {
        "pearl" -> {
            // Masyu loop turning on a black pearl and passing straight through a white pearl
            val path = Path().apply {
                moveTo(w * 0.22f, h * 0.68f)
                lineTo(w * 0.22f, h * 0.30f)
                lineTo(w * 0.78f, h * 0.30f)
            }
            drawPath(path, pal.accent, style = s)
            drawCircle(pal.ink, w * 0.11f, Offset(w * 0.22f, h * 0.30f))
            drawCircle(pal.ink, w * 0.11f, Offset(w * 0.56f, h * 0.30f), style = s)
            drawCircle(pal.secondary, w * 0.07f, Offset(w * 0.64f, h * 0.68f))
        }
        "tracks" -> {
            // Curved railway track with sleepers
            val rail = Path().apply {
                moveTo(w * 0.20f, h * 0.74f)
                quadraticTo(w * 0.22f, h * 0.26f, w * 0.78f, h * 0.26f)
            }
            drawPath(rail, pal.ink, style = s)
            drawLine(pal.accent, Offset(w * 0.16f, h * 0.60f), Offset(w * 0.30f, h * 0.60f), thin.width, StrokeCap.Round)
            drawLine(pal.accent, Offset(w * 0.28f, h * 0.34f), Offset(w * 0.40f, h * 0.44f), thin.width, StrokeCap.Round)
            drawLine(pal.accent, Offset(w * 0.58f, h * 0.18f), Offset(w * 0.58f, h * 0.34f), thin.width, StrokeCap.Round)
        }
        "signpost" -> {
            // Linked directional arrow path
            drawLine(pal.accent, Offset(w * 0.24f, h * 0.72f), Offset(w * 0.72f, h * 0.26f), s.width, StrokeCap.Round)
            drawLine(pal.accent, Offset(w * 0.50f, h * 0.26f), Offset(w * 0.72f, h * 0.26f), s.width, StrokeCap.Round)
            drawLine(pal.accent, Offset(w * 0.72f, h * 0.48f), Offset(w * 0.72f, h * 0.26f), s.width, StrokeCap.Round)
            drawCircle(pal.ink, w * 0.09f, Offset(w * 0.24f, h * 0.72f))
        }
        "blackbox" -> {
            // Deflected laser beam bouncing off a hidden atom
            drawLine(pal.accent, Offset(w * 0.16f, h * 0.34f), Offset(w * 0.46f, h * 0.34f), s.width, StrokeCap.Round)
            drawLine(pal.accent, Offset(w * 0.46f, h * 0.34f), Offset(w * 0.46f, h * 0.80f), s.width, StrokeCap.Round)
            drawCircle(pal.ink, w * 0.14f, Offset(w * 0.68f, h * 0.52f))
        }
        "untangle" -> {
            // Planar triangulated node graph
            val a = Offset(w * 0.50f, h * 0.20f)
            val b = Offset(w * 0.20f, h * 0.74f)
            val c = Offset(w * 0.80f, h * 0.74f)
            val d = Offset(w * 0.50f, h * 0.54f)
            drawLine(pal.grid, a, b, thin.width)
            drawLine(pal.grid, b, c, thin.width)
            drawLine(pal.grid, c, a, thin.width)
            drawLine(pal.accent, a, d, thin.width)
            drawLine(pal.accent, b, d, thin.width)
            drawLine(pal.accent, c, d, thin.width)
            drawCircle(pal.ink, w * 0.08f, a)
            drawCircle(pal.ink, w * 0.08f, b)
            drawCircle(pal.ink, w * 0.08f, c)
            drawCircle(pal.accent, w * 0.09f, d)
        }
        "netslide" -> {
            // Sliding horizontal pipe track with arrows
            drawLine(pal.secondary, Offset(w * 0.18f, h * 0.36f), Offset(w * 0.82f, h * 0.36f), s.width, StrokeCap.Round)
            drawLine(pal.ink, Offset(w * 0.50f, h * 0.20f), Offset(w * 0.50f, h * 0.80f), s.width, StrokeCap.Round)
            drawRect(pal.accent, Offset(w * 0.41f, h * 0.27f), Size(w * 0.18f, h * 0.18f))
            drawLine(pal.accent, Offset(w * 0.24f, h * 0.68f), Offset(w * 0.74f, h * 0.68f), thin.width, StrokeCap.Round)
            drawLine(pal.accent, Offset(w * 0.64f, h * 0.60f), Offset(w * 0.74f, h * 0.68f), thin.width, StrokeCap.Round)
            drawLine(pal.accent, Offset(w * 0.64f, h * 0.76f), Offset(w * 0.74f, h * 0.68f), thin.width, StrokeCap.Round)
        }
        "guess" -> {
            // Mastermind 3 colored code pegs + feedback dots
            drawCircle(pal.accent, w * 0.11f, Offset(w * 0.26f, h * 0.40f))
            drawCircle(pal.secondary, w * 0.11f, Offset(w * 0.50f, h * 0.40f))
            drawCircle(pal.tertiary, w * 0.11f, Offset(w * 0.74f, h * 0.40f))
            drawCircle(pal.ink, w * 0.055f, Offset(w * 0.38f, h * 0.68f))
            drawCircle(pal.ink, w * 0.055f, Offset(w * 0.52f, h * 0.68f))
            drawCircle(pal.grid, w * 0.055f, Offset(w * 0.66f, h * 0.68f), style = thin)
        }
        "flood" -> {
            // Expanding concentric color wave
            drawRoundRect(pal.tertiary, Offset(w * 0.18f, h * 0.18f), Size(w * 0.64f, h * 0.64f), CornerRadius(w * 0.14f))
            drawRoundRect(pal.secondary, Offset(w * 0.18f, h * 0.18f), Size(w * 0.46f, h * 0.46f), CornerRadius(w * 0.12f))
            drawRoundRect(pal.accent, Offset(w * 0.18f, h * 0.18f), Size(w * 0.28f, h * 0.28f), CornerRadius(w * 0.09f))
        }
        "fifteen" -> {
            // 2x2 sliding tiles with one open corner slot
            val t = w * 0.28f
            drawRoundRect(pal.ink, Offset(w * 0.18f, h * 0.18f), Size(t, t), CornerRadius(w * 0.06f))
            drawRoundRect(pal.secondary, Offset(w * 0.54f, h * 0.18f), Size(t, t), CornerRadius(w * 0.06f))
            drawRoundRect(pal.accent, Offset(w * 0.18f, h * 0.54f), Size(t, t), CornerRadius(w * 0.06f))
            drawRoundRect(pal.grid, Offset(w * 0.54f, h * 0.54f), Size(t, t), CornerRadius(w * 0.06f), style = thin)
        }
        "sixteen" -> {
            // Toroidal 2x2 tiles with wrap arrow
            val t = w * 0.24f
            drawRoundRect(pal.ink, Offset(w * 0.22f, h * 0.24f), Size(t, t), CornerRadius(w * 0.05f))
            drawRoundRect(pal.accent, Offset(w * 0.54f, h * 0.24f), Size(t, t), CornerRadius(w * 0.05f))
            drawRoundRect(pal.secondary, Offset(w * 0.22f, h * 0.56f), Size(t, t), CornerRadius(w * 0.05f))
            drawRoundRect(pal.ink, Offset(w * 0.54f, h * 0.56f), Size(t, t), CornerRadius(w * 0.05f))
            drawLine(pal.accent, Offset(w * 0.72f, h * 0.15f), Offset(w * 0.84f, h * 0.15f), thin.width, StrokeCap.Round)
        }
        "twiddle" -> {
            // Curved rotation arc around a 2x2 pivot
            drawArc(pal.accent, startAngle = 210f, sweepAngle = 260f, useCenter = false, topLeft = Offset(w * 0.22f, h * 0.22f), size = Size(w * 0.56f, h * 0.56f), style = s)
            drawCircle(pal.ink, w * 0.09f, Offset(w * 0.50f, h * 0.50f))
        }
        "flip" -> {
            // Plus-shaped cluster of flipping light/dark tiles
            val t = w * 0.20f
            drawRoundRect(pal.accent, Offset(w * 0.40f, h * 0.40f), Size(t, t), CornerRadius(w * 0.04f))
            drawRoundRect(pal.ink, Offset(w * 0.40f, h * 0.17f), Size(t, t), CornerRadius(w * 0.04f))
            drawRoundRect(pal.ink, Offset(w * 0.40f, h * 0.63f), Size(t, t), CornerRadius(w * 0.04f))
            drawRoundRect(pal.grid, Offset(w * 0.17f, h * 0.40f), Size(t, t), CornerRadius(w * 0.04f), style = thin)
            drawRoundRect(pal.grid, Offset(w * 0.63f, h * 0.40f), Size(t, t), CornerRadius(w * 0.04f), style = thin)
        }
        "cube" -> {
            // Isometric 2D hexagon cube with one painted top face
            val top = Path().apply {
                moveTo(w * 0.50f, h * 0.18f)
                lineTo(w * 0.78f, h * 0.34f)
                lineTo(w * 0.50f, h * 0.50f)
                lineTo(w * 0.22f, h * 0.34f)
                close()
            }
            val left = Path().apply {
                moveTo(w * 0.22f, h * 0.34f)
                lineTo(w * 0.50f, h * 0.50f)
                lineTo(w * 0.50f, h * 0.82f)
                lineTo(w * 0.22f, h * 0.66f)
                close()
            }
            val right = Path().apply {
                moveTo(w * 0.78f, h * 0.34f)
                lineTo(w * 0.50f, h * 0.50f)
                lineTo(w * 0.50f, h * 0.82f)
                lineTo(w * 0.78f, h * 0.66f)
                close()
            }
            drawPath(top, pal.accent)
            drawPath(left, pal.ink, style = thin)
            drawPath(right, pal.secondary)
        }
        "inertia" -> {
            // Sliding orb streaking toward a faceted diamond gem
            drawLine(pal.grid, Offset(w * 0.20f, h * 0.68f), Offset(w * 0.46f, h * 0.52f), thin.width, StrokeCap.Round)
            drawCircle(pal.ink, w * 0.13f, Offset(w * 0.36f, h * 0.58f))
            val gem = Path().apply {
                moveTo(w * 0.68f, h * 0.20f)
                lineTo(w * 0.82f, h * 0.36f)
                lineTo(w * 0.68f, h * 0.52f)
                lineTo(w * 0.54f, h * 0.36f)
                close()
            }
            drawPath(gem, pal.tertiary)
        }
        "pegs" -> {
            // Solitaire cross of round wooden pegs + center hole
            val r = w * 0.095f
            drawCircle(pal.accent, r, Offset(w * 0.50f, h * 0.24f))
            drawCircle(pal.ink, r, Offset(w * 0.24f, h * 0.50f))
            drawCircle(pal.ink, r, Offset(w * 0.76f, h * 0.50f))
            drawCircle(pal.accent, r, Offset(w * 0.50f, h * 0.76f))
            drawCircle(pal.grid, r * 0.85f, Offset(w * 0.50f, h * 0.50f), style = thin)
        }
        "samegame" -> {
            // Popping cluster of matching blocks
            val c = w * 0.24f
            drawRoundRect(pal.accent, Offset(w * 0.18f, h * 0.48f), Size(c, c), CornerRadius(w * 0.06f))
            drawRoundRect(pal.accent, Offset(w * 0.46f, h * 0.48f), Size(c, c), CornerRadius(w * 0.06f))
            drawRoundRect(pal.accent, Offset(w * 0.18f, h * 0.20f), Size(c, c), CornerRadius(w * 0.06f))
            drawRoundRect(pal.secondary, Offset(w * 0.52f, h * 0.20f), Size(c, c), CornerRadius(w * 0.06f))
        }
        else -> return false
    }
    return true
}
