package com.logicfolio.app.board.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.logicfolio.app.board.NativeBoardAnimator
import com.logicfolio.app.theme.BoardVisualTheme
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import name.boyle.chris.sgtpuzzles.engine.MinesSnapshot
import name.boyle.chris.sgtpuzzles.engine.SoloSnapshot

internal fun DrawScope.drawMinesBoard(
    snap: MinesSnapshot,
    tileSize: Float,
    theme: BoardVisualTheme,
    anim: NativeBoardAnimator,
    textPainter: BoardTextPainter,
    nowMs: Long,
) {
    val border = 8f
    val boardW = snap.width * tileSize
    val boardH = snap.height * tileSize
    val cardPad = tileSize * 0.14f
    val cardRadius = CornerRadius(tileSize * 0.24f, tileSize * 0.24f)

    // Soft elevated folio board tray
    drawRoundRect(
        color = theme.boardShadow,
        topLeft = Offset(border - cardPad, border - cardPad + tileSize * 0.08f),
        size = Size(boardW + cardPad * 2f, boardH + cardPad * 2f),
        cornerRadius = cardRadius,
    )
    drawRoundRect(
        color = theme.tileWell,
        topLeft = Offset(border - cardPad, border - cardPad),
        size = Size(boardW + cardPad * 2f, boardH + cardPad * 2f),
        cornerRadius = cardRadius,
    )

    val pressed = anim.pressedGamePos
    val maxDiag = snap.width + snap.height
    val gap = (tileSize * 0.055f).coerceAtLeast(1.5f)
    val cellRadius = CornerRadius(tileSize * 0.18f, tileSize * 0.18f)
    val openStroke = BoardStrokeCache.stroke((tileSize * 0.028f).coerceAtLeast(1f))
    val errorStroke = BoardStrokeCache.stroke((tileSize * 0.06f).coerceAtLeast(2f))
    val flagPath = textPainter.scratchPath

    for (y in 0 until snap.height) {
        for (x in 0 until snap.width) {
            val idx = y * snap.width + x
            val v = anim.effectiveMinesCell(idx, snap.cells[idx], nowMs)
            val bx = border + x * tileSize
            val by = border + y * tileSize
            val cx = bx + tileSize * 0.5f
            val cy = by + tileSize * 0.5f

            val isPressed = pressed != null &&
                pressed.x >= bx && pressed.x < bx + tileSize &&
                pressed.y >= by && pressed.y < by + tileSize

            val popScale = anim.cellPopScale(idx, nowMs) * anim.winWaveScale(x + y, maxDiag, nowMs)
            val pressScale = if (isPressed) 0.91f else 1f
            val s = popScale * pressScale
            val inset = gap + tileSize * (1f - s) * 0.5f
            val size = (tileSize - inset * 2f).coerceAtLeast(4f)
            val tl = Offset(bx + inset, by + inset)

            val isCovered = v == -2 || v == -1 || v == -3 || v == -4
            if (isCovered) {
                // Raised tactile keycap with soft shadow & top bevel
                if (!isPressed) {
                    drawRoundRect(
                        color = theme.tileShadow,
                        topLeft = Offset(tl.x, tl.y + tileSize * 0.055f),
                        size = Size(size, size),
                        cornerRadius = cellRadius,
                    )
                }
                drawRoundRect(
                    color = theme.tileRaised,
                    topLeft = tl,
                    size = Size(size, size),
                    cornerRadius = cellRadius,
                )
                drawRoundRect(
                    color = theme.tileRaisedTop.copy(alpha = 0.72f),
                    topLeft = tl,
                    size = Size(size, size * 0.90f),
                    cornerRadius = cellRadius,
                )

                when (v) {
                    -1 -> { // Crisp geometric terracotta flag
                        val poleX = cx - size * 0.12f
                        val topY = cy - size * 0.28f
                        val botY = cy + size * 0.26f
                        drawLine(theme.ink, Offset(poleX, topY), Offset(poleX, botY), size * 0.075f, StrokeCap.Round)
                        drawLine(theme.ink, Offset(cx - size * 0.22f, botY), Offset(cx + size * 0.14f, botY), size * 0.075f, StrokeCap.Round)
                        flagPath.rewind()
                        flagPath.moveTo(poleX + size * 0.02f, topY)
                        flagPath.lineTo(cx + size * 0.28f, topY + size * 0.16f)
                        flagPath.lineTo(poleX + size * 0.02f, topY + size * 0.32f)
                        flagPath.close()
                        drawPath(flagPath, theme.accent)
                    }
                    -3 -> textPainter.drawCentered(this, "?", cx, cy, size * 0.56f, theme.indigo)
                    -4 -> { // Safe start marker
                        drawCircle(theme.sageSoft, size * 0.24f, Offset(cx, cy))
                        drawCircle(theme.sage, size * 0.11f, Offset(cx, cy))
                    }
                }
            } else {
                // Opened recessed ground: empty cells (v == 0) dissolve cleanly into the tray
                // with zero border noise; only numbered clues and errors carry subtle framing.
                val isErrorCell = snap.wrongNumber[idx] || v == 65
                if (isErrorCell) {
                    drawRoundRect(
                        color = theme.errorSoft,
                        topLeft = tl,
                        size = Size(size, size),
                        cornerRadius = cellRadius,
                    )
                    drawRoundRect(
                        color = theme.error,
                        topLeft = tl,
                        size = Size(size, size),
                        cornerRadius = cellRadius,
                        style = errorStroke,
                    )
                } else if (v != 0) {
                    drawRoundRect(
                        color = theme.boardCard,
                        topLeft = tl,
                        size = Size(size, size),
                        cornerRadius = cellRadius,
                    )
                    drawRoundRect(
                        color = theme.gridLine.copy(alpha = 0.28f),
                        topLeft = tl,
                        size = Size(size, size),
                        cornerRadius = cellRadius,
                        style = openStroke,
                    )
                }

                when {
                    v in 1..8 -> {
                        val baseColor = if (snap.wrongNumber[idx]) theme.error else theme.mineNumbers[v - 1]
                        val alpha = if (snap.satisfied[idx]) 0.64f else 1f
                        textPainter.drawCentered(this, BoardTextPainter.smallInt(v), cx, cy, size * 0.58f, baseColor.copy(alpha = alpha))
                    }
                    v == 64 || v == 65 -> { // Crisp geometric naval mine
                        val mineColor = if (v == 65) theme.error else theme.ink
                        drawCircle(mineColor, size * 0.22f, Offset(cx, cy))
                        for (k in 0 until 4) {
                            val ang = k * PI / 4.0
                            val dx = (cos(ang) * size * 0.33f).toFloat()
                            val dy = (sin(ang) * size * 0.33f).toFloat()
                            drawLine(mineColor, Offset(cx - dx, cy - dy), Offset(cx + dx, cy + dy), size * 0.065f, StrokeCap.Round)
                        }
                        drawCircle(theme.boardCard.copy(alpha = 0.7f), size * 0.06f, Offset(cx - size * 0.07f, cy - size * 0.07f))
                    }
                    v == 66 -> { // Wrong flag
                        val d = size * 0.24f
                        drawLine(theme.error, Offset(cx - d, cy - d), Offset(cx + d, cy + d), size * 0.09f, StrokeCap.Round)
                        drawLine(theme.error, Offset(cx + d, cy - d), Offset(cx - d, cy + d), size * 0.09f, StrokeCap.Round)
                    }
                }
            }
        }
    }
}

private val soloLabels = "0123456789abcdefghijklmnopqrstuvwxyz".map { it.toString() }

internal fun DrawScope.drawSoloBoard(
    snap: SoloSnapshot,
    tileSize: Float,
    theme: BoardVisualTheme,
    anim: NativeBoardAnimator,
    textPainter: BoardTextPainter,
    nowMs: Long,
) {
    val cr = snap.cr
    val border = tileSize * 0.5f
    val boardSide = cr * tileSize
    val cardRadius = CornerRadius(tileSize * 0.22f, tileSize * 0.22f)

    // Elevated paper sheet
    drawRoundRect(
        color = theme.boardShadow,
        topLeft = Offset(border, border + tileSize * 0.08f),
        size = Size(boardSide, boardSide),
        cornerRadius = cardRadius,
    )
    drawRoundRect(
        color = theme.boardCard,
        topLeft = Offset(border, border),
        size = Size(boardSide, boardSide),
        cornerRadius = cardRadius,
    )

    val selX = if (snap.showSelection) snap.selectedX else -1
    val selY = if (snap.showSelection) snap.selectedY else -1
    val selIdx = if (selX in 0 until cr && selY in 0 until cr) selY * cr + selX else -1
    val selValue = if (selIdx >= 0) snap.grid[selIdx] else 0
    val selBlock = if (selIdx >= 0) snap.blockOf[selIdx] else -1
    val maxDiag = cr * 2

    // Cell backgrounds & context highlights
    for (y in 0 until cr) {
        for (x in 0 until cr) {
            val idx = y * cr + x
            val left = border + x * tileSize
            val top = border + y * tileSize
            val v = snap.grid[idx]

            val bg = when {
                snap.errors[idx] -> theme.errorSoft
                x == selX && y == selY -> theme.tileSelected
                selValue > 0 && v == selValue -> theme.tileSameValue
                selIdx >= 0 && (x == selX || y == selY || snap.blockOf[idx] == selBlock) -> theme.tilePeerHighlight
                snap.xtype && (x == y || x + y == cr - 1) -> theme.tileWell
                else -> Color.Transparent
            }
            if (bg != Color.Transparent) {
                drawRect(bg, topLeft = Offset(left, top), size = Size(tileSize, tileSize))
            }
        }
    }

    // Thin inner grid lines
    val thinW = (tileSize * 0.025f).coerceAtLeast(1f)
    val thickW = (tileSize * 0.068f).coerceAtLeast(2.5f)
    for (i in 1 until cr) {
        val pos = border + i * tileSize
        drawLine(theme.gridLine, Offset(pos, border), Offset(pos, border + boardSide), thinW)
        drawLine(theme.gridLine, Offset(border, pos), Offset(border + boardSide, pos), thinW)
    }

    // Strong block boundaries (works for classic, 2x2, jigsaw)
    for (y in 0 until cr) {
        for (x in 0 until cr) {
            val b = snap.blockOf[y * cr + x]
            val left = border + x * tileSize
            val top = border + y * tileSize
            if (x + 1 < cr && snap.blockOf[y * cr + x + 1] != b) {
                drawLine(theme.gridLineStrong, Offset(left + tileSize, top), Offset(left + tileSize, top + tileSize), thickW, StrokeCap.Round)
            }
            if (y + 1 < cr && snap.blockOf[(y + 1) * cr + x] != b) {
                drawLine(theme.gridLineStrong, Offset(left, top + tileSize), Offset(left + tileSize, top + tileSize), thickW, StrokeCap.Round)
            }
        }
    }

    // Outer border
    drawRoundRect(
        color = theme.gridLineStrong,
        topLeft = Offset(border, border),
        size = Size(boardSide, boardSide),
        cornerRadius = cardRadius,
        style = BoardStrokeCache.stroke(thickW),
    )

    if (selIdx >= 0) {
        val center = Offset(border + (selX + 0.5f) * tileSize, border + (selY + 0.5f) * tileSize)
        drawSoloSelection(center, tileSize, thickW, theme.accent, snap.pencilMode)
    }

    // Digits & pencil marks
    val subCols = ceil(sqrt(cr.toFloat())).toInt()
    val subRows = (cr + subCols - 1) / subCols
    val stepX = (tileSize - 2 * thickW) / subCols
    val stepY = (tileSize - 2 * thickW) / subRows
    val markSize = minOf(tileSize * 0.34f, stepX * 0.92f)
    for (y in 0 until cr) {
        for (x in 0 until cr) {
            val idx = y * cr + x
            val v = snap.grid[idx]
            val cx = border + (x + 0.5f) * tileSize
            val cy = border + (y + 0.5f) * tileSize
            val scale = anim.cellPopScale(idx, nowMs) * anim.winWaveScale(x + y, maxDiag, nowMs)

            if (v > 0) {
                val label = soloLabels[v]
                val col = when {
                    snap.errors[idx] -> theme.error
                    snap.immutable[idx] -> theme.ink
                    else -> theme.indigo
                }
                textPainter.drawCentered(this, label, cx, cy, tileSize * 0.58f * scale, col, bold = snap.immutable[idx] || snap.errors[idx])
            } else {
                val mask = snap.pencilMasks[idx]
                if (mask != 0) {
                    val startX = border + x * tileSize + thickW
                    val startY = border + y * tileSize + thickW
                    for (d in 1..cr) {
                        if ((mask and (1 shl d)) != 0) {
                            val col = (d - 1) % subCols
                            val row = (d - 1) / subCols
                            textPainter.drawCentered(
                                this,
                                soloLabels[d],
                                startX + (col + 0.5f) * stepX,
                                startY + (row + 0.5f) * stepY,
                                markSize,
                                theme.indigo,
                                bold = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawSoloSelection(center: Offset, tile: Float, width: Float, color: Color, pencil: Boolean) {
    val edge = (tile - width) * 0.5f
    if (!pencil) {
        drawRoundRect(
            color = color,
            topLeft = Offset(center.x - edge, center.y - edge),
            size = Size(tile - width, tile - width),
            cornerRadius = CornerRadius(tile * 0.12f, tile * 0.12f),
            style = BoardStrokeCache.stroke(width),
        )
        return
    }

    // Open corners leave room for every mark and distinguish pencil mode without color.
    val gap = tile * 0.18f
    for (dx in -1..1 step 2) {
        for (dy in -1..1 step 2) {
            val corner = Offset(center.x + dx * edge, center.y + dy * edge)
            drawLine(color, corner, Offset(center.x + dx * gap, corner.y), width, StrokeCap.Round)
            drawLine(color, corner, Offset(corner.x, center.y + dy * gap), width, StrokeCap.Round)
        }
    }
}
