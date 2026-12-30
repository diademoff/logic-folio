package com.logicfolio.app.board.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.logicfolio.app.board.NativeBoardAnimator
import com.logicfolio.app.theme.BoardVisualTheme
import name.boyle.chris.sgtpuzzles.engine.BridgesSnapshot
import name.boyle.chris.sgtpuzzles.engine.NetSnapshot

internal fun DrawScope.drawNetBoard(
    snap: NetSnapshot,
    tileSize: Float,
    theme: BoardVisualTheme,
    anim: NativeBoardAnimator,
    nowMs: Long,
) {
    val offset = 4f
    val boardW = snap.width * tileSize
    val boardH = snap.height * tileSize
    val cardRadius = CornerRadius(tileSize * 0.22f, tileSize * 0.22f)

    drawRoundRect(
        color = theme.boardShadow,
        topLeft = Offset(offset, offset + tileSize * 0.06f),
        size = Size(boardW, boardH),
        cornerRadius = cardRadius,
    )
    drawRoundRect(
        color = theme.tileWell,
        topLeft = Offset(offset, offset),
        size = Size(boardW, boardH),
        cornerRadius = cardRadius,
    )

    val pressed = anim.pressedGamePos
    val gap = (tileSize * 0.05f).coerceAtLeast(1.5f)
    val tileRadius = CornerRadius(tileSize * 0.16f, tileSize * 0.16f)
    val wireW = (tileSize * 0.13f).coerceAtLeast(4f)
    val glowW = wireW * 2.0f
    val maxDiag = snap.width + snap.height
    val sourcePulse = anim.netSourcePulse(nowMs)
    val normalTileStroke = BoardStrokeCache.stroke((tileSize * 0.025f).coerceAtLeast(1f))
    val cursorTileStroke = BoardStrokeCache.stroke((tileSize * 0.045f).coerceAtLeast(1.5f))
    val endpointStroke = BoardStrokeCache.stroke(wireW * 0.55f)

    for (gy in 0 until snap.height) {
        for (gx in 0 until snap.width) {
            // Map display grid (gx, gy) back to logical tile when wrapping shifts orgX/orgY
            val sx = (gx + snap.orgX) % snap.width
            val sy = (gy + snap.orgY) % snap.height
            val idx = sy * snap.width + sx

            val bx = offset + gx * tileSize
            val by = offset + gy * tileSize
            val cx = bx + tileSize * 0.5f
            val cy = by + tileSize * 0.5f

            val isPressed = pressed != null &&
                pressed.x >= bx && pressed.x < bx + tileSize &&
                pressed.y >= by && pressed.y < by + tileSize

            val winScale = anim.winWaveScale(gx + gy, maxDiag, nowMs)
            val s = (if (isPressed) 0.93f else 1f) * winScale
            val inset = gap + tileSize * (1f - s) * 0.5f
            val size = (tileSize - inset * 2f).coerceAtLeast(4f)
            val tl = Offset(bx + inset, by + inset)

            val locked = snap.locked[idx]
            val powered = snap.powered[idx]
            val errors = snap.errorWires[idx]
            val cursor = snap.cursorIndex == idx

            // Tile body
            drawRoundRect(
                color = if (locked) theme.tileLocked else theme.boardCard,
                topLeft = tl,
                size = Size(size, size),
                cornerRadius = tileRadius,
            )
            drawRoundRect(
                color = when {
                    cursor -> theme.indigo
                    locked -> theme.gridLineStrong.copy(alpha = 0.45f)
                    else -> theme.gridLine.copy(alpha = 0.65f)
                },
                topLeft = tl,
                size = Size(size, size),
                cornerRadius = tileRadius,
                style = if (cursor) cursorTileStroke else normalTileStroke,
            )

            // Subtle corner lock pins
            if (locked) {
                val pinR = tileSize * 0.042f
                val pinOff = tileSize * 0.14f
                drawCircle(theme.inkMuted.copy(alpha = 0.6f), pinR, Offset(bx + pinOff, by + pinOff))
                drawCircle(theme.inkMuted.copy(alpha = 0.6f), pinR, Offset(bx + tileSize - pinOff, by + tileSize - pinOff))
            }

            // Rotating wires with real spring 90-degree rotation!
            val mask = snap.wires[idx]
            val angleDeg = anim.netAngleOffsetDeg(idx, nowMs)
            val wireColor = when {
                errors != 0 && errors == mask -> theme.error
                powered -> theme.indigo
                else -> theme.inkMuted
            }
            val reach = tileSize * 0.50f
            val isEndpoint = Integer.bitCount(mask) == 1
            val isSource = sx == snap.sourceX && sy == snap.sourceY

            rotate(degrees = angleDeg, pivot = Offset(cx, cy)) {
                fun drawArm(direction: Int, dx: Float, dy: Float) {
                    val end = Offset(cx + dx * reach, cy + dy * reach)
                    val wrong = errors and direction != 0
                    if (powered && !wrong) {
                        drawLine(theme.indigoSoft.copy(alpha = 0.8f), Offset(cx, cy), end, glowW, StrokeCap.Butt)
                    } else if (wrong) {
                        // Colorblind-safe contrasting halo marks looping/conflicting arms without obscuring core ink.
                        drawLine(theme.boardCard, Offset(cx, cy), end, wireW * 1.48f, StrokeCap.Butt)
                    }
                    drawLine(if (wrong) theme.error else wireColor, Offset(cx, cy), end, wireW, StrokeCap.Butt)
                }
                if ((mask and 0x01) != 0) drawArm(0x01, +1f, 0f) // R
                if ((mask and 0x02) != 0) drawArm(0x02, 0f, -1f) // U
                if ((mask and 0x04) != 0) drawArm(0x04, -1f, 0f) // L
                if ((mask and 0x08) != 0) drawArm(0x08, 0f, +1f) // D

                if (isSource) {
                    val r = tileSize * 0.24f
                    drawCircle(theme.accentSoft.copy(alpha = 0.7f * sourcePulse), r * 1.45f, Offset(cx, cy))
                    drawRoundRect(
                        color = theme.accent,
                        topLeft = Offset(cx - r, cy - r),
                        size = Size(r * 2f, r * 2f),
                        cornerRadius = CornerRadius(r * 0.45f, r * 0.45f),
                    )
                    drawCircle(theme.boardCard, r * 0.36f, Offset(cx, cy))
                } else if (isEndpoint) {
                    val r = tileSize * 0.19f
                    if (powered) {
                        drawCircle(theme.indigoSoft, r * 1.45f, Offset(cx, cy))
                    }
                    drawCircle(if (powered) theme.indigo else theme.tileRaised, r, Offset(cx, cy))
                    drawCircle(wireColor, r, Offset(cx, cy), style = endpointStroke)
                } else if (mask != 0) {
                    drawCircle(wireColor, wireW * 0.55f, Offset(cx, cy))
                }
            }

            // Crisp red barriers on tile edges
            val bar = snap.barriers[idx]
            val barW = (tileSize * 0.08f).coerceAtLeast(3f)
            if ((bar and 0x01) != 0) drawLine(theme.accent, Offset(bx + tileSize, by + gap), Offset(bx + tileSize, by + tileSize - gap), barW, StrokeCap.Round)
            if ((bar and 0x02) != 0) drawLine(theme.accent, Offset(bx + gap, by), Offset(bx + tileSize - gap, by), barW, StrokeCap.Round)
            if ((bar and 0x04) != 0) drawLine(theme.accent, Offset(bx, by + gap), Offset(bx, by + tileSize - gap), barW, StrokeCap.Round)
            if ((bar and 0x08) != 0) drawLine(theme.accent, Offset(bx + gap, by + tileSize), Offset(bx + tileSize - gap, by + tileSize), barW, StrokeCap.Round)
        }
    }
}

internal fun DrawScope.drawBridgesBoard(
    snap: BridgesSnapshot,
    tileSize: Float,
    theme: BoardVisualTheme,
    anim: NativeBoardAnimator,
    textPainter: BoardTextPainter,
    nowMs: Long,
) {
    val border = tileSize * 0.5f
    val boardW = snap.width * tileSize
    val boardH = snap.height * tileSize
    val cardRadius = CornerRadius(tileSize * 0.24f, tileSize * 0.24f)

    drawRoundRect(
        color = theme.boardShadow,
        topLeft = Offset(border * 0.5f, border * 0.5f + tileSize * 0.06f),
        size = Size(boardW + border, boardH + border),
        cornerRadius = cardRadius,
    )
    drawRoundRect(
        color = theme.boardCard,
        topLeft = Offset(border * 0.5f, border * 0.5f),
        size = Size(boardW + border, boardH + border),
        cornerRadius = cardRadius,
    )

    fun centerOf(gx: Int, gy: Int): Offset =
        Offset(border + (gx + 0.5f) * tileSize, border + (gy + 0.5f) * tileSize)

    // Subtle archipelago coordinate dots
    val dotR = (tileSize * 0.035f).coerceAtLeast(1.5f)
    for (y in 0 until snap.height) {
        for (x in 0 until snap.width) {
            drawCircle(theme.gridLine.copy(alpha = 0.65f), dotR, centerOf(x, y))
        }
    }

    fun drawCross(center: Offset) {
        val arm = tileSize * 0.09f
        val weight = (tileSize * 0.055f).coerceAtLeast(1.5f)
        val down = Offset(arm, arm)
        val up = Offset(arm, -arm)
        drawLine(theme.inkMuted, center - down, center + down, weight, StrokeCap.Round)
        drawLine(theme.inkMuted, center - up, center + up, weight, StrokeCap.Round)
    }

    val bridgeW = (tileSize * 0.095f).coerceAtLeast(3.5f)
    for (seg in snap.bridges) {
        val a = centerOf(seg.x1, seg.y1)
        val b = centerOf(seg.x2, seg.y2)
        val horiz = seg.y1 == seg.y2
        if (seg.count == 0) {
            // A cross near each island leaves the perpendicular route readable.
            val inset = if (horiz) Offset(tileSize * 0.6f, 0f) else Offset(0f, tileSize * 0.6f)
            drawCross(a + inset)
            drawCross(b - inset)
            continue
        }
        val key = NativeBoardAnimator.bridgeKey(seg.x1, seg.y1, seg.x2, seg.y2)
        val p = anim.edgeProgress(key, nowMs)
        val curB = Offset(a.x + (b.x - a.x) * p, a.y + (b.y - a.y) * p)
        val col = if (seg.isError) theme.error else theme.indigo
        if (seg.count == 1) {
            drawLine(col, a, curB, bridgeW, StrokeCap.Round)
        } else {
            val spacing = tileSize * when (seg.count) {
                2 -> 0.23f
                3 -> 0.18f
                else -> 0.15f
            }
            val weight = if (seg.count == 2) bridgeW * 0.85f else tileSize * 0.075f
            for (i in 0 until seg.count) {
                val distance = (i - (seg.count - 1) * 0.5f) * spacing
                val offset = if (horiz) Offset(0f, distance) else Offset(distance, 0f)
                drawLine(col, a + offset, curB + offset, weight, StrokeCap.Round)
            }
        }
    }

    // Elastic live bridge preview while finger drags!
    if (snap.dragging && snap.dragSrcX >= 0 && snap.dragSrcY >= 0) {
        val start = centerOf(snap.dragSrcX, snap.dragSrcY)
        val target = if (snap.dragDstX >= 0 && snap.dragDstY >= 0) {
            centerOf(snap.dragDstX, snap.dragDstY)
        } else {
            anim.liveDragGamePos ?: start
        }
        val previewCol = if (snap.dragIsNoLine) theme.error.copy(alpha = 0.7f) else theme.accent
        drawLine(previewCol.copy(alpha = 0.35f), start, target, bridgeW * 2.2f, StrokeCap.Round)
        drawLine(previewCol, start, target, bridgeW * 1.1f, StrokeCap.Round)
    }

    // Islands drawn on top of bridges
    val radius = tileSize * 0.39f
    val maxDiag = snap.width + snap.height
    val strokeW = (tileSize * 0.055f).coerceAtLeast(2f)
    val islandStroke = BoardStrokeCache.stroke(strokeW)
    val markedStroke = BoardStrokeCache.stroke(strokeW * 0.6f)

    snap.islands.forEachIndexed { idx, isl ->
        val c = centerOf(isl.x, isl.y)
        val isDragSource = snap.dragging && isl.x == snap.dragSrcX && isl.y == snap.dragSrcY
        val isDragTarget = snap.dragging && isl.x == snap.dragDstX && isl.y == snap.dragDstY
        val sat = isl.current == isl.target && !isl.isError
        val pop = anim.cellPopScale(idx, nowMs) * anim.winWaveScale(isl.x + isl.y, maxDiag, nowMs)
        val r = radius * pop * (if (isDragSource || isDragTarget) 1.08f else 1f)

        drawCircle(theme.tileShadow, r, Offset(c.x, c.y + tileSize * 0.05f))
        val fill = when {
            isl.isError -> theme.errorSoft
            isDragSource || isDragTarget -> theme.accentSoft
            sat || isl.marked -> theme.sageSoft
            else -> theme.tileRaisedTop
        }
        val outline = when {
            isl.isError -> theme.error
            isDragSource || isDragTarget -> theme.accent
            sat || isl.marked -> theme.sage
            else -> theme.ink
        }
        drawCircle(fill, r, c)
        drawCircle(outline, r, c, style = islandStroke)
        if (isl.marked) {
            drawCircle(outline, r + tileSize * 0.075f, c, style = markedStroke)
        }
        if (isl.isError) {
            val warning = c + Offset(r * 0.72f, -r * 0.72f)
            drawCircle(theme.error, r * 0.36f, warning)
            textPainter.drawCentered(this, "!", warning.x, warning.y, r * 0.55f, theme.boardCard)
        }

        val textCol = when {
            isl.isError -> theme.error
            sat || isl.marked -> theme.sage
            else -> theme.ink
        }
        textPainter.drawCentered(this, BoardTextPainter.smallInt(isl.target), c.x, c.y, tileSize * 0.48f * pop, textCol)
    }
}
