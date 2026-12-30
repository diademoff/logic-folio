package com.logicfolio.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

enum class FolioGlyph {
    BACK, SETTINGS, MORE, UNDO, REDO, HINT, TUTORIAL, FIT_ZOOM, CHECK,
    NEW_GAME, RESTART, PRESETS, CUSTOM, SHARE, SOLVE, FLAG, MOVES,
}

@Composable
fun FolioIcon(
    glyph: FolioGlyph,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    tint: Color = LocalContentColor.current,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val flipInRtl = isRtl && (glyph == FolioGlyph.BACK || glyph == FolioGlyph.UNDO || glyph == FolioGlyph.REDO)
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer { if (flipInRtl) scaleX = -1f }
            .drawWithCache {
                val w = this.size.width
                val h = this.size.height
                val stroke = Stroke(width = w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val cachedPath = when (glyph) {
                    FolioGlyph.UNDO -> Path().apply {
                        moveTo(w * 0.26f, h * 0.40f)
                        lineTo(w * 0.62f, h * 0.40f)
                        cubicTo(w * 0.84f, h * 0.40f, w * 0.84f, h * 0.74f, w * 0.60f, h * 0.74f)
                        lineTo(w * 0.36f, h * 0.74f)
                    }
                    FolioGlyph.REDO -> Path().apply {
                        moveTo(w * 0.74f, h * 0.40f)
                        lineTo(w * 0.38f, h * 0.40f)
                        cubicTo(w * 0.16f, h * 0.40f, w * 0.16f, h * 0.74f, w * 0.40f, h * 0.74f)
                        lineTo(w * 0.64f, h * 0.74f)
                    }
                    FolioGlyph.TUTORIAL -> Path().apply {
                        moveTo(w * 0.50f, h * 0.20f)
                        lineTo(w * 0.86f, h * 0.40f)
                        lineTo(w * 0.50f, h * 0.60f)
                        lineTo(w * 0.14f, h * 0.40f)
                        close()
                    }
                    else -> null
                }
                onDrawBehind {
                    when (glyph) {
                        FolioGlyph.BACK -> {
                            drawLine(tint, Offset(w * 0.78f, h * 0.50f), Offset(w * 0.24f, h * 0.50f), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w * 0.48f, h * 0.24f), Offset(w * 0.22f, h * 0.50f), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w * 0.48f, h * 0.76f), Offset(w * 0.22f, h * 0.50f), stroke.width, StrokeCap.Round)
                        }
                        FolioGlyph.SETTINGS -> {
                            drawLine(tint, Offset(w * 0.16f, h * 0.28f), Offset(w * 0.84f, h * 0.28f), stroke.width * 0.85f, StrokeCap.Round)
                            drawCircle(tint, radius = w * 0.09f, center = Offset(w * 0.36f, h * 0.28f))
                            drawLine(tint, Offset(w * 0.16f, h * 0.50f), Offset(w * 0.84f, h * 0.50f), stroke.width * 0.85f, StrokeCap.Round)
                            drawCircle(tint, radius = w * 0.09f, center = Offset(w * 0.66f, h * 0.50f))
                            drawLine(tint, Offset(w * 0.16f, h * 0.72f), Offset(w * 0.84f, h * 0.72f), stroke.width * 0.85f, StrokeCap.Round)
                            drawCircle(tint, radius = w * 0.09f, center = Offset(w * 0.44f, h * 0.72f))
                        }
                        FolioGlyph.MORE -> {
                            val r = w * 0.085f
                            drawCircle(tint, r, Offset(w * 0.5f, h * 0.24f))
                            drawCircle(tint, r, Offset(w * 0.5f, h * 0.50f))
                            drawCircle(tint, r, Offset(w * 0.5f, h * 0.76f))
                        }
                        FolioGlyph.UNDO -> {
                            cachedPath?.let { drawPath(it, tint, style = stroke) }
                            drawLine(tint, Offset(w * 0.42f, h * 0.22f), Offset(w * 0.22f, h * 0.40f), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w * 0.42f, h * 0.58f), Offset(w * 0.22f, h * 0.40f), stroke.width, StrokeCap.Round)
                        }
                        FolioGlyph.REDO -> {
                            cachedPath?.let { drawPath(it, tint, style = stroke) }
                            drawLine(tint, Offset(w * 0.58f, h * 0.22f), Offset(w * 0.78f, h * 0.40f), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w * 0.58f, h * 0.58f), Offset(w * 0.78f, h * 0.40f), stroke.width, StrokeCap.Round)
                        }
                        FolioGlyph.HINT -> {
                            drawCircle(tint, w * 0.24f, Offset(w * 0.5f, h * 0.40f), style = stroke)
                            drawLine(tint, Offset(w * 0.40f, h * 0.72f), Offset(w * 0.60f, h * 0.72f), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w * 0.43f, h * 0.84f), Offset(w * 0.57f, h * 0.84f), stroke.width, StrokeCap.Round)
                        }
                        FolioGlyph.TUTORIAL -> {
                            cachedPath?.let { drawPath(it, tint, style = stroke) }
                            drawLine(tint, Offset(w * 0.26f, h * 0.52f), Offset(w * 0.26f, h * 0.72f), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w * 0.26f, h * 0.72f), Offset(w * 0.74f, h * 0.72f), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w * 0.74f, h * 0.52f), Offset(w * 0.74f, h * 0.72f), stroke.width, StrokeCap.Round)
                        }
                        FolioGlyph.FIT_ZOOM -> {
                            val m = w * 0.18f
                            val k = w * 0.38f
                            drawLine(tint, Offset(m, k), Offset(m, m), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(m, m), Offset(k, m), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w - k, m), Offset(w - m, m), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w - m, m), Offset(w - m, k), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(m, h - k), Offset(m, h - m), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(m, h - m), Offset(k, h - m), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w - k, h - m), Offset(w - m, h - m), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w - m, h - k), Offset(w - m, h - m), stroke.width, StrokeCap.Round)
                        }
                        FolioGlyph.CHECK -> {
                            drawLine(tint, Offset(w * 0.22f, h * 0.52f), Offset(w * 0.42f, h * 0.74f), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w * 0.42f, h * 0.74f), Offset(w * 0.80f, h * 0.28f), stroke.width, StrokeCap.Round)
                        }
                        FolioGlyph.NEW_GAME -> {
                            drawLine(tint, Offset(w * 0.50f, h * 0.20f), Offset(w * 0.50f, h * 0.80f), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w * 0.20f, h * 0.50f), Offset(w * 0.80f, h * 0.50f), stroke.width, StrokeCap.Round)
                        }
                        FolioGlyph.RESTART -> {
                            drawArc(
                                color = tint,
                                startAngle = -60f,
                                sweepAngle = 290f,
                                useCenter = false,
                                topLeft = Offset(w * 0.20f, h * 0.20f),
                                size = Size(w * 0.60f, h * 0.60f),
                                style = stroke,
                            )
                            drawLine(tint, Offset(w * 0.66f, h * 0.16f), Offset(w * 0.78f, h * 0.32f), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w * 0.78f, h * 0.32f), Offset(w * 0.60f, h * 0.36f), stroke.width, StrokeCap.Round)
                        }
                        FolioGlyph.PRESETS -> {
                            val r = CornerRadius(w * 0.08f, w * 0.08f)
                            drawRoundRect(tint, Offset(w * 0.18f, h * 0.18f), Size(w * 0.26f, h * 0.26f), r, style = stroke)
                            drawRoundRect(tint, Offset(w * 0.56f, h * 0.18f), Size(w * 0.26f, h * 0.26f), r, style = stroke)
                            drawRoundRect(tint, Offset(w * 0.18f, h * 0.56f), Size(w * 0.26f, h * 0.26f), r, style = stroke)
                            drawRoundRect(tint, Offset(w * 0.56f, h * 0.56f), Size(w * 0.26f, h * 0.26f), r, style = stroke)
                        }
                        FolioGlyph.CUSTOM -> {
                            drawLine(tint, Offset(w * 0.18f, h * 0.34f), Offset(w * 0.82f, h * 0.34f), stroke.width * 0.9f, StrokeCap.Round)
                            drawCircle(tint, w * 0.095f, Offset(w * 0.38f, h * 0.34f))
                            drawLine(tint, Offset(w * 0.18f, h * 0.66f), Offset(w * 0.82f, h * 0.66f), stroke.width * 0.9f, StrokeCap.Round)
                            drawCircle(tint, w * 0.095f, Offset(w * 0.64f, h * 0.66f))
                        }
                        FolioGlyph.SHARE -> {
                            drawLine(tint, Offset(w * 0.50f, h * 0.62f), Offset(w * 0.50f, h * 0.20f), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w * 0.32f, h * 0.36f), Offset(w * 0.50f, h * 0.18f), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w * 0.68f, h * 0.36f), Offset(w * 0.50f, h * 0.18f), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w * 0.24f, h * 0.56f), Offset(w * 0.24f, h * 0.78f), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w * 0.24f, h * 0.78f), Offset(w * 0.76f, h * 0.78f), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w * 0.76f, h * 0.78f), Offset(w * 0.76f, h * 0.56f), stroke.width, StrokeCap.Round)
                        }
                        FolioGlyph.SOLVE -> {
                            drawLine(tint, Offset(w * 0.50f, h * 0.16f), Offset(w * 0.50f, h * 0.84f), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w * 0.16f, h * 0.50f), Offset(w * 0.84f, h * 0.50f), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w * 0.28f, h * 0.28f), Offset(w * 0.72f, h * 0.72f), stroke.width * 0.8f, StrokeCap.Round)
                            drawLine(tint, Offset(w * 0.72f, h * 0.28f), Offset(w * 0.28f, h * 0.72f), stroke.width * 0.8f, StrokeCap.Round)
                        }
                        FolioGlyph.FLAG -> {
                            drawLine(tint, Offset(w * 0.30f, h * 0.18f), Offset(w * 0.30f, h * 0.82f), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w * 0.30f, h * 0.22f), Offset(w * 0.76f, h * 0.36f), stroke.width, StrokeCap.Round)
                            drawLine(tint, Offset(w * 0.76f, h * 0.36f), Offset(w * 0.30f, h * 0.52f), stroke.width, StrokeCap.Round)
                        }
                        FolioGlyph.MOVES -> {
                            drawCircle(tint, w * 0.13f, Offset(w * 0.30f, h * 0.34f))
                            drawCircle(tint, w * 0.13f, Offset(w * 0.70f, h * 0.66f))
                            drawLine(tint, Offset(w * 0.38f, h * 0.42f), Offset(w * 0.62f, h * 0.58f), stroke.width * 0.9f, StrokeCap.Round)
                        }
                    }
                }
            },
    )
}

/** Minimal geometric Warm Paper & Ink emblem cached in a GraphicsLayer (zero per-frame allocs). */
@Composable
fun PuzzleEmblem(backendName: String, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val ink = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val grid = MaterialTheme.colorScheme.outline
    val emblemLayer = rememberGraphicsLayer()

    Box(
        modifier = modifier
            .size(size)
            .drawWithCache {
                val w = this.size.width
                val h = this.size.height
                val s = Stroke(width = w * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val thin = Stroke(width = w * 0.045f, cap = StrokeCap.Round)
                val pal = EmblemPalette(ink, accent, secondary, tertiary, grid)
                val loopyPath = if (backendName == "loopy") Path().apply {
                    moveTo(w * 0.24f, h * 0.28f)
                    lineTo(w * 0.76f, h * 0.28f)
                    lineTo(w * 0.76f, h * 0.54f)
                    lineTo(w * 0.52f, h * 0.54f)
                    lineTo(w * 0.52f, h * 0.76f)
                    lineTo(w * 0.24f, h * 0.76f)
                    close()
                } else null
                val tentPath = if (backendName == "tents") Path().apply {
                    moveTo(w * 0.28f, h * 0.72f)
                    lineTo(w * 0.44f, h * 0.34f)
                    lineTo(w * 0.60f, h * 0.72f)
                    close()
                } else null
                var recorded = false
                onDrawBehind {
                    if (!recorded) {
                        recorded = true
                        emblemLayer.record {
                            when (backendName) {
                                "mines" -> {
                                    drawCircle(accent, w * 0.19f, Offset(w * 0.5f, h * 0.5f))
                                    for (i in 0..3) {
                                        val a = i * kotlin.math.PI / 4.0
                                        val dx = (kotlin.math.cos(a) * w * 0.31f).toFloat()
                                        val dy = (kotlin.math.sin(a) * h * 0.31f).toFloat()
                                        drawLine(ink, Offset(w * 0.5f - dx, h * 0.5f - dy), Offset(w * 0.5f + dx, h * 0.5f + dy), s.width, StrokeCap.Round)
                                    }
                                }
                                "loopy" -> loopyPath?.let { drawPath(it, accent, style = s) }
                                "bridges" -> {
                                    drawLine(secondary, Offset(w * 0.28f, h * 0.32f), Offset(w * 0.72f, h * 0.32f), s.width, StrokeCap.Round)
                                    drawLine(secondary, Offset(w * 0.72f, h * 0.32f), Offset(w * 0.72f, h * 0.70f), s.width, StrokeCap.Round)
                                    drawCircle(ink, w * 0.12f, Offset(w * 0.28f, h * 0.32f))
                                    drawCircle(accent, w * 0.12f, Offset(w * 0.72f, h * 0.32f))
                                    drawCircle(ink, w * 0.12f, Offset(w * 0.72f, h * 0.70f))
                                }
                                "net" -> {
                                    drawLine(secondary, Offset(w * 0.5f, h * 0.22f), Offset(w * 0.5f, h * 0.78f), s.width, StrokeCap.Round)
                                    drawLine(secondary, Offset(w * 0.22f, h * 0.5f), Offset(w * 0.78f, h * 0.5f), s.width, StrokeCap.Round)
                                    drawRect(accent, Offset(w * 0.40f, h * 0.40f), Size(w * 0.20f, h * 0.20f))
                                }
                                "solo" -> {
                                    val pad = w * 0.14f
                                    val side = w - pad * 2f
                                    val step = side / 3f
                                    drawRoundRect(
                                        color = ink,
                                        topLeft = Offset(pad, pad),
                                        size = Size(side, side),
                                        cornerRadius = CornerRadius(w * 0.10f, h * 0.10f),
                                        style = s,
                                    )
                                    for (i in 1..2) {
                                        val p = pad + step * i
                                        drawLine(grid, Offset(p, pad), Offset(p, pad + side), thin.width)
                                        drawLine(grid, Offset(pad, p), Offset(pad + side, p), thin.width)
                                    }
                                    drawCircle(accent, w * 0.065f, Offset(pad + step * 0.5f, pad + step * 0.5f))
                                    drawCircle(tertiary, w * 0.065f, Offset(pad + step * 1.5f, pad + step * 1.5f))
                                    drawCircle(secondary, w * 0.065f, Offset(pad + step * 2.5f, pad + step * 0.5f))
                                    drawCircle(ink, w * 0.065f, Offset(pad + step * 0.5f, pad + step * 2.5f))
                                }
                                "tents" -> {
                                    tentPath?.let { drawPath(it, accent) }
                                    drawCircle(tertiary, w * 0.14f, Offset(w * 0.68f, h * 0.44f))
                                    drawLine(ink, Offset(w * 0.68f, h * 0.58f), Offset(w * 0.68f, h * 0.74f), s.width, StrokeCap.Round)
                                }
                                "slant" -> {
                                    drawLine(accent, Offset(w * 0.24f, h * 0.24f), Offset(w * 0.50f, h * 0.50f), s.width, StrokeCap.Round)
                                    drawLine(ink, Offset(w * 0.76f, h * 0.24f), Offset(w * 0.50f, h * 0.50f), s.width, StrokeCap.Round)
                                    drawLine(ink, Offset(w * 0.50f, h * 0.50f), Offset(w * 0.24f, h * 0.76f), s.width, StrokeCap.Round)
                                    drawLine(secondary, Offset(w * 0.50f, h * 0.50f), Offset(w * 0.76f, h * 0.76f), s.width, StrokeCap.Round)
                                    drawCircle(accent, w * 0.08f, Offset(w * 0.50f, h * 0.50f))
                                }
                                "galaxies" -> {
                                    drawRoundRect(
                                        color = ink,
                                        topLeft = Offset(w * 0.22f, h * 0.24f),
                                        size = Size(w * 0.56f, h * 0.52f),
                                        cornerRadius = CornerRadius(w * 0.08f, h * 0.08f),
                                        style = s,
                                    )
                                    drawLine(ink, Offset(w * 0.50f, h * 0.24f), Offset(w * 0.50f, h * 0.76f), s.width)
                                    drawCircle(accent, w * 0.08f, Offset(w * 0.36f, h * 0.50f))
                                    drawCircle(secondary, w * 0.08f, Offset(w * 0.64f, h * 0.50f))
                                }
                                else -> {
                                    if (!drawWave23Emblem(backendName, pal) && !drawWave45Emblem(backendName, pal)) {
                                        drawCircle(accent, w * 0.22f, Offset(w * 0.50f, h * 0.50f), style = s)
                                    }
                                }
                            }
                        }
                    }
                    drawLayer(emblemLayer)
                }
            },
    )
}
