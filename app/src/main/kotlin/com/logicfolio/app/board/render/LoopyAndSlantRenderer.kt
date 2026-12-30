package com.logicfolio.app.board.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.logicfolio.app.board.NativeBoardAnimator
import com.logicfolio.app.theme.BoardVisualTheme
import name.boyle.chris.sgtpuzzles.engine.LoopySnapshot
import name.boyle.chris.sgtpuzzles.engine.SlantSnapshot

internal fun DrawScope.drawLoopyBoard(
    snap: LoopySnapshot,
    boardW: Float,
    boardH: Float,
    tileSize: Float,
    theme: BoardVisualTheme,
    anim: NativeBoardAnimator,
    textPainter: BoardTextPainter,
    nowMs: Long,
) {
    val cardRadius = CornerRadius(tileSize * 0.24f, tileSize * 0.24f)
    val margin = tileSize * 0.16f

    drawRoundRect(
        color = theme.boardShadow,
        topLeft = Offset(margin, margin + tileSize * 0.06f),
        size = Size((boardW - margin * 2f).coerceAtLeast(1f), (boardH - margin * 2f).coerceAtLeast(1f)),
        cornerRadius = cardRadius,
    )
    drawRoundRect(
        color = theme.boardCard,
        topLeft = Offset(margin, margin),
        size = Size((boardW - margin * 2f).coerceAtLeast(1f), (boardH - margin * 2f).coerceAtLeast(1f)),
        cornerRadius = cardRadius,
    )

    val faintDash = BoardStrokeCache.dash(tileSize * 0.08f, tileSize * 0.09f)
    val faintW = (tileSize * 0.04f).coerceAtLeast(1.5f)
    val lineW = (tileSize * 0.115f).coerceAtLeast(4f)
    val crossSize = tileSize * 0.11f

    // 1. Unknown faint edges & crossed-out marks first
    for (edge in snap.edges) {
        when (edge.state) {
            1 -> { // LINE_UNKNOWN
                drawLine(
                    color = theme.gridLine.copy(alpha = 0.85f),
                    start = Offset(edge.x1, edge.y1),
                    end = Offset(edge.x2, edge.y2),
                    strokeWidth = faintW,
                    cap = StrokeCap.Round,
                    pathEffect = faintDash,
                )
            }
            2 -> { // LINE_NO (crossed out)
                val p = anim.edgeProgress(edge.index, nowMs)
                val mx = (edge.x1 + edge.x2) * 0.5f
                val my = (edge.y1 + edge.y2) * 0.5f
                val d = crossSize * p
                val cw = (tileSize * 0.055f).coerceAtLeast(2f)
                drawLine(theme.inkMuted.copy(alpha = 0.72f), Offset(mx - d, my - d), Offset(mx + d, my + d), cw, StrokeCap.Round)
                drawLine(theme.inkMuted.copy(alpha = 0.72f), Offset(mx + d, my - d), Offset(mx - d, my + d), cw, StrokeCap.Round)
            }
        }
    }

    // 2. Active drawn loop segments with smooth ink draw-in
    for (edge in snap.edges) {
        if (edge.state != 0) continue
        val p = anim.edgeProgress(edge.index, nowMs)
        val mx = (edge.x1 + edge.x2) * 0.5f
        val my = (edge.y1 + edge.y2) * 0.5f
        val ax = mx + (edge.x1 - mx) * p
        val ay = my + (edge.y1 - my) * p
        val bx = mx + (edge.x2 - mx) * p
        val by = my + (edge.y2 - my) * p
        val col = when {
            edge.isError -> theme.error
            snap.completed -> theme.sage
            else -> theme.ink
        }
        if (snap.completed) {
            drawLine(theme.sageSoft, Offset(ax, ay), Offset(bx, by), lineW * 2.0f, StrokeCap.Round)
        }
        drawLine(col, Offset(ax, ay), Offset(bx, by), lineW, StrokeCap.Round)
        if (edge.isError) {
            // Colorblind-safe inner dashed core distinguishes conflicting loop edges without color alone.
            drawLine(theme.boardCard, Offset(ax, ay), Offset(bx, by), lineW * 0.34f, StrokeCap.Round, faintDash)
        }
    }

    // 3. Crisp vertex dots
    val dotR = (tileSize * 0.075f).coerceAtLeast(2.5f)
    var i = 0
    while (i + 1 < snap.dotCoords.size) {
        drawCircle(theme.ink, dotR, Offset(snap.dotCoords[i], snap.dotCoords[i + 1]))
        i += 2
    }

    // 4. Face clues (dimmed softly when satisfied!)
    val faceErrStroke = BoardStrokeCache.stroke((tileSize * 0.045f).coerceAtLeast(1.8f))
    for (face in snap.faces) {
        if (face.clue < 0) continue
        val col = when {
            face.isError -> theme.error
            face.satisfied -> theme.sage.copy(alpha = 0.55f)
            else -> theme.ink
        }
        if (face.isError) {
            drawCircle(theme.error, tileSize * 0.31f, Offset(face.cx, face.cy), style = faceErrStroke)
        }
        textPainter.drawCentered(this, BoardTextPainter.smallInt(face.clue), face.cx, face.cy, tileSize * 0.50f, col)
    }
}

internal fun DrawScope.drawSlantBoard(
    snap: SlantSnapshot,
    tileSize: Float,
    theme: BoardVisualTheme,
    anim: NativeBoardAnimator,
    textPainter: BoardTextPainter,
    nowMs: Long,
) {
    val border = tileSize
    val boardW = snap.width * tileSize
    val boardH = snap.height * tileSize
    val cardRadius = CornerRadius(tileSize * 0.22f, tileSize * 0.22f)

    drawRoundRect(
        color = theme.boardShadow,
        topLeft = Offset(border - tileSize * 0.16f, border - tileSize * 0.16f + tileSize * 0.07f),
        size = Size(boardW + tileSize * 0.32f, boardH + tileSize * 0.32f),
        cornerRadius = cardRadius,
    )
    drawRoundRect(
        color = theme.boardCard,
        topLeft = Offset(border - tileSize * 0.16f, border - tileSize * 0.16f),
        size = Size(boardW + tileSize * 0.32f, boardH + tileSize * 0.32f),
        cornerRadius = cardRadius,
    )

    val pressed = anim.pressedGamePos
    val maxDiag = snap.width + snap.height

    // 1. Cell fills & press feedback
    for (y in 0 until snap.height) {
        for (x in 0 until snap.width) {
            val idx = y * snap.width + x
            val left = border + x * tileSize
            val top = border + y * tileSize
            val isPressed = pressed != null &&
                pressed.x >= left && pressed.x < left + tileSize &&
                pressed.y >= top && pressed.y < top + tileSize
            val fill = when {
                snap.cellLoopError[idx] -> theme.errorSoft
                isPressed -> theme.accentSoft.copy(alpha = 0.65f)
                snap.cells[idx] != 0 -> theme.tileWell.copy(alpha = 0.55f)
                else -> theme.boardCard
            }
            drawRect(fill, Offset(left, top), Size(tileSize, tileSize))
        }
    }

    // 2. Grid lines
    val gridW = (tileSize * 0.03f).coerceAtLeast(1.2f)
    for (x in 0..snap.width) {
        val px = border + x * tileSize
        drawLine(theme.gridLine, Offset(px, border), Offset(px, border + boardH), gridW)
    }
    for (y in 0..snap.height) {
        val py = border + y * tileSize
        drawLine(theme.gridLine, Offset(border, py), Offset(border + boardW, py), gridW)
    }

    // 3. Animated diagonals (\ and /) drawn smoothly across each tile
    val diagW = (tileSize * 0.095f).coerceAtLeast(3.5f)
    val pad = tileSize * 0.06f
    for (y in 0 until snap.height) {
        for (x in 0 until snap.width) {
            val idx = y * snap.width + x
            val v = snap.cells[idx]
            if (v == 0) continue
            val left = border + x * tileSize
            val top = border + y * tileSize
            val p = anim.cellStrokeProgress(idx, nowMs)
            val winScale = anim.winWaveScale(x + y, maxDiag, nowMs)
            val col = when {
                snap.cellLoopError[idx] -> theme.error
                v > 0 -> theme.indigo
                else -> theme.accent
            }
            val start = if (v > 0) Offset(left + pad, top + pad) else Offset(left + tileSize - pad, top + pad)
            val end = if (v > 0) Offset(left + tileSize - pad, top + tileSize - pad) else Offset(left + pad, top + tileSize - pad)
            val curEnd = Offset(start.x + (end.x - start.x) * p, start.y + (end.y - start.y) * p)
            drawLine(col, start, curEnd, diagW * winScale, StrokeCap.Round)
            if (snap.cellLoopError[idx]) {
                // Colorblind-safe inner highlight distinguishes loop-error diagonals from normal ones.
                drawLine(theme.boardCard, start, curEnd, diagW * 0.32f * winScale, StrokeCap.Round)
            }
        }
    }

    // 4. Crisp numbered node medallions (never obscured by diagonals!)
    val W = snap.width + 1
    val H = snap.height + 1
    val medR = tileSize * 0.25f
    val medStroke = BoardStrokeCache.stroke((tileSize * 0.045f).coerceAtLeast(1.8f))
    val medErrStroke = BoardStrokeCache.stroke((tileSize * 0.075f).coerceAtLeast(2.6f))
    for (cy in 0 until H) {
        for (cx in 0 until W) {
            val idx = cy * W + cx
            val clue = snap.clues[idx]
            if (clue < 0) continue
            val px = border + cx * tileSize
            val py = border + cy * tileSize
            val fill = when {
                snap.clueError[idx] -> theme.errorSoft
                snap.clueDone[idx] -> theme.sageSoft
                else -> theme.boardCard
            }
            val stroke = when {
                snap.clueError[idx] -> theme.error
                snap.clueDone[idx] -> theme.sage
                else -> theme.ink
            }
            drawCircle(fill, medR, Offset(px, py))
            drawCircle(stroke, medR, Offset(px, py), style = if (snap.clueError[idx]) medErrStroke else medStroke)
            textPainter.drawCentered(this, BoardTextPainter.smallInt(clue), px, py, tileSize * 0.34f, stroke)
        }
    }
}
