package com.logicfolio.app.session

import com.logicfolio.app.board.SpokenBoardDiff
import kotlin.math.roundToInt
import name.boyle.chris.sgtpuzzles.engine.BoardColour
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.Cancellation
import name.boyle.chris.sgtpuzzles.engine.Filling
import name.boyle.chris.sgtpuzzles.engine.Flood
import name.boyle.chris.sgtpuzzles.engine.Game
import name.boyle.chris.sgtpuzzles.engine.Guess
import name.boyle.chris.sgtpuzzles.engine.Inertia
import name.boyle.chris.sgtpuzzles.engine.Keen
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.SPOKEN_WRONG
import name.boyle.chris.sgtpuzzles.engine.SgtpSave
import name.boyle.chris.sgtpuzzles.engine.Solo
import name.boyle.chris.sgtpuzzles.engine.SpokenBoard
import name.boyle.chris.sgtpuzzles.engine.SpokenUnit
import name.boyle.chris.sgtpuzzles.engine.Towers
import name.boyle.chris.sgtpuzzles.engine.Unequal
import name.boyle.chris.sgtpuzzles.engine.Untangle

/** A tap needs one target. A drag also needs a visible starting point. */
internal data class BoardHint(val target: SpokenUnit, val source: SpokenUnit? = null) {
    /** Showing the hint itself can change the available height. Keep the same board targets. */
    fun resized(before: SpokenBoard, after: SpokenBoard, oldTile: Int, newTile: Int): BoardHint {
        fun place(unit: SpokenUnit): SpokenUnit {
            val index = before.units.indexOfFirst {
                it.left == unit.left && it.top == unit.top && it.width == unit.width && it.height == unit.height
            }
            after.units.getOrNull(index)?.let { return it.copy(text = unit.text) }
            // An Untangle destination lies between the current vertices.
            val scale = newTile.toFloat() / oldTile
            return unit.copy(
                left = (unit.left * scale).roundToInt(),
                top = (unit.top * scale).roundToInt(),
                width = (unit.width * scale).roundToInt(),
                height = (unit.height * scale).roundToInt(),
            )
        }
        return BoardHint(place(target), source?.let(::place))
    }
}

/** Freeze the input before starting work so the worker never reads the live position. */
internal fun Midend.hintRequest(current: SpokenBoard, tileSize: Int): (Cancellation) -> BoardHint? {
    val conflict = current.units.firstOrNull { SPOKEN_WRONG in it.text }
    if (conflict != null) return { BoardHint(conflict) }
    val snapshot = serialise()
    val puzzle = game
    return { cancel -> computeNextHint(puzzle, snapshot, current, tileSize, cancel) }
}

internal class RouteTooLongException : IllegalArgumentException()

/** Run only on a private copy. A route can finish the grid after the last legal move. */
internal fun Midend.prepareSolution(cancel: Cancellation) {
    val current = state
    val hasRoute = current is Flood.State && current.soln != null ||
        current is Inertia.State && current.soln != null
    if (!hasRoute) solveAttempt(cancel)?.let { throw IllegalArgumentException(it) }
    val flood = state as? Flood.State ?: return
    val route = flood.soln ?: return
    if (route.moves.size - flood.solnpos > flood.movelimit - flood.moves) throw RouteTooLongException()
}

internal fun computeNextHint(
    game: Game,
    snapshot: SgtpSave,
    current: SpokenBoard,
    tileSize: Int,
    cancel: Cancellation,
): BoardHint? {
    val clone = Midend.fromSave(game, snapshot)
    val before = clone.state
    // Revealing the code clears the draft. Read it while the active row is still intact.
    if (before is Guess.State) return guessHint(before, clone.ui as Guess.Ui, current)
    clone.prepareSolution(cancel)
    return when (val solved = clone.state) {
        is Filling.State -> clone.digitHint(current, (before as Filling.State).board, solved.board)
        is Keen.State -> clone.digitHint(current, (before as Keen.State).grid, solved.grid)
        is Solo.State -> clone.digitHint(current, (before as Solo.State).grid, solved.grid)
        is Towers.State -> clone.digitHint(current, (before as Towers.State).grid, solved.grid)
        is Unequal.State -> clone.digitHint(current, (before as Unequal.State).nums, solved.nums)
        is Flood.State -> {
            val color = solved.soln?.moves?.getOrNull(solved.solnpos) ?: return null
            // Tapping any square of this color advances the flooded region.
            val target = current.units.getOrNull(solved.grid.indexOf(color)) ?: return null
            BoardHint(target.copy(text = BoardColour.entries[color].spokenName))
        }
        is Inertia.State -> {
            // Let the engine advance its route once. A tap at the landing square repeats that slide.
            clone.processKey(0, 0, Buttons.CURSOR_SELECT, tileSize)
            val next = clone.state as Inertia.State
            val target = current.units.singleOrNull { it.row == next.py + 1 && it.column == next.px + 1 }
                ?: return null
            val direction = target.actions.singleOrNull() ?: return null
            BoardHint(target.copy(text = direction.label))
        }
        is Untangle.State -> untangleHint(before as Untangle.State, solved, current, tileSize, cancel)
        else -> {
            val answer = game.spokenBoard(solved, clone.ui, tileSize)
            SpokenBoardDiff.diff(current, answer).changedUnits.firstOrNull()?.let { BoardHint(it) }
        }
    }
}

/** Show the actual keypad label, including letters on large grids. A clue stays on the board. */
private fun Midend.digitHint(board: SpokenBoard, before: IntArray, solved: IntArray): BoardHint? {
    val index = before.indices.firstOrNull { before[it] != solved[it] } ?: return null
    val target = board.units.getOrNull(index) ?: return null
    val key = game.requestKeys(currentParams).labels.getOrNull(solved[index] - 1) ?: return null
    return BoardHint(target.copy(text = key.name))
}

private fun guessHint(state: Guess.State, draft: Guess.Ui, board: SpokenBoard): BoardHint? {
    // Guess lists the palette first, then each row of pegs and finally the feedback buttons.
    val p = state.params
    val peg = state.solution.indices.firstOrNull { draft.currPegs[it] != state.solution[it] }
    if (peg == null) {
        val submit = board.units.getOrNull(p.ncolours + p.npegs * p.nguesses + state.nextGo) ?: return null
        val action = submit.actions.singleOrNull() ?: return null
        return BoardHint(submit.copy(text = action.label))
    }
    val color = state.solution[peg] - 1
    val source = board.units[color]
    val target = board.units[p.ncolours + p.npegs * state.nextGo + peg]
    return BoardHint(target.copy(text = BoardColour.entries[color].spokenName), source)
}

private fun untangleHint(
    current: Untangle.State,
    solved: Untangle.State,
    board: SpokenBoard,
    tileSize: Int,
    cancel: Cancellation,
): BoardHint? {
    // A vertex keeps its index when it moves. Its accessibility rectangle can be clamped
    // at the board edge, so center the arrow on the actual point in each position.
    fun Untangle.Point.pixelX() = (x * tileSize / d).toInt()
    fun Untangle.Point.pixelY() = (y * tileSize / d).toInt()
    fun SpokenUnit.at(point: Untangle.Point) = copy(
        left = point.pixelX() - width / 2,
        top = point.pixelY() - height / 2,
    )

    val occupied = current.pts.mapTo(mutableSetOf()) { it.pixelX() to it.pixelY() }
    val crossingCount = current.crosses.count { it }
    var blocked = -1
    var fallback: BoardHint? = null
    for (i in current.pts.indices) {
        cancel.check()
        val point = solved.pts[i]
        val x = point.pixelX()
        val y = point.pixelY()
        if (x !in 0 until current.w * tileSize || y !in 0 until current.h * tileSize) continue
        if ((x to y) in occupied) {
            val from = current.pts[i]
            if (blocked < 0 && (from.pixelX() != x || from.pixelY() != y)) blocked = i
            continue
        }
        val source = board.units[i].at(current.pts[i])
        val hint = BoardHint(source.at(point).copy(text = "Drag"), source)
        // Prefer a move that immediately removes crossings. A solution can also require
        // several vertices to move before an edge clears.
        val moved = Untangle.executeMove(current, "P$i:$x,$y/$tileSize") as? Untangle.State ?: continue
        if (moved.crosses.count { it } < crossingCount) return hint
        if (fallback == null) fallback = hint
    }
    if (fallback != null || blocked < 0) return fallback

    // Every destination is taken. Free one by moving a misplaced vertex toward
    // its answer. Half a tile stays between the generated solution points.
    val from = current.pts[blocked]
    val to = solved.pts[blocked]
    val dx = to.pixelX() - from.pixelX()
    val dy = to.pixelY() - from.pixelY()
    val distance = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
    val step = minOf(tileSize, distance) / 2
    val x = from.pixelX() + dx * step / distance
    val y = from.pixelY() + dy * step / distance
    if ((x to y) in occupied) return null
    val source = board.units[blocked].at(from)
    return BoardHint(source.copy(left = x - source.width / 2, top = y - source.height / 2, text = "Drag"), source)
}
