package com.logicfolio.app.session

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.Game
import name.boyle.chris.sgtpuzzles.engine.Grid
import name.boyle.chris.sgtpuzzles.engine.Loopy
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.Mosaic
import name.boyle.chris.sgtpuzzles.engine.MoveResult
import name.boyle.chris.sgtpuzzles.engine.Palisade
import name.boyle.chris.sgtpuzzles.engine.SpokenBoard

/** A stroke owns its button and visits each cell or edge at most once. */
internal class PaintStroke(
    private val game: Game,
    private val midend: Midend,
    private val button: Int,
    private val tileSize: Int,
    spoken: SpokenBoard? = null,
) {
    private val release = button + (Buttons.LEFT_RELEASE - Buttons.LEFT_BUTTON)
    private val visited = HashSet<Int>()
    private val loopy = (midend.state as? Loopy.State)?.grid
    private val fence = if (game === Palisade) Palisade.Ui() else null
    private val size = game.computeSize(midend.params, midend.ui, tileSize)
    private val cells = if (loopy == null && fence == null) {
        val board = spoken ?: game.spokenBoard(midend.state, midend.ui, tileSize)
        // Mosaic draws one pixel above and left of the pointer grid.
        CellGrid(board, if (game === Mosaic) 1 else 0)
    } else null
    private var lastX = 0f
    private var lastY = 0f

    fun line(x: Float, y: Float) = line(lastX, lastY, x, y)

    /** True when the segment reaches a previously unvisited cell or edge. */
    fun line(x0: Float, y0: Float, x1: Float, y1: Float): Boolean {
        if (!x0.isFinite() || !y0.isFinite() || !x1.isFinite() || !y1.isFinite()) return false
        lastX = x1
        lastY = y1
        val before = visited.size
        if (cells != null) {
            cells.walk(x0, y0, x1, y1) { id, x, y -> paint(id, x, y) }
        } else {
            traceEdges(x0, y0, x1, y1)
        }
        return visited.size != before
    }

    private fun paint(id: Int, x: Int, y: Int) {
        if (!visited.add(id) || midend.status() != 0) return
        midend.processKey(x, y, button, tileSize)
        midend.processKey(x, y, release, tileSize)
    }

    private fun edgeAt(x: Int, y: Int): Int? {
        if (loopy != null) {
            val gx = (x - tileSize / 2) * loopy.tileSize / tileSize + loopy.lowestX
            val gy = (y - tileSize / 2) * loopy.tileSize / tileSize + loopy.lowestY
            return Grid.nearestEdge(loopy, gx, gy)?.index
        }
        // Palisade reports the same half-grid position on both sides of a fence.
        val probe = fence ?: return null
        val state = midend.state as Palisade.State
        if (game.interpretMove(state, probe, x, y, button, tileSize) !is MoveResult.Move) return null
        return probe.y * (2 * state.width + 1) + probe.x
    }

    private fun traceEdges(x0: Float, y0: Float, x1: Float, y1: Float) {
        val dx = x1.toDouble() - x0
        val dy = y1.toDouble() - y0
        var start = 0.0
        var end = 1.0
        // Clip the segment before sampling so off-board movement costs no extra steps.
        fun clip(origin: Float, delta: Double, limit: Int): Boolean {
            if (delta == 0.0) return origin >= 0f && origin < limit
            val a = -origin / delta
            val b = (limit.toDouble() - origin) / delta
            start = maxOf(start, minOf(a, b))
            end = minOf(end, maxOf(a, b))
            return start <= end
        }
        if (!clip(x0, dx, size.width) || !clip(y0, dy, size.height)) return
        val steps = ceil(hypot(dx, dy) * (end - start) * 4 / tileSize).toInt().coerceAtLeast(1)
        for (i in 0..steps) {
            if (midend.status() != 0) break
            val t = start + (end - start) * i / steps
            val x = (x0 + dx * t).toInt()
            val y = (y0 + dy * t).toInt()
            if (x !in 0 until size.width || y !in 0 until size.height) continue
            paint(edgeAt(x, y) ?: continue, x, y)
        }
    }
}

/** One anchor defines the regular grid even when accessibility exposes only the cursor. */
private class CellGrid(board: SpokenBoard, offset: Int) {
    private val anchor = board.units.first { it.row > 0 && it.column > 0 }
    private val columns = board.columns
    private val rows = board.rows
    private val tile = anchor.width
    private val left = anchor.left - (anchor.column - 1) * tile + offset
    private val top = anchor.top - (anchor.row - 1) * tile + offset

    // Keep one sentinel cell on each side so a stroke can leave and reenter the grid.
    private fun column(x: Float) = floor((x - left) / tile).toInt().coerceIn(-1, columns)
    private fun row(y: Float) = floor((y - top) / tile).toInt().coerceIn(-1, rows)

    fun walk(x0: Float, y0: Float, x1: Float, y1: Float, visit: (Int, Int, Int) -> Unit) {
        var x = column(x0)
        var y = row(y0)
        val endX = column(x1)
        val endY = row(y1)
        val sx = endX.compareTo(x)
        val sy = endY.compareTo(y)
        val dx = x1.toDouble() - x0
        val dy = y1.toDouble() - y0
        while (true) {
            if (x in 0 until columns && y in 0 until rows) {
                visit(y * columns + x, left + x * tile + tile / 2, top + y * tile + tile / 2)
            }
            if (x == endX && y == endY) return
            // Cross both boundaries at an exact corner. Each step advances at least one axis.
            val tx = if (x == endX) Double.POSITIVE_INFINITY
            else (left + (x + maxOf(sx, 0)) * tile - x0.toDouble()) / dx
            val ty = if (y == endY) Double.POSITIVE_INFINITY
            else (top + (y + maxOf(sy, 0)) * tile - y0.toDouble()) / dy
            if (tx <= ty) x += sx
            if (ty <= tx) y += sy
        }
    }
}
