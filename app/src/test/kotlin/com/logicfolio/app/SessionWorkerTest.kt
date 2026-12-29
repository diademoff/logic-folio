package com.logicfolio.app

import kotlin.coroutines.CoroutineContext
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.Mines
import name.boyle.chris.sgtpuzzles.engine.SgtpSave
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SessionWorkerTest {
    private class ManualDispatcher : CoroutineDispatcher() {
        private val pending = ArrayDeque<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            pending.addLast(block)
        }
        fun complete() {
            while (pending.isNotEmpty()) pending.removeFirst().run()
        }
    }

    @Test
    fun firstUncoverCanBeCanceledAndRetriedWithoutLosingFlags() {
        val worker = ManualDispatcher()
        SessionFixture("mines", worker).use { fixture ->
            with(fixture) {
                controller.startNewGame("9x9n10", "42")
                worker.complete()
                val ts = controller.boardGeometry.tileSize
                val x = 8f + 4.5f * ts
                val y = 8f + 1.5f * ts
                controller.onTap(x, x, true, view)
                val before = controller.exportSgtp()
                controller.onTap(y, y, false, view)
                assertTrue(controller.hud.isGenerating)
                controller.undo(view)
                controller.onTap(x, x, true, view)
                assertEquals(before, controller.exportSgtp())
                controller.cancelGeneration()
                worker.complete()
                assertFalse(controller.hud.isGenerating)
                assertEquals(before, controller.exportSgtp())
                controller.onTap(y, y, false, view)
                worker.complete()
                assertFalse(controller.hud.isGenerating)
                assertNull(controller.hud.errorBanner)
                val saved = SgtpSave.parse(checkNotNull(controller.exportSgtp()))
                val board = Midend.fromSave(Mines, saved)
                assertEquals(3, board.statePos)
                assertTrue((board.state as Mines.State).layout.mines != null)
                assertEquals(1, board.serialise().values("MOVE").count { it.startsWith("F") })
            }
        }
    }

    @Test
    fun navigationCancelsWorkBeforeTheOutgoingAnimationEnds() {
        val worker = ManualDispatcher()
        SessionFixture("slant", worker).use { fixture ->
            with(fixture) {
                loadLesson()
                val save = controller.exportSgtp()
                controller.startNewGame(controller.presets.first().params, "42")
                controller.saveBeforeNavigation()
                worker.complete()
                assertEquals(save, controller.exportSgtp())
                assertEquals(save, storage.loadGameSave("slant"))
            }
        }
    }

    @Test
    fun onlyTheLastGenerationCanBePublished() {
        val worker = ManualDispatcher()
        SessionFixture("slant", worker).use { fixture ->
            with(fixture) {
                loadLesson()
                val lesson = controller.hud.gameId
                val params = controller.presets.first().params
                controller.startNewGame(params, "old")
                controller.startNewGame(params, "new")
                controller.updatePalette(showcase.paletteMapper.resolve(showcase.game, true))
                assertTrue(controller.hud.isGenerating)
                assertEquals(lesson, controller.hud.gameId)
                worker.complete()
                assertFalse(controller.hud.isGenerating)
                assertNotEquals(lesson, controller.hud.gameId)
                assertEquals(Midend.newGame(showcase.game, params, "new").id(), controller.hud.gameId)
                controller.startNewGame(params, "discarded")
                controller.dispose()
                worker.complete()
                assertEquals(controller.hud.gameId, Midend.newGame(showcase.game, params, "new").id())
                assertNull(controller.exportSgtp())
            }
        }
    }

    @Test
    fun aHintFinishingAfterPauseDoesNotCoverTheBoardOnResume() {
        val worker = ManualDispatcher()
        SessionFixture("solo", worker).use { fixture ->
            with(fixture) {
                loadLesson()
                controller.requestHint(view)
                controller.onPauseOrStop()
                worker.complete()
                controller.onResume()
                assertNull(controller.hintHighlight)
                assertNull(controller.hud.hintMessage)
                controller.requestHint(view)
                worker.complete()
                assertTrue(controller.hintHighlight != null)
            }
        }
    }

    @Test
    fun oldHintsAndCanceledSolutionsDoNotReachAnotherPosition() {
        val worker = ManualDispatcher()
        SessionFixture("solo", worker).use { fixture ->
            with(fixture) {
                loadLesson()
                val before = controller.exportSgtp()
                controller.requestHint(view)
                controller.solveFull(view)
                assertTrue(controller.hud.isGenerating)
                controller.cancelGeneration()
                worker.complete()
                assertEquals(before, controller.exportSgtp())
                assertNull(controller.hintHighlight)
                assertNull(controller.hud.hintMessage)
                assertFalse(controller.hud.isGenerating)
            }
        }
    }

    @Test
    fun preUpgradeSaveRestoresFlagsBeforeTheFirstUncover() = restoreLegacySave("")

    @Test
    fun processRestartReadsFlagsAfterPreferenceXmlIndentation() = restoreLegacySave("    ")

    private fun restoreLegacySave(indentation: String) = SessionFixture("mines").use { fixture ->
        with(fixture) {
            val board = Midend.newGame(Mines, "9x9n10", "42")
            val ts = board.game.preferredTileSize
            val coord = 8 + 4 * ts + ts / 2
            board.processKey(coord, coord, Buttons.RIGHT_BUTTON, ts)
            board.processKey(coord, coord, Buttons.RIGHT_RELEASE, ts)
            assertEquals(2, board.statePos)
            val previous = board.serialise().serialise()
            // The Android XML writer indents the closing tag after a trailing newline.
            view.context.getSharedPreferences("logic_folio_store", 0).edit()
                .putString("save_mines", previous + indentation)
                .apply()
            controller.startOrResume()
            assertTrue(controller.hud.canUndo)
            assertEquals(previous, controller.exportSgtp())
        }
    }
}
