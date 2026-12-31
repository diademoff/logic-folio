package com.logicfolio.app.board

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import name.boyle.chris.sgtpuzzles.engine.BoardGeometry
import name.boyle.chris.sgtpuzzles.engine.Mines
import name.boyle.chris.sgtpuzzles.engine.Mosaic
import name.boyle.chris.sgtpuzzles.engine.SpokenUnit

/** Use the painted tray for the spotlight, excluding the engine's input margins. */
internal fun boardTray(backend: String, geometry: BoardGeometry): RoundRect {
    val tile = geometry.tileSize
    val w = geometry.width.toFloat()
    val h = geometry.height.toFloat()
    if (backend == Mosaic.backendName) {
        // The first grid line starts two pixels before the half-tile offset.
        val start = (tile / 2 - 2).coerceAtLeast(0).toFloat()
        val end = tile - tile / 2 + 1
        return RoundRect(start, start, w - end, h - end)
    }
    val inset = if (backend == Mines.backendName) 8f - tile * 0.14f else 0f
    return RoundRect(inset, inset, w - inset, h - inset, CornerRadius(tile * 0.24f))
}

internal inline fun DrawScope.drawGrid(backend: String, tray: RoundRect, draw: DrawScope.() -> Unit) {
    if (backend == Mosaic.backendName) clipRect(tray.left, tray.top, tray.right, tray.bottom, block = draw)
    else draw()
}

internal fun DrawScope.drawSpotlights(
    spots: List<SpokenUnit>,
    tray: RoundRect,
    ts: Float,
    floodTarget: Boolean,
    guide: Color,
    accent: Color,
    scrim: Color,
    ringStroke: Stroke,
    reusablePath: androidx.compose.ui.graphics.Path,
) {
    val spotGap = (ts * if (floodTarget) 0.085f else 0.055f).coerceAtLeast(2f)
    val outline = if (floodTarget) guide else accent.copy(alpha = 0.88f)
    val spotR = CornerRadius(ts * 0.18f, ts * 0.18f)
    reusablePath.rewind()
    reusablePath.fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
    reusablePath.addRoundRect(tray)
    for (u in spots) {
        reusablePath.addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                u.left + spotGap, u.top + spotGap,
                u.left + u.width - spotGap, u.top + u.height - spotGap, spotR,
            ),
        )
    }
    drawPath(path = reusablePath, color = scrim)
    for (u in spots) {
        drawRoundRect(
            outline, Offset(u.left + spotGap, u.top + spotGap),
            Size(u.width - spotGap * 2f, u.height - spotGap * 2f), spotR, ringStroke,
        )
    }
}
