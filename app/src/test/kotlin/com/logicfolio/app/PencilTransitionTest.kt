package com.logicfolio.app

import com.logicfolio.showcase.UnitSelector
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import name.boyle.chris.sgtpuzzles.engine.SgtpSave
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Compare two editable cells with a small independent history after every input. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PencilTransitionTest {
    // The first two cells are editable. Two entries cannot finish any of these boards.
    private val boards = mapOf(
        "solo" to "2x2:c1a4d3a2c",
        "towers" to "4de:2/3/1/4/2/2/2/1/2/1/2/3/2/3/2/1",
        "keen" to "4dn:__a_7bbaa_a_,m4d2s1s2d2a5m12a3",
        "unequal" to "4de:0,0,0D,0,0,3,0D,0,0,0,0,0,4,0,0,2,",
        "undead" to "4x4dn:4,4,3,bLaLaReRLb,4,3,0,1,1,0,2,4,1,3,0,0,0,2,0,4",
    )

    private enum class Input(val value: Int? = null) {
        Pencil, Ink, TapA, TapB, HoldA, HoldB, Clear(0), One(1), Two(2), Three(3), Undo, Redo, Pause, Wide, Narrow
    }

    private data class Cell(val ink: Int = 0, val notes: Set<Int> = emptySet()) {
        fun label(monsters: Boolean): String {
            fun name(n: Int) = if (monsters) listOf("empty", "ghost", "vampire", "zombie")[n] else n.toString()
            if (ink != 0) return name(ink)
            if (notes.isEmpty()) return "empty"
            val prefix = if (monsters) "empty, pencil " else "pencil "
            return prefix + notes.sorted().joinToString(" ") { name(it) }
        }
    }

    private class Model(val monsters: Boolean) {
        private val history = mutableListOf(listOf(Cell(), Cell()))
        val moves = mutableListOf<String>()
        var position = 0
        var selected: Int? = null
        var pencil = false
        val cells get() = history[position]

        fun apply(input: Input) {
            when (input) {
                Input.Pencil, Input.Ink -> pencil = input == Input.Pencil
                Input.TapA, Input.HoldA -> select(0, input == Input.HoldA)
                Input.TapB, Input.HoldB -> select(1, input == Input.HoldB)
                Input.Undo -> travel(-1)
                Input.Redo -> travel(1)
                Input.Pause, Input.Wide, Input.Narrow -> Unit
                else -> write(checkNotNull(input.value))
            }
        }

        private fun select(index: Int, hold: Boolean) {
            when {
                selected == index && cells[index].ink == 0 -> pencil = !pencil
                selected == index && !pencil && hold -> selected = null
                else -> {
                    if (hold) pencil = !pencil
                    selected = index
                }
            }
        }

        private fun travel(delta: Int) {
            val next = position + delta
            if (next !in history.indices) return
            position = next
            val index = selected ?: return
            if (pencil && cells[index].ink != 0) selected = null
        }

        private fun write(value: Int) {
            val index = selected ?: return
            val old = cells[index]
            if (pencil && old.ink != 0) return
            val next = when {
                value == 0 -> Cell()
                !pencil -> Cell(value, if (monsters) old.notes else emptySet())
                value in old.notes -> Cell(notes = old.notes - value)
                else -> Cell(notes = old.notes + value)
            }
            if (old == next) return
            history.subList(position + 1, history.size).clear()
            moves.subList(position, moves.size).clear()
            history += cells.toMutableList().also { it[index] = next }
            val mark = pencil && value != 0
            moves += if (monsters) {
                val key = if (mark) "Egvz"[value] else "EGVZ"[value]
                "$key$index"
            } else {
                val key = if (mark) "P" else "R"
                "$key$index,0,$value"
            }
            position++
        }
    }

    private fun SessionFixture.dispatch(input: Input) {
        when (input) {
            Input.Pencil, Input.Ink -> controller.secondaryMode = input == Input.Pencil
            Input.TapA, Input.TapB, Input.HoldA, Input.HoldB -> {
                val column = if (input == Input.TapA || input == Input.HoldA) 1 else 2
                val unit = checkNotNull(UnitSelector.GridCell(1, column).resolve(checkNotNull(controller.spokenBoard)))
                val hold = input == Input.HoldA || input == Input.HoldB
                controller.onTap(unit.left + unit.width / 2f, unit.top + unit.height / 2f, hold, view)
            }
            Input.Undo -> controller.undo(view)
            Input.Redo -> controller.redo(view)
            Input.Wide -> controller.updateViewportSize(1080)
            Input.Narrow -> controller.updateViewportSize(612)
            Input.Pause -> {
                controller.onPauseOrStop()
                controller.onResume()
            }
            else -> {
                val keys = if (showcase.backendName == "undead") "\bGVZ" else "\b123"
                controller.onKeyInput(keys[checkNotNull(input.value)].code, view)
            }
        }
    }

    private fun SessionFixture.verify(model: Model, step: String) {
        assertEquals(model.pencil, controller.secondaryMode, step)
        val board = assertNotNull(controller.spokenBoard, step)
        val focus = board.units.filter { ", cursor" in it.text }.map { it.row to it.column }
        assertEquals(listOfNotNull(model.selected?.let { 1 to it + 1 }), focus, step)
        for ((index, cell) in model.cells.withIndex()) {
            val unit = assertNotNull(UnitSelector.GridCell(1, index + 1).resolve(board), step)
            val label = if (model.monsters) {
                unit.text.substringBefore(", cursor").substringBefore(", wrong")
            } else unit.text.substringBefore(", ")
            assertEquals(cell.label(model.monsters), label, step)
            if (model.selected == index) {
                val action = when {
                    model.pencil -> "Ink"
                    cell.ink != 0 -> "Unselect"
                    else -> "Pencil"
                }
                assertEquals(listOf(action), unit.actions.map { it.label }, step)
            }
        }
        assertEquals(model.position > 0, controller.hud.canUndo, step)
        assertEquals(model.position < model.moves.size, controller.hud.canRedo, step)
        assertEquals(0, controller.hud.status, step)
        val save = SgtpSave.parse(assertNotNull(controller.exportSgtp(), step))
        assertEquals(model.position + 1, save.value("STATEPOS")?.toInt(), step)
        assertEquals(model.moves, save.values("MOVE"), step)
    }

    @Test
    fun modeTargetValuesAndHistoryStayInSyncAcrossInterruptions() {
        // Give common taps, value keys and Undo more weight than interruptions.
        val inputs = listOf(
            Input.Pencil, Input.Pencil, Input.Ink, Input.Ink, Input.TapA, Input.TapA,
            Input.TapB, Input.TapB, Input.HoldA, Input.HoldB, Input.Clear, Input.Clear,
            Input.One, Input.One, Input.Two, Input.Two, Input.Three, Input.Three,
            Input.Undo, Input.Undo, Input.Redo, Input.Pause, Input.Wide, Input.Narrow,
        )
        val random = Random(34129)
        val traces = List(12) { List(180) { inputs.random(random) } }
        for ((game, id) in boards) {
            for ((run, trace) in traces.withIndex()) {
                SessionFixture(game).use { fixture ->
                    assertNull(fixture.controller.loadFromGameIdOrSave(id), game)
                    val model = Model(game == "undead")
                    for ((i, input) in trace.withIndex()) {
                        model.apply(input)
                        fixture.dispatch(input)
                        fixture.verify(model, "$game, run $run, step $i, $input")
                    }
                }
            }
        }
    }
}
