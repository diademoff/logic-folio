package com.logicfolio.app.board.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.logicfolio.app.board.NativeBoardAnimator
import com.logicfolio.app.theme.BoardVisualTheme
import name.boyle.chris.sgtpuzzles.engine.FloodSnapshot

/**
 * 120 FPS pure-vector Flood ("Потоп") renderer with liquid merged color pools,
 * BFS flood-wave choreography radiating from the top-left origin, and zero zoom flicker.
 */
internal fun DrawScope.drawFloodBoard(
    snap: FloodSnapshot,
    tileSize: Float,
    theme: BoardVisualTheme,
    anim: NativeBoardAnimator,
    nowMs: Long,
) {
    val border = tileSize * 0.5f
    val boardW = snap.width * tileSize
    val boardH = snap.height * tileSize
    val pad = tileSize * 0.16f
    val trayR = CornerRadius(tileSize * 0.28f, tileSize * 0.28f)

    // Elevated folio tray framing the liquid flood pool
    drawRoundRect(
        color = theme.boardShadow,
        topLeft = Offset(border - pad, border - pad + tileSize * 0.08f),
        size = Size(boardW + pad * 2f, boardH + pad * 2f),
        cornerRadius = trayR,
    )
    drawRoundRect(
        color = theme.tileWell,
        topLeft = Offset(border - pad, border - pad),
        size = Size(boardW + pad * 2f, boardH + pad * 2f),
        cornerRadius = trayR,
    )

    val palette = theme.floodColors
    val pressed = anim.pressedGamePos
    val maxDiag = snap.width + snap.height
    val seam = (tileSize * 0.045f).coerceAtLeast(1f)
    val tileR = CornerRadius(tileSize * 0.16f, tileSize * 0.16f)
    val solnStroke = BoardStrokeCache.stroke((tileSize * 0.08f).coerceAtLeast(2.5f))

    // Pass 1: draw seamless merged bridges between adjacent identical-color tiles so each flood
    // region reads as one continuous liquid pool rather than 144 noisy isolated squares.
    for (y in 0 until snap.height) {
        for (x in 0 until snap.width) {
            val idx = y * snap.width + x
            val cIdx = anim.effectiveFloodColor(idx, snap.grid[idx], nowMs)
            val col = palette[cIdx.coerceIn(0, palette.lastIndex)]
            val bx = border + x * tileSize
            val by = border + y * tileSize

            if (x + 1 < snap.width) {
                val rightCol = anim.effectiveFloodColor(idx + 1, snap.grid[idx + 1], nowMs)
                if (rightCol == cIdx) {
                    drawRect(
                        color = col,
                        topLeft = Offset(bx + tileSize * 0.5f, by + seam),
                        size = Size(tileSize, tileSize - seam * 2f),
                    )
                }
            }
            if (y + 1 < snap.height) {
                val downCol = anim.effectiveFloodColor(idx + snap.width, snap.grid[idx + snap.width], nowMs)
                if (downCol == cIdx) {
                    drawRect(
                        color = col,
                        topLeft = Offset(bx + seam, by + tileSize * 0.5f),
                        size = Size(tileSize - seam * 2f, tileSize),
                    )
                }
            }
            // Fill interior 2x2 junction when all 4 corners share the same color
            if (x + 1 < snap.width && y + 1 < snap.height) {
                val rCol = anim.effectiveFloodColor(idx + 1, snap.grid[idx + 1], nowMs)
                val dCol = anim.effectiveFloodColor(idx + snap.width, snap.grid[idx + snap.width], nowMs)
                val drCol = anim.effectiveFloodColor(idx + snap.width + 1, snap.grid[idx + snap.width + 1], nowMs)
                if (rCol == cIdx && dCol == cIdx && drCol == cIdx) {
                    drawRect(
                        color = col,
                        topLeft = Offset(bx + tileSize * 0.5f, by + tileSize * 0.5f),
                        size = Size(tileSize, tileSize),
                    )
                }
            }
        }
    }

    // Pass 2: draw crisp individual rounded tiles with BFS wave scale & tactile press feedback
    for (y in 0 until snap.height) {
        for (x in 0 until snap.width) {
            val idx = y * snap.width + x
            val cIdx = anim.effectiveFloodColor(idx, snap.grid[idx], nowMs)
            val col = palette[cIdx.coerceIn(0, palette.lastIndex)]
            val bx = border + x * tileSize
            val by = border + y * tileSize

            val isPressed = pressed != null &&
                pressed.x >= bx && pressed.x < bx + tileSize &&
                pressed.y >= by && pressed.y < by + tileSize

            val popScale = anim.cellPopScale(idx, nowMs) * anim.winWaveScale(x + y, maxDiag, nowMs)
            val pressScale = if (isPressed) 0.90f else 1f
            val s = popScale * pressScale
            val inset = seam + tileSize * (1f - s) * 0.5f
            val sz = (tileSize - inset * 2f).coerceAtLeast(4f)
            val tl = Offset(bx + inset, by + inset)

            drawRoundRect(
                color = col,
                topLeft = tl,
                size = Size(sz, sz),
                cornerRadius = tileR,
            )
        }
    }

    // Pass 3: contiguous horizontal-run upper ceramic sheen & markers drawn ABOVE all opaque tiles
    // so later tiles never occlude the merged run highlight, using stable `seam` bounds.
    val sheenColor = Color.White.copy(alpha = if (theme.isDark) 0.10f else 0.18f)
    val baseSz = (tileSize - seam * 2f).coerceAtLeast(4f)
    val sheenH = baseSz * 0.22f
    for (y in 0 until snap.height) {
        for (x in 0 until snap.width) {
            val idx = y * snap.width + x
            val cIdx = anim.effectiveFloodColor(idx, snap.grid[idx], nowMs)
            val bx = border + x * tileSize
            val by = border + y * tileSize

            val sameAbove = y > 0 && anim.effectiveFloodColor(idx - snap.width, snap.grid[idx - snap.width], nowMs) == cIdx
            val sameLeft = x > 0 &&
                anim.effectiveFloodColor(idx - 1, snap.grid[idx - 1], nowMs) == cIdx &&
                !(y > 0 && anim.effectiveFloodColor(idx - 1 - snap.width, snap.grid[idx - 1 - snap.width], nowMs) == cIdx)
            if (!sameAbove && !sameLeft) {
                var runEnd = x + 1
                while (runEnd < snap.width) {
                    val rIdx = y * snap.width + runEnd
                    val rCol = anim.effectiveFloodColor(rIdx, snap.grid[rIdx], nowMs)
                    val rAbove = y > 0 && anim.effectiveFloodColor(rIdx - snap.width, snap.grid[rIdx - snap.width], nowMs) == cIdx
                    if (rCol != cIdx || rAbove) break
                    runEnd++
                }
                val runW = ((runEnd - x) * tileSize - seam * 2f).coerceAtLeast(baseSz)
                drawRoundRect(
                    color = sheenColor,
                    topLeft = Offset(bx + seam, by + seam),
                    size = Size(runW, sheenH),
                    cornerRadius = tileR,
                )
            }

            // Origin dot marker at (0, 0) so players immediately read the flood source
            if (x == 0 && y == 0) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.86f),
                    radius = tileSize * 0.12f,
                    center = Offset(bx + tileSize * 0.5f, by + tileSize * 0.5f),
                )
            }

            // Guided solution indicator ring on settled tiles directly adjacent to the BFS-flooded region
            if (snap.solnNextColour == cIdx && cIdx == snap.grid[idx] && !snap.completed && !snap.flooded[idx]) {
                val adjFlood = (x > 0 && snap.flooded[idx - 1]) ||
                    (x + 1 < snap.width && snap.flooded[idx + 1]) ||
                    (y > 0 && snap.flooded[idx - snap.width]) ||
                    (y + 1 < snap.height && snap.flooded[idx + snap.width])
                if (adjFlood) {
                    drawCircle(
                        color = theme.ink.copy(alpha = 0.78f),
                        radius = tileSize * 0.18f,
                        center = Offset(bx + tileSize * 0.5f, by + tileSize * 0.5f),
                        style = solnStroke,
                    )
                }
            }
        }
    }

    // Keyboard/focus cursor ring when visible
    if (snap.cursorVisible && snap.cursorX in 0 until snap.width && snap.cursorY in 0 until snap.height) {
        drawRoundRect(
            color = theme.ink,
            topLeft = Offset(border + snap.cursorX * tileSize + seam, border + snap.cursorY * tileSize + seam),
            size = Size(tileSize - seam * 2f, tileSize - seam * 2f),
            cornerRadius = tileR,
            style = solnStroke,
        )
    }
}
