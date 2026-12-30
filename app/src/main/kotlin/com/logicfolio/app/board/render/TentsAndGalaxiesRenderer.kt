package com.logicfolio.app.board.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.logicfolio.app.board.NativeBoardAnimator
import com.logicfolio.app.theme.BoardVisualTheme
import name.boyle.chris.sgtpuzzles.engine.GalaxiesSnapshot
import name.boyle.chris.sgtpuzzles.engine.TentsSnapshot

internal fun DrawScope.drawTentsBoard(
    snap: TentsSnapshot,
    tileSize: Float,
    theme: BoardVisualTheme,
    anim: NativeBoardAnimator,
    textPainter: BoardTextPainter,
    nowMs: Long,
) {
    val leftEdge = tileSize * 0.5f
    val topEdge = tileSize * 0.5f
    val boardW = snap.width * tileSize
    val boardH = snap.height * tileSize
    val cardPad = tileSize * 0.14f
    val cardRadius = CornerRadius(tileSize * 0.24f, tileSize * 0.24f)

    // Unified tactile ceramic tray matching Mines & Solo
    drawRoundRect(
        color = theme.boardShadow,
        topLeft = Offset(leftEdge - cardPad, topEdge - cardPad + tileSize * 0.08f),
        size = Size(boardW + cardPad * 2f, boardH + cardPad * 2f),
        cornerRadius = cardRadius,
    )
    drawRoundRect(
        color = theme.tileWell,
        topLeft = Offset(leftEdge - cardPad, topEdge - cardPad),
        size = Size(boardW + cardPad * 2f, boardH + cardPad * 2f),
        cornerRadius = cardRadius,
    )

    val pressed = anim.pressedGamePos
    val maxDiag = snap.width + snap.height
    val gap = (tileSize * 0.055f).coerceAtLeast(1.5f)
    val cellRadius = CornerRadius(tileSize * 0.18f, tileSize * 0.18f)
    val cellNormalStroke = BoardStrokeCache.stroke((tileSize * 0.024f).coerceAtLeast(1f))
    val cellErrorStroke = BoardStrokeCache.stroke((tileSize * 0.055f).coerceAtLeast(1.8f))
    val shapePath = textPainter.scratchPath

    for (y in 0 until snap.height) {
        for (x in 0 until snap.width) {
            val idx = y * snap.width + x
            val v = snap.cells[idx]
            val bx = leftEdge + x * tileSize
            val by = topEdge + y * tileSize
            val cx = bx + tileSize * 0.5f
            val cy = by + tileSize * 0.5f

            val isPressed = pressed != null &&
                pressed.x >= bx && pressed.x < bx + tileSize &&
                pressed.y >= by && pressed.y < by + tileSize

            val pop = anim.cellPopScale(idx, nowMs) * anim.winWaveScale(x + y, maxDiag, nowMs)
            val s = pop * (if (isPressed) 0.92f else 1f)
            val cellSize = (tileSize - gap * 2f).coerceAtLeast(4f)
            val tl = Offset(bx + gap, by + gap)

            if (v == 0 && !snap.cellErrors[idx]) {
                // Raised ceramic blank tile matching Mines tactile physics
                if (!isPressed) {
                    drawRoundRect(
                        color = theme.tileShadow,
                        topLeft = Offset(tl.x, tl.y + tileSize * 0.045f),
                        size = Size(cellSize, cellSize),
                        cornerRadius = cellRadius,
                    )
                }
                drawRoundRect(
                    color = if (isPressed) theme.accentSoft else theme.tileRaised,
                    topLeft = tl,
                    size = Size(cellSize, cellSize),
                    cornerRadius = cellRadius,
                )
            } else {
                val fill = when {
                    snap.cellErrors[idx] -> theme.errorSoft
                    v == 3 -> theme.sageSoft.copy(alpha = 0.80f) // Grass
                    else -> theme.boardCard
                }
                drawRoundRect(
                    color = fill,
                    topLeft = tl,
                    size = Size(cellSize, cellSize),
                    cornerRadius = cellRadius,
                )
                drawRoundRect(
                    color = if (snap.cellErrors[idx]) theme.error.copy(alpha = 0.85f) else theme.gridLine.copy(alpha = 0.55f),
                    topLeft = tl,
                    size = Size(cellSize, cellSize),
                    cornerRadius = cellRadius,
                    style = if (snap.cellErrors[idx]) cellErrorStroke else cellNormalStroke,
                )
            }

            when (v) {
                1 -> { // Multi-layered stylized pine tree
                    val sz = tileSize * 0.80f
                    drawRoundRect(
                        color = theme.trunk,
                        topLeft = Offset(cx - sz * 0.08f, cy + sz * 0.14f),
                        size = Size(sz * 0.16f, sz * 0.24f),
                        cornerRadius = CornerRadius(sz * 0.04f, sz * 0.04f),
                    )
                    shapePath.rewind()
                    shapePath.moveTo(cx, cy - sz * 0.20f)
                    shapePath.lineTo(cx + sz * 0.33f, cy + sz * 0.20f)
                    shapePath.lineTo(cx - sz * 0.33f, cy + sz * 0.20f)
                    shapePath.close()
                    drawPath(shapePath, theme.sage)
                    shapePath.rewind()
                    shapePath.moveTo(cx, cy - sz * 0.38f)
                    shapePath.lineTo(cx + sz * 0.25f, cy + sz * 0.02f)
                    shapePath.lineTo(cx - sz * 0.25f, cy + sz * 0.02f)
                    shapePath.close()
                    drawPath(shapePath, theme.sage)
                }
                2 -> { // Crisp spring-popped terracotta A-frame tent
                    val sz = tileSize * 0.78f * s
                    val tentCol = if (snap.cellErrors[idx]) theme.error else theme.accent
                    shapePath.rewind()
                    shapePath.moveTo(cx, cy - sz * 0.35f)
                    shapePath.lineTo(cx + sz * 0.37f, cy + sz * 0.32f)
                    shapePath.lineTo(cx - sz * 0.37f, cy + sz * 0.32f)
                    shapePath.close()
                    drawPath(shapePath, tentCol)
                    shapePath.rewind()
                    shapePath.moveTo(cx, cy - sz * 0.03f)
                    shapePath.lineTo(cx + sz * 0.14f, cy + sz * 0.32f)
                    shapePath.lineTo(cx - sz * 0.14f, cy + sz * 0.32f)
                    shapePath.close()
                    drawPath(shapePath, theme.boardCard.copy(alpha = 0.90f))
                }
                3 -> { // Grounded grass tuft rising upward from soil line (not an arrow!)
                    val sz = tileSize * 0.26f * s
                    val gw = (tileSize * 0.048f).coerceAtLeast(1.8f)
                    val gCol = theme.sage.copy(alpha = 0.80f)
                    val baseY = cy + sz * 0.62f
                    drawLine(gCol, Offset(cx - sz * 0.75f, baseY), Offset(cx + sz * 0.75f, baseY), gw * 0.85f, StrokeCap.Round)
                    drawLine(gCol, Offset(cx - sz * 0.36f, baseY), Offset(cx - sz * 0.68f, cy - sz * 0.28f), gw, StrokeCap.Round)
                    drawLine(gCol, Offset(cx, baseY), Offset(cx, cy - sz * 0.62f), gw, StrokeCap.Round)
                    drawLine(gCol, Offset(cx + sz * 0.36f, baseY), Offset(cx + sz * 0.68f, cy - sz * 0.28f), gw, StrokeCap.Round)
                }
            }
        }
    }

    // Row clues on the right with clear 3-state contrast (pending / done / error)
    val badgeR = tileSize * 0.31f
    val errorRing = BoardStrokeCache.stroke((tileSize * 0.04f).coerceAtLeast(2f))
    for (y in 0 until snap.height) {
        val cx = leftEdge + boardW + tileSize * 0.62f
        val cy = topEdge + (y + 0.5f) * tileSize
        val col = when {
            snap.rowError[y] -> theme.error
            snap.rowDone[y] -> theme.sage
            else -> theme.ink
        }
        val bg = when {
            snap.rowError[y] -> theme.errorSoft
            snap.rowDone[y] -> theme.sageSoft
            else -> theme.tileRaised
        }
        drawCircle(bg, badgeR, Offset(cx, cy))
        if (snap.rowError[y]) drawCircle(col, badgeR, Offset(cx, cy), style = errorRing)
        textPainter.drawCentered(this, BoardTextPainter.smallInt(snap.rowClues[y]), cx, cy, tileSize * 0.42f, col)
    }

    // Column clues at the bottom
    for (x in 0 until snap.width) {
        val cx = leftEdge + (x + 0.5f) * tileSize
        val cy = topEdge + boardH + tileSize * 0.62f
        val col = when {
            snap.colError[x] -> theme.error
            snap.colDone[x] -> theme.sage
            else -> theme.ink
        }
        val bg = when {
            snap.colError[x] -> theme.errorSoft
            snap.colDone[x] -> theme.sageSoft
            else -> theme.tileRaised
        }
        drawCircle(bg, badgeR, Offset(cx, cy))
        if (snap.colError[x]) drawCircle(col, badgeR, Offset(cx, cy), style = errorRing)
        textPainter.drawCentered(this, BoardTextPainter.smallInt(snap.colClues[x]), cx, cy, tileSize * 0.42f, col)
    }
}

internal fun DrawScope.drawGalaxiesBoard(
    snap: GalaxiesSnapshot,
    tileSize: Float,
    theme: BoardVisualTheme,
    anim: NativeBoardAnimator,
    nowMs: Long,
) {
    val border = tileSize
    val boardW = snap.width * tileSize
    val boardH = snap.height * tileSize
    val cardRadius = CornerRadius(tileSize * 0.20f, tileSize * 0.20f)

    drawRoundRect(
        color = theme.boardShadow,
        topLeft = Offset(border, border + tileSize * 0.06f),
        size = Size(boardW, boardH),
        cornerRadius = cardRadius,
    )
    drawRoundRect(
        color = theme.tileWell,
        topLeft = Offset(border, border),
        size = Size(boardW, boardH),
        cornerRadius = cardRadius,
    )

    // 1. Completed symmetric galaxy fills (warm paper white vs soft indigo/sage tint)
    for (y in 0 until snap.height) {
        for (x in 0 until snap.width) {
            val idx = y * snap.width + x
            val c = snap.cellColors[idx]
            if (c == 0) continue
            val p = anim.cellStrokeProgress(idx, nowMs)
            val fill = if (c == 1) theme.boardCard else theme.indigoSoft
            drawRect(
                color = fill.copy(alpha = p),
                topLeft = Offset(border + x * tileSize, border + y * tileSize),
                size = Size(tileSize, tileSize),
            )
        }
    }

    // 2. Subtle grid lines
    val gridW = (tileSize * 0.025f).coerceAtLeast(1.2f)
    for (x in 1 until snap.width) {
        val px = border + x * tileSize
        drawLine(theme.gridLine.copy(alpha = 0.7f), Offset(px, border), Offset(px, border + boardH), gridW)
    }
    for (y in 1 until snap.height) {
        val py = border + y * tileSize
        drawLine(theme.gridLine.copy(alpha = 0.7f), Offset(border, py), Offset(border + boardW, py), gridW)
    }

    // 3. Walls (with crisp spring draw-in!)
    val wallW = (tileSize * 0.095f).coerceAtLeast(3.5f)
    for (gy in 0..snap.height) {
        for (gx in 0 until snap.width) {
            val i = gy * snap.width + gx
            if (!snap.hWalls[i]) continue
            val isOuter = gy == 0 || gy == snap.height
            val p = if (isOuter) 1f else anim.edgeProgress(i, nowMs)
            val y = border + gy * tileSize
            val mx = border + (gx + 0.5f) * tileSize
            val half = tileSize * 0.5f * p
            drawLine(theme.ink, Offset(mx - half, y), Offset(mx + half, y), wallW, StrokeCap.Round)
        }
    }
    val vOff = snap.hWalls.size + 16
    for (gy in 0 until snap.height) {
        for (gx in 0..snap.width) {
            val i = gy * (snap.width + 1) + gx
            if (!snap.vWalls[i]) continue
            val isOuter = gx == 0 || gx == snap.width
            val p = if (isOuter) 1f else anim.edgeProgress(vOff + i, nowMs)
            val x = border + gx * tileSize
            val my = border + (gy + 0.5f) * tileSize
            val half = tileSize * 0.5f * p
            drawLine(theme.ink, Offset(x, my - half), Offset(x, my + half), wallW, StrokeCap.Round)
        }
    }

    // 4. Galaxy center dots (crisp circular medallions)
    val dotR = tileSize * 0.19f
    val dotStroke = BoardStrokeCache.stroke((tileSize * 0.05f).coerceAtLeast(2f))
    for (dot in snap.dots) {
        val px = border + dot.sx * tileSize * 0.5f
        val py = border + dot.sy * tileSize * 0.5f
        if (dot.isBlack) {
            drawCircle(theme.ink, dotR, Offset(px, py))
            drawCircle(theme.boardCard, dotR * 0.35f, Offset(px, py))
        } else {
            drawCircle(theme.boardCard, dotR, Offset(px, py))
            drawCircle(theme.ink, dotR, Offset(px, py), style = dotStroke)
            drawCircle(theme.accent, dotR * 0.34f, Offset(px, py))
        }
    }

    // Keep arrowheads clear of dots centered on an adjacent edge.
    val arrowWidth = (tileSize * 0.06f).coerceAtLeast(1.5f)
    for (i in snap.arrows.indices) {
        val arrow = snap.arrows[i]
        val center = Offset(border + arrow.sx * tileSize * 0.5f, border + arrow.sy * tileSize * 0.5f)
        val delta = Offset(arrow.dotX - arrow.sx, arrow.dotY - arrow.sy)
        val length = delta.getDistance()
        if (length == 0f) continue
        val direction = delta / length
        val shaft = direction * (tileSize * 0.25f)
        val tip = center + shaft
        val head = direction * (tileSize * 0.135f)
        val wing = Offset(-head.y, head.x)
        val color = if (arrow.dragging) theme.accent else theme.indigo
        drawLine(color, center - shaft, tip, arrowWidth, StrokeCap.Round)
        drawLine(color, tip, tip - head + wing, arrowWidth, StrokeCap.Round)
        drawLine(color, tip, tip - head - wing, arrowWidth, StrokeCap.Round)
    }
}
