package com.logicfolio.app

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.SaveRecord
import name.boyle.chris.sgtpuzzles.engine.SgtpSave
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SessionHistoryTest {
    private fun SessionFixture.position() =
        SgtpSave.parse(checkNotNull(controller.exportSgtp())).value("STATEPOS")!!.toInt()

    private fun SessionFixture.paintFirstRow() {
        val ts = controller.boardGeometry.tileSize.toFloat()
        controller.onBeginStroke(1.5f * ts, 1.5f * ts, 3.5f * ts, 1.5f * ts, view)
        controller.onCommitStroke(3.5f * ts, 1.5f * ts, view)
        assertTrue(position() > 2)
    }

    private fun SessionFixture.almostSolved() {
        loadLesson()
        val ts = controller.boardGeometry.tileSize.toFloat()
        // The last backslash in the lower right finishes the lesson board.
        listOf("BBS", "SSB", "SB").forEachIndexed { y, row ->
            row.forEachIndexed { x, mark ->
                controller.onTap((x + 1.5f) * ts, (y + 1.5f) * ts, mark == 'S', view)
            }
        }
        assertEquals(9, position())
        assertEquals(0, controller.hud.status)
    }

    @Test
    fun returningFromALessonPreservesUndoAndRedoBoundaries() = SessionFixture("slant").use {
        with(it) {
            loadLesson()
            paintFirstRow()
            val end = position()
            controller.onPauseOrStop()
            controller.startOrResume()
            controller.undo(view)
            assertEquals(1, position())
            controller.onPauseOrStop()
            controller.startOrResume()
            controller.redo(view)
            assertEquals(end, position())
        }
    }

    @Test
    fun undoAndRedoTravelOverTheSameStroke() = SessionFixture("slant").use {
        with(it) {
            loadLesson()
            paintFirstRow()
            val painted = controller.exportSgtp()
            repeat(2) {
                controller.undo(view)
                assertEquals(1, position())
                controller.redo(view)
                assertEquals(painted, controller.exportSgtp())
                assertFalse(controller.hud.canRedo)
            }
            controller.undo(view)
            val x = 1.5f * controller.boardGeometry.tileSize
            controller.onTap(x, x, true, view)
            assertFalse(controller.hud.canRedo)
            controller.undo(view)
            controller.redo(view)
            assertEquals(2, position())
        }
    }

    @Test
    fun undoOfRestartPreservesEarlierStrokeBoundaries() = SessionFixture("slant").use {
        with(it) {
            loadLesson()
            paintFirstRow()
            controller.restart(view)
            controller.undo(view)
            controller.undo(view)
            assertEquals(1, position())
        }
    }

    @Test
    fun replayingAWinDoesNotAwardAnotherVictory() = SessionFixture("slant").use {
        with(it) {
            almostSolved()
            val x = 3.5f * controller.boardGeometry.tileSize
            controller.onTap(x, x, false, view)
            assertEquals(1, controller.hud.status)
            assertEquals(1, storage.loadStats("slant").solvedCount)
            controller.undo(view)
            controller.redo(view)
            assertEquals(1, storage.loadStats("slant").solvedCount)
        }
    }

    @Test
    fun aCanceledWinningStrokeDoesNotUpdateTheScore() = SessionFixture("slant").use {
        with(it) {
            almostSolved()
            val x = 3.5f * controller.boardGeometry.tileSize
            controller.onBeginStroke(x, x, x * 1.4f, x, view)
            controller.onCancelStroke()
            assertEquals(9, position())
            assertEquals(0, storage.loadStats("slant").solvedCount)
            assertEquals(0, controller.hud.winTrigger)
            controller.onBeginStroke(x, x, x * 1.4f, x, view)
            controller.onCommitStroke(x * 1.4f, x, view)
            assertEquals(1, storage.loadStats("slant").solvedCount)
            assertEquals(1, controller.hud.winTrigger)
        }
    }

    @Test
    fun stoppingDuringAPreviewDiscardsUncommittedMoves() = SessionFixture("slant").use {
        with(it) {
            loadLesson()
            val initial = controller.exportSgtp()
            val ts = controller.boardGeometry.tileSize.toFloat()
            controller.onBeginStroke(1.5f * ts, 1.5f * ts, 3.5f * ts, 1.5f * ts, view)
            controller.onPauseOrStop()
            controller.onCommitStroke(3.5f * ts, 1.5f * ts, view)
            assertEquals(initial, controller.exportSgtp())
            assertEquals(initial, storage.loadGameSave("slant"))
        }
    }

    @Test
    fun undoingARevealedSolutionCannotTurnItIntoABestTime() = SessionFixture("slant").use {
        with(it) {
            almostSolved()
            controller.solveFull(view)
            assertEquals(1, controller.hud.status)
            controller.undo(view)
            val x = 3.5f * controller.boardGeometry.tileSize
            controller.onTap(x, x, false, view)
            assertEquals(1, controller.hud.status)
            assertEquals(0, storage.loadStats("slant").solvedCount)
            assertNull(storage.loadStats("slant").bestSeconds)
        }
    }

    @Test
    fun importingAnUndoneSolutionDoesNotReopenScoring() = SessionFixture("slant").use {
        with(it) {
            almostSolved()
            controller.solveFull(view)
            assertEquals(1, controller.hud.status)
            controller.undo(view)
            val saved = checkNotNull(controller.exportSgtp())
            assertTrue(SgtpSave.parse(saved).values("SOLVE").isNotEmpty())
            assertNull(controller.loadFromGameIdOrSave(saved))
            assertEquals(0, controller.hud.status)
            assertTrue(controller.hud.canRedo)
            val x = 3.5f * controller.boardGeometry.tileSize
            controller.onTap(x, x, false, view)
            assertEquals(1, controller.hud.status)
            assertEquals(0, storage.loadStats("slant").solvedCount)
            assertNull(storage.loadStats("slant").bestSeconds)
        }
    }

    @Test
    fun importingAnUndoneWinDoesNotAwardTheSameWinTwice() = SessionFixture("slant").use {
        with(it) {
            almostSolved()
            val x = 3.5f * controller.boardGeometry.tileSize
            controller.onTap(x, x, false, view)
            assertEquals(1, controller.hud.status)
            assertEquals(1, storage.loadStats("slant").solvedCount)
            controller.undo(view)
            val saved = checkNotNull(controller.exportSgtp())
            assertTrue(SgtpSave.parse(saved).values("SOLVE").isEmpty())
            assertNull(controller.loadFromGameIdOrSave(saved))
            assertEquals(0, controller.hud.status)
            assertTrue(controller.hud.canRedo)
            controller.onTap(x, x, false, view)
            assertEquals(1, controller.hud.status)
            assertEquals(1, storage.loadStats("slant").solvedCount)
        }
    }

    @Test
    fun showingTheSolutionDoesNotCreateABestTime() = SessionFixture("solo").use {
        with(it) {
            loadLesson()
            controller.solveFull(view)
            assertEquals(1, controller.hud.status)
            controller.undo(view)
            controller.redo(view)
            assertEquals(0, storage.loadStats("solo").solvedCount)
            assertNull(storage.loadStats("solo").bestSeconds)
        }
    }

    @Test
    fun aTimedSaveRestoresItsClockAndANewBoardStartsAtZero() = SessionFixture("mines").use {
        with(it) {
            val board = Midend.fromGameId(showcase.game, showcase.tutorial.frozenGameId)
            val timed = SgtpSave.of(board.serialise().records.map {
                if (it.key == "TIME") SaveRecord("TIME", "81.25") else it
            })
            assertNull(controller.loadFromGameIdOrSave(timed.serialise()))
            assertEquals(81, controller.hud.elapsedSeconds)
            loadLesson()
            assertEquals(0, controller.hud.elapsedSeconds)
        }
    }
}
