package com.logicfolio.app.session

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.Game
import name.boyle.chris.sgtpuzzles.engine.Grid
import name.boyle.chris.sgtpuzzles.engine.Loopy
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.Mosaic
import name.boyle.chris.sgtpuzzles.engine.Palisade
import name.boyle.chris.sgtpuzzles.engine.SpokenBoard

/** A stroke owns its button and visits each cell or edge at most once. */
internal class PaintStroke(
    game: Game,
    private val midend: Midend,
    private val button: Int,
    private val tileSize: Int,
    spoken: SpokenBoard? = null,
) {
    private val release = button + (Buttons.LEFT_RELEASE - Buttons.LEFT_BUTTON)
    private val visited = HashSet<Int>()
    private val loopy = (midend.state as? Loopy.State)?.grid
    private val size = game.computeSize(midend.params, midend.ui, tileSize)
    private val cells = when {
        loopy != null -> null
        game === Palisade -> CellGrid.fences(midend.state as Palisade.State, tileSize)
        else -> {
            val board = spoken ?: game.spokenBoard(midend.state, midend.ui, tileSize)
            // Mosaic draws one pixel above and left of the pointer grid.
            CellGrid.cells(board, if (game === Mosaic) 1 else 0)
        }
    }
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

    private fun traceEdges(x0: Float, y0: Float, x1: Float, y1: Float) {
        val grid = loopy ?: return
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
            val gx = (x - tileSize / 2) * grid.tileSize / tileSize + grid.lowestX
            val gy = (y - tileSize / 2) * grid.tileSize / tileSize + grid.lowestY
            paint(Grid.nearestEdge(grid, gx, gy)?.index ?: continue, x, y)
        }
    }
}

private class CellGrid(
    private val columns: Int,
    private val rows: Int,
    private val tile: Double,
    private val left: Double,
    private val top: Double,
    private val fencesOnly: Boolean = false,
) {
    companion object {
        /** One anchor defines the grid even when accessibility exposes only the cursor. */
        fun cells(board: SpokenBoard, offset: Int): CellGrid {
            val anchor = board.units.first { it.row > 0 && it.column > 0 }
            val tile = anchor.width.toDouble()
            val left = anchor.left - (anchor.column - 1) * tile + offset
            val top = anchor.top - (anchor.row - 1) * tile + offset
            return CellGrid(board.columns, board.rows, tile, left, top)
        }

        /** On the half-grid, fence midpoints alternate with cell centers and vertices. */
        fun fences(state: Palisade.State, tileSize: Int): CellGrid {
            val step = tileSize / 2.0
            val origin = tileSize / 2 + step / 2
            return CellGrid(2 * state.width - 1, 2 * state.height - 1, step, origin, origin, fencesOnly = true)
        }
    }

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
        if (fencesOnly && dx == 0.0 && dy == 0.0) return

        fun emit(col: Int, row: Int) {
            if (col !in 0 until columns || row !in 0 until rows) return
            if (fencesOnly && (col + row) % 2 == 0) return
            visit(row * columns + col, (left + (col + 0.5) * tile).toInt(), (top + (row + 0.5) * tile).toInt())
        }

        // A short stroke can start or end near a vertex without crossing a fence midpoint.
        // Only a dominant axis can pick a side. A diagonal leaves the vertex alone.
        fun visitFenceEnd(col: Int, row: Int, px: Float, py: Float) {
            if (col % 2 == 0 || row % 2 == 0) return
            val ox = px - (left + (col + 0.5) * tile)
            val oy = py - (top + (row + 0.5) * tile)
            if (abs(dy) > abs(dx) && abs(oy) >= abs(ox)) emit(col, row + oy.compareTo(0.0))
            else if (abs(dx) > abs(dy) && abs(ox) >= abs(oy)) emit(col + ox.compareTo(0.0), row)
        }

        var entry = 0.0
        while (true) {
            val tx = if (x == endX) Double.POSITIVE_INFINITY
            else (left + (x + maxOf(sx, 0)) * tile - x0.toDouble()) / dx
            val ty = if (y == endY) Double.POSITIVE_INFINITY
            else (top + (y + maxOf(sy, 0)) * tile - y0.toDouble()) / dy
            val exit = minOf(tx, ty, 1.0)
            // At a boundary, use the box the stroke actually traverses for each endpoint.
            // A box touched only at a corner has no length along the stroke.
            if (!fencesOnly || entry < exit) {
                if (fencesOnly && entry == 0.0) visitFenceEnd(x, y, x0, y0)
                emit(x, y)
                if (fencesOnly && exit == 1.0) visitFenceEnd(x, y, x1, y1)
            }
            if (x == endX && y == endY) break
            entry = exit
            if (tx <= ty) x += sx
            if (ty <= tx) y += sy
        }
    }
}
