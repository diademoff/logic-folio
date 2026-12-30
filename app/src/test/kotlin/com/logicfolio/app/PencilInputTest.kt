package com.logicfolio.app

import com.logicfolio.showcase.UnitSelector
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.SgtpSave
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PencilInputTest {
    private val games = listOf("towers", "keen", "solo", "unequal", "undead")

    private fun forEachGame(run: SessionFixture.(String) -> Unit) {
        for (game in games) SessionFixture(game).use { fixture ->
            fixture.loadLesson()
            fixture.run(game)
        }
    }

    private val SessionFixture.target get() = showcase.tutorial.steps.first().expectedActions.first().target
    private val SessionFixture.key get() = showcase.tutorial.steps.first().expectedActions.last().button

    private fun SessionFixture.tap(cell: UnitSelector = target, hold: Boolean = false) {
        val unit = checkNotNull(cell.resolve(checkNotNull(controller.spokenBoard)))
        controller.onTap(unit.left + unit.width / 2f, unit.top + unit.height / 2f, hold, view)
    }

    private fun SessionFixture.moves() = SgtpSave.parse(checkNotNull(controller.exportSgtp()))
        .records.filter { it.key == "MOVE" }.map { it.value }

    private fun SessionFixture.enter(pencil: Boolean) {
        val nextCount = SgtpSave.parse(checkNotNull(controller.exportSgtp())).value("STATEPOS")!!.toInt()
        controller.onKeyInput(key, view)
        val moves = moves()
        val game = showcase.backendName
        assertEquals(nextCount, moves.size, "$game $moves")
        val prefix = if (game == "undead") {
            if (pencil) 'v' else 'V'
        } else {
            if (pencil) 'P' else 'R'
        }
        assertEquals(prefix, moves.last().first(), "$game $moves")
        assertEquals(pencil, controller.secondaryMode, game)
    }

    @Test
    fun selectingInkAfterChoosingACellWritesAValueWithoutRetapping() = forEachGame { name ->
        controller.secondaryMode = true
        tap()
        val version = controller.frameVersion
        controller.secondaryMode = false
        assertFalse(controller.hud.canUndo, name)
        enter(pencil = false)
        assertTrue(controller.frameVersion > version + 1, name)
    }

    @Test
    fun switchingToPencilUsesTheSameCellAndCanToggleTheMarkOff() = forEachGame {
        tap()
        controller.secondaryMode = true
        enter(pencil = true)
        enter(pencil = true)
        controller.secondaryMode = false
        enter(pencil = false)
    }

    @Test
    fun aLongPressSelectsTheOtherToolAndMovingTheSelectionRespectsIt() = forEachGame { name ->
        tap(hold = true)
        assertTrue(controller.secondaryMode, name)
        val other = if (name == "undead") UnitSelector.GridCell(2, 1) else UnitSelector.GridCell(2, 2)
        tap(other, hold = true)
        assertFalse(controller.secondaryMode, name)
        enter(pencil = false)
    }

    @Test
    fun repeatedTapAndCursorActionAgreeWithTheToolOnScreen() = forEachGame { name ->
        tap()
        tap()
        assertTrue(controller.secondaryMode, name)
        enter(pencil = true)
        controller.onKeyInput(Buttons.CURSOR_SELECT, view)
        assertFalse(controller.secondaryMode, name)
        enter(pencil = false)
    }

    @Test
    fun changingToolsDoesNotCreateAMoveOrEraseTheRedoBranch() = forEachGame { name ->
        controller.secondaryMode = true
        controller.onKeyInput(key, view)
        assertFalse(controller.hud.canUndo, name)
        tap()
        enter(pencil = true)
        controller.undo(view)
        controller.secondaryMode = false
        assertTrue(controller.hud.canRedo, name)
        controller.redo(view)
        assertEquals(1, moves().size, name)
        controller.undo(view)
        enter(pencil = false)
        assertFalse(controller.hud.canRedo, name)
    }

    @Test
    fun tappingAFilledCellCannotLeaveEraseStuckInPencilMode() = forEachGame { name ->
        tap()
        enter(pencil = false)
        tap()
        controller.onKeyInput('\b'.code, view)
        assertEquals(2, moves().size, name)
        assertTrue(moves().last().let { it.endsWith(",0") || it.startsWith("E") }, name)
    }

    @Test
    fun startingAndMovingTheCursorRespectsTheSelectedTool() = SessionFixture("keen").use {
        with(it) {
            loadLesson()
            controller.secondaryMode = true
            controller.onKeyInput(Buttons.CURSOR_RIGHT, view)
            enter(pencil = true)
            controller.secondaryMode = false
            enter(pencil = false)
            controller.onKeyInput(Buttons.CURSOR_LEFT, view)
            controller.secondaryMode = true
            controller.onKeyInput(Buttons.CURSOR_RIGHT, view)
            controller.onKeyInput(Buttons.CURSOR_RIGHT, view)
            enter(pencil = true)
        }
    }

    @Test
    fun markingAnAlreadyMarkedBoardKeepsRedo() = forEachGame { name ->
        controller.onKeyInput('M'.code, view)
        assertEquals(listOf("M"), moves(), name)
        tap()
        enter(pencil = false)
        val movesWithAnswer = moves()
        controller.undo(view)
        assertTrue(controller.hud.canRedo, name)
        controller.onKeyInput('M'.code, view)
        assertTrue(controller.hud.canRedo, name)
        controller.redo(view)
        assertEquals(movesWithAnswer, moves(), name)
    }

    private fun SessionFixture.assertKeyKeepsRedoOnFilledCell(button: Int) {
        val name = showcase.backendName
        val (select, type) = showcase.tutorial.freeFinishSolution
        tap(select.target)
        controller.onKeyInput(type.button, view)
        assertEquals(3, moves().size, name)
        val withSecondAnswer = checkNotNull(controller.exportSgtp())
        controller.undo(view)
        tap()
        assertTrue(controller.hud.canRedo, name)
        val before = checkNotNull(controller.exportSgtp())
        val board = controller.spokenBoard

        controller.onKeyInput(button, view)
        assertEquals(board, controller.spokenBoard, name)
        assertTrue(controller.hud.canRedo, name)
        assertEquals(before, controller.exportSgtp(), name)
        controller.redo(view)
        assertEquals(withSecondAnswer, controller.exportSgtp(), name)
    }

    @Test
    fun markingAgainAfterFillingOneCellKeepsRedo() = forEachGame {
        controller.onKeyInput('M'.code, view)
        tap()
        enter(pencil = false)
        assertKeyKeepsRedoOnFilledCell('M'.code)
    }

    @Test
    fun reenteringTheSameValueAfterMarkingKeepsRedo() = forEachGame {
        tap()
        enter(pencil = false)
        controller.onKeyInput('M'.code, view)
        assertKeyKeepsRedoOnFilledCell(key)
    }

    @Test
    fun tappingAnEmptyCellAgainCanReturnFromPencilToInk() = forEachGame { name ->
        tap()
        tap()
        enter(pencil = true)
        tap()
        assertFalse(controller.secondaryMode, name)
        enter(pencil = false)
    }

    @Test
    fun switchingToolsOnAFilledCellKeepsTheTargetAndProtectsTheValue() = forEachGame { name ->
        tap()
        enter(pencil = false)
        val before = moves()
        controller.secondaryMode = true
        controller.onKeyInput('\b'.code, view)
        assertEquals(before, moves(), name)
        controller.secondaryMode = false
        controller.onKeyInput('\b'.code, view)
        assertEquals(2, moves().size, name)
        controller.undo(view)
        val other = if (name == "undead") UnitSelector.GridCell(2, 1) else UnitSelector.GridCell(2, 2)
        controller.secondaryMode = true
        tap(other)
        tap()
        controller.onKeyInput(key, view)
        assertTrue(controller.hud.canRedo, name)
        controller.secondaryMode = false
        controller.onKeyInput('\b'.code, view)
        assertFalse(controller.hud.canRedo, name)
    }

    @Test
    fun namedCellActionsSelectTheAdvertisedToolEvenWhenTheOtherIsActive() = forEachGame { name ->
        fun press(label: String) {
            val cell = checkNotNull(target.resolve(checkNotNull(controller.spokenBoard)))
            val action = checkNotNull(cell.actions.singleOrNull { it.label == label }) { "$name $cell" }
            controller.onSpokenAction(cell.left + cell.width / 2f, cell.top + cell.height / 2f, action.button, view)
        }
        controller.secondaryMode = true
        press("Select")
        assertFalse(controller.secondaryMode, name)
        press("Pencil")
        enter(pencil = true)
        press("Ink")
        enter(pencil = false)
    }

    @Test
    fun changingCellsAfterAToolToggleDoesNotCarryPencilMode() = SessionFixture("solo").use {
        with(it) {
            loadLesson()
            controller.secondaryMode = true
            tap()
            tap()
            controller.secondaryMode = false
            tap(UnitSelector.GridCell(1, 3))
            enter(pencil = false)
        }
    }

    @Test
    fun tappingAMirrorCancelsThePreviousMonsterTarget() = SessionFixture("undead").use {
        with(it) {
            loadLesson()
            tap()
            tap(UnitSelector.GridCell(1, 2))
            controller.onKeyInput(key, view)
            assertFalse(controller.hud.canUndo)
        }
    }
}
