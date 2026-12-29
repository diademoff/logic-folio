package com.logicfolio.app

import android.os.Looper
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.Mines
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SessionRecoveryTest {
    @Test
    fun backingOutBeforeTheLessonTransitionFinishesKeepsTheTimerRunning() = SessionFixture("slant").use {
        with(it) {
            loadLesson()
            val x = controller.boardGeometry.tileSize * 1.5f
            controller.onTap(x, x, false, view)
            controller.saveBeforeNavigation()
            // A reversed route animation keeps the same controller. The activity never pauses.
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
            assertEquals(2, controller.hud.elapsedSeconds)
            assertEquals(controller.exportSgtp(), storage.loadGameSave("slant"))
        }
    }

    @Test
    fun stoppingDropsTheDrawingSurfaceAndKeepsTheBoard() = SessionFixture("flip").use { fixture ->
        with(fixture) {
            loadLesson()
            val before = assertNotNull(controller.exportSgtp())
            val image = assertNotNull(controller.backingBitmap)
            controller.onStop()
            assertNull(controller.backingBitmap)
            controller.onResume()
            val next = assertNotNull(controller.backingBitmap)
            assertTrue(image !== next)
            assertEquals(before, controller.exportSgtp())
        }
    }

    @Test
    fun aNonSerializableIdDoesNotReplaceTheActiveGame() = SessionFixture("mines").use { fixture ->
        with(fixture) {
            loadLesson()
            val before = assertNotNull(controller.exportSgtp())
            assertNotNull(controller.loadFromGameIdOrSave("9x9:r10,a,я"))
            assertEquals(before, controller.exportSgtp())
            assertEquals(before, storage.loadGameSave("mines"))
        }
    }

    @Test
    fun anOversizeLegacyBoardSurvivesAResumeAttempt() = SessionFixture("mines").use { fixture ->
        with(fixture) {
            val board = Midend.newGame(Mines, "85x8n10", "42")
            board.processKey(24, 24, Buttons.RIGHT_BUTTON, 32)
            board.processKey(24, 24, Buttons.RIGHT_RELEASE, 32)
            assertTrue(board.canUndo)
            val text = board.serialise().serialise()
            storage.flushGameNow("mines", text)
            controller.startOrResume()
            assertNotNull(controller.hud.errorBanner)
            controller.onPauseOrStop()
            assertEquals(text, storage.loadGameSave("mines"))
            controller.newWithCurrentRules()
            assertNull(controller.hud.errorBanner)
            assertTrue(controller.exportSgtp() != null)
        }
    }

    @Test
    fun newGameUsesTheGenerationOptionsRecoveredFromAShortId() {
        for ((backend, id) in listOf(
            "samegame" to "2x2c2s2:1,1,2,2",
            "pegs" to Midend.newGame(name.boyle.chris.sgtpuzzles.engine.Pegs, "5x5random", "42").id(),
        )) {
            SessionFixture(backend).use { fixture ->
                with(fixture) {
                    assertNull(controller.loadFromGameIdOrSave(id))
                    val revision = controller.boardRevision
                    controller.newWithCurrentRules()
                    assertNull(controller.hud.errorBanner, backend)
                    assertTrue(controller.boardRevision > revision, backend)
                }
            }
        }
    }

    @Test
    fun firstKeyboardUncoverPreservesTheCursor() = SessionFixture("mines").use { fixture ->
        with(fixture) {
            controller.startNewGame("9x9n10", "42")
            repeat(2) { controller.onKeyInput(Buttons.CURSOR_RIGHT, view) }
            controller.onKeyInput(Buttons.CURSOR_SELECT, view)
            assertTrue(controller.hud.canUndo)
            controller.onKeyInput(Buttons.CURSOR_RIGHT, view)
            val cursor = assertNotNull(controller.spokenBoard).units.single { it.text.endsWith(", cursor") }
            assertEquals(1, cursor.row)
            assertEquals(4, cursor.column)
        }
    }

    @Test
    fun redoAfterRestoringTheFirstPositionKeepsTheClockRunning() = SessionFixture("slant").use { fixture ->
        with(fixture) {
            loadLesson()
            val x = controller.boardGeometry.tileSize * 1.5f
            controller.onTap(x, x, false, view)
            controller.undo(view)
            controller.startOrResume()
            assertTrue(controller.hud.canRedo)
            controller.redo(view)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
            assertEquals(2, controller.hud.elapsedSeconds)
        }
    }
}
