package com.logicfolio.app

import com.logicfolio.showcase.ShowcaseRegistry
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SolverStateTest {
    @Test
    fun aSolutionEndsInputUnlessItOnlyGuidesTheNextMoves() {
        for (item in ShowcaseRegistry.all) SessionFixture(item.backendName).use { fixture ->
            with(fixture) {
                val name = item.backendName
                val game = item.game
                val preset = game.presets().firstOrNull()?.params ?: game.encodeParams(game.defaultParams(), true)
                controller.startNewGame(preset, "42")
                if (name == "mines") {
                    val cell = assertNotNull(controller.spokenBoard).units.first { it.row == 2 && it.column == 2 }
                    controller.onTap(cell.left + cell.width / 2f, cell.top + cell.height / 2f, false, view)
                }
                val wins = storage.loadStats(name).solvedCount
                val before = assertNotNull(controller.exportSgtp())
                assertEquals(game.canSolve, controller.hud.canSolve, name)
                controller.solveFull(view)
                if (!game.canSolve) {
                    assertEquals(before, controller.exportSgtp(), name)
                    return@with
                }
                val solution = assertNotNull(controller.exportSgtp())
                val guided = name in setOf("flood", "flip", "inertia")
                assertEquals(guided, controller.hud.status == 0, name)
                assertEquals(!guided, controller.hud.solutionShown, name)
                assertFalse(controller.hud.canSolve, name)
                assertTrue(controller.hud.canUndo, name)
                controller.solveFull(view)
                assertEquals(solution, controller.exportSgtp(), name)
                controller.undo(view)
                assertTrue(controller.hud.canSolve, name)
                assertFalse(controller.hud.solutionShown, name)
                controller.redo(view)
                assertFalse(controller.hud.canSolve, name)
                assertEquals(solution, controller.exportSgtp(), name)
                controller.restart(view)
                assertEquals(0, controller.hud.status, name)
                assertFalse(controller.hud.solutionShown, name)
                assertEquals(wins, storage.loadStats(name).solvedCount, name)
            }
        }
    }
}
