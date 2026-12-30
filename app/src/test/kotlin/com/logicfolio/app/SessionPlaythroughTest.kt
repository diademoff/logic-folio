package com.logicfolio.app

import com.logicfolio.showcase.ExpectedTutorialAction
import com.logicfolio.showcase.GestureEffect
import com.logicfolio.showcase.ShowcaseRegistry
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.SgtpSave
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Use the small, fixed practice boards with the normal play controller and scorekeeping. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SessionPlaythroughTest {
    @Test
    fun finishEveryGameUsingTapsHoldsAndDrags() = playAll(switchTools = false)

    @Test
    fun finishEveryGameUsingModeButtonsAcrossPausesAndResizes() = playAll(switchTools = true)

    private fun playAll(switchTools: Boolean) {
        for (item in ShowcaseRegistry.all) SessionFixture(item.backendName).use { fixture ->
            with(fixture) {
                loadLesson()
                val name = item.backendName
                val initialWins = storage.loadStats(name).solvedCount
                var count = 0
                for (step in item.tutorial.steps) {
                    val actions = if (step.allowAnyValidMove) item.tutorial.freeFinishSolution else step.expectedActions
                    for (action in actions) {
                        if (controller.hud.status == 1) break
                        if (switchTools) {
                            val before = position()
                            controller.updateViewportSize(if (count % 2 == 0) 756 else 1032)
                            controller.onPauseOrStop()
                            controller.onResume()
                            assertEquals(before, position(), name)
                        }
                        perform(action, switchTools)
                        count++
                    }
                }
                assertEquals(1, controller.hud.status, name)
                assertFalse(controller.hud.solutionShown, name)
                assertEquals(initialWins + 1, storage.loadStats(name).solvedCount, name)
                verifyFinishedBoard()
                verifyHistory(switchTools)
                assertEquals(initialWins + 1, storage.loadStats(name).solvedCount, name)
            }
        }
    }

    private fun SessionFixture.verifyFinishedBoard() {
        val name = showcase.backendName
        val before = controller.spokenBoard
        val history = moves()
        controller.onTap(70f, 70f, false, view)
        controller.onTap(130f, 70f, true, view)
        controller.onKeyInput('1'.code, view)
        controller.onKeyInput(Buttons.CURSOR_SELECT, view)
        controller.requestHint(view)
        controller.solveFull(view)
        assertEquals(before, controller.spokenBoard, name)
        assertEquals(history, moves(), name)
        assertFalse(controller.hud.canHint, name)
        assertFalse(controller.hud.canSolve, name)
    }

    private fun SessionFixture.verifyHistory(switchTools: Boolean) {
        val name = showcase.backendName
        val end = position()
        val history = moves()
        while (controller.hud.canUndo) {
            val old = position()
            controller.undo(view)
            assertTrue(position() < old, name)
            assertTrue(controller.hud.canRedo, name)
        }
        assertEquals(1, position(), name)
        assertEquals(0, controller.hud.status, name)
        while (controller.hud.canRedo) {
            val old = position()
            if (switchTools && showcase.hasSecondaryAction) controller.secondaryMode = !controller.secondaryMode
            controller.redo(view)
            assertTrue(position() > old, name)
        }
        assertEquals(end, position(), name)
        assertEquals(1, controller.hud.status, name)
        controller.saveBeforeNavigation()
        controller.startOrResume()
        assertEquals(end, position(), name)
        assertEquals(history, moves(), name)
        assertEquals(1, controller.hud.status, name)
        controller.restart(view)
        assertEquals(0, controller.hud.status, name)
        assertFalse(controller.hud.canRedo, name)
        controller.undo(view)
        assertEquals(1, controller.hud.status, name)
        controller.redo(view)
        assertEquals(0, controller.hud.status, name)
    }

    private fun SessionFixture.save() = SgtpSave.parse(assertNotNull(controller.exportSgtp()))
    private fun SessionFixture.position() = assertNotNull(save().value("STATEPOS")).toInt()
    private fun SessionFixture.moves() = save().values("MOVE")

    private fun SessionFixture.perform(action: ExpectedTutorialAction, switchTools: Boolean) {
        val name = showcase.backendName
        if (!Buttons.isMouseDown(action.button)) {
            val keys = assertNotNull(controller.hud.keyRequest).labels
            assertTrue(keys.any { !it.needsArrows && it.button == action.button }, name)
            controller.onKeyInput(action.button, view)
            return
        }
        val right = action.button == Buttons.RIGHT_BUTTON
        if (switchTools && showcase.hasSecondaryAction) controller.secondaryMode = right
        val board = assertNotNull(controller.spokenBoard)
        val effects = action.effectsFor(showcase.inputMode, board, hold = right xor controller.secondaryMode)
        for (effect in effects) {
            when (effect) {
                is GestureEffect.PrimaryTap -> controller.onTap(effect.x, effect.y, false, view)
                is GestureEffect.SecondaryLongPress -> controller.onTap(effect.x, effect.y, true, view)
                is GestureEffect.BeginStroke ->
                    controller.onBeginStroke(effect.downX, effect.downY, effect.moveX, effect.moveY, view)
                is GestureEffect.DragStep ->
                    controller.onDragStep(effect.fromX, effect.fromY, effect.toX, effect.toY, view)
                is GestureEffect.CommitStroke -> controller.onCommitStroke(effect.x, effect.y, view)
                GestureEffect.CancelLongPressTimer -> Unit
                else -> error("Unexpected $effect while playing $name")
            }
        }
    }
}
