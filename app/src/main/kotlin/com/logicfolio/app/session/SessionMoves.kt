package com.logicfolio.app.session

import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.Cancellation
import name.boyle.chris.sgtpuzzles.engine.Game
import name.boyle.chris.sgtpuzzles.engine.Inertia
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.Mines
import name.boyle.chris.sgtpuzzles.engine.Net
import name.boyle.chris.sgtpuzzles.engine.PencilUi
import name.boyle.chris.sgtpuzzles.engine.Rect
import name.boyle.chris.sgtpuzzles.engine.SameGame
import name.boyle.chris.sgtpuzzles.engine.SgtpSave
import name.boyle.chris.sgtpuzzles.engine.Undead

/** Only multi-move strokes need extra boundaries. Undo keeps them for the next redo. */
internal class StrokeHistory {
    private val groups = mutableListOf<IntRange>()

    fun record(start: Int, end: Int) {
        if (end <= start) return
        while (groups.isNotEmpty() && groups.last().last > start) groups.removeAt(groups.lastIndex)
        if (end - start > 1) groups += start..end
    }

    fun undo(m: Midend) {
        val target = groups.lastOrNull { it.last == m.statePos }?.first ?: m.statePos - 1
        while (m.statePos > target && m.canUndo) m.undo()
    }

    fun redo(m: Midend) {
        val target = groups.firstOrNull { it.first == m.statePos }?.last ?: m.statePos + 1
        while (m.statePos < target && m.canRedo) m.redo()
    }

    /** Drops any stroke group split by an arbitrary timeline scrub so persistence stays valid. */
    fun syncToSeek(statePos: Int) {
        groups.removeAll { statePos in (it.first + 1) until it.last }
    }

    // Keep pointer grouping in local metadata. Exported files contain only engine moves.
    fun encode(): String = groups.joinToString(",") { "${it.first}-${it.last}" }

    fun restore(encoded: String?, board: Midend) {
        groups.clear()
        if (encoded.isNullOrEmpty()) return
        for (pair in encoded.splitToSequence(',')) {
            val start = pair.substringBefore('-').toIntOrNull() ?: return groups.clear()
            val end = pair.substringAfter('-').toIntOrNull() ?: return groups.clear()
            val lower = groups.lastOrNull()?.last ?: 1
            if (start < lower || end > board.stateCount || end - start < 2 ||
                board.statePos in (start + 1) until end
            ) return groups.clear()
            groups += start..end
        }
    }
}

/** Button and tile size stay fixed for the full pointer sequence. */
internal class ActiveStroke(
    val save: SgtpSave,
    val start: Int,
    val button: Int,
    val tileSize: Int,
    private val paint: PaintStroke?,
) {
    private var originalWires: IntArray? = null

    fun begin(m: Midend, downX: Float, downY: Float, moveX: Float, moveY: Float) {
        originalWires = (m.state as? Net.State)?.tiles
        if (paint != null) {
            paint.line(downX, downY, moveX, moveY)
        } else {
            m.processKey(downX.toInt(), downY.toInt(), button, tileSize)
            move(m, downX, downY, moveX, moveY)
        }
    }

    fun move(m: Midend, fromX: Float, fromY: Float, x: Float, y: Float): Boolean {
        return paint?.line(fromX, fromY, x, y) ?: move(m, x, y)
    }

    fun move(m: Midend, x: Float, y: Float): Boolean {
        if (paint != null) return paint.line(x, y)
        // Native drags can update the preview without adding a move to history.
        m.processKey(x.toInt(), y.toInt(), button + Buttons.LEFT_DRAG - Buttons.LEFT_BUTTON, tileSize)
        return true
    }

    /** Return false to roll back intermediate rotations that ended where the gesture began. */
    fun finish(m: Midend, x: Float, y: Float): Boolean {
        if (paint == null) {
            m.processKey(x.toInt(), y.toInt(), button + Buttons.LEFT_RELEASE - Buttons.LEFT_BUTTON, tileSize)
        }
        val wires = originalWires ?: return true
        return m.statePos == start || !wires.contentEquals((m.state as Net.State).tiles)
    }

    fun rollback(live: Midend): Midend {
        val restored = Midend.fromSave(live.game, save)
        // Cancel only the moves. Time spent holding the pointer still counts.
        if (live.game.isTimed && live.elapsed > restored.elapsed) {
            restored.timerTick(live.elapsed - restored.elapsed)
        }
        return restored
    }
}

internal fun Midend.tap(x: Float, y: Float, button: Int, tileSize: Int) {
    processKey(x.toInt(), y.toInt(), button, tileSize)
    processKey(x.toInt(), y.toInt(), button + Buttons.LEFT_RELEASE - Buttons.LEFT_BUTTON, tileSize)
}

internal fun Midend.pressKey(button: Int, tileSize: Int, secondary: Boolean) {
    processKey(0, 0, button, tileSize)
    if (Buttons.isCursorMove(button)) (ui as? PencilUi)?.moveWithPencil(secondary)
}

internal fun Midend.needsMineLayout(): Boolean =
    (state as? Mines.State)?.let { it.layout.mines == null } == true

/** Snapshot just the transient cursor. Keyboard selection must not behave like a touch. */
internal fun uncoverFirstSquare(
    save: SgtpSave,
    x: Float,
    y: Float,
    tileSize: Int,
    cursor: Pair<Int, Int>?,
    cancel: Cancellation,
): Midend {
    val copy = Midend.fromSave(Mines, save)
    Mines.withGenerationCancellation(copy.state, cancel) {
        if (cursor == null) {
            copy.tap(x, y, Buttons.LEFT_BUTTON, tileSize)
        } else {
            (copy.ui as Mines.Ui).apply {
                curX = cursor.first
                curY = cursor.second
                curVisible = true
            }
            copy.processKey(0, 0, Buttons.CURSOR_SELECT, tileSize)
        }
    }
    return copy
}

// Some portable games allow further input on lost or fully revealed boards.
internal fun Midend.playStatus(): Int = when (val position = state) {
    is Mines.State -> when {
        position.dead -> -1
        position.usedSolve -> 1
        else -> status()
    }
    is Rect.State, is Undead.State -> if (isSolution) 1 else status()
    is Inertia.State -> if (position.dead) -1 else status()
    is SameGame.State -> if (!position.complete && !position.hasPair()) -1 else status()
    else -> status()
}

// On an imported starting grid the engine fills the impossible flag only after a move.
private fun SameGame.State.hasPair(): Boolean {
    if (impossible) return false
    for (y in 0 until params.height) for (x in 0 until params.width) {
        val color = col(x, y)
        if (color == 0) continue
        if (x + 1 < params.width && col(x + 1, y) == color) return true
        if (y + 1 < params.height && col(x, y + 1) == color) return true
    }
    return false
}

// Compact IDs omit options used only during generation.
internal fun Midend.generationParams(): Game.Params? =
    listOf(currentParams, params).firstOrNull { game.validateParams(it, true) == null }
