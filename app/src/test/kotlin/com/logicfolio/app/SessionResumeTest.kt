package com.logicfolio.app

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.Midend
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SessionResumeTest {
    @Test
    fun resumingTheDailyBoardDoesNotReplaceTheRegularGame() = SessionFixture("slant").use { fixture ->
        with(fixture) {
            val today = "2026-03-20"
            loadLesson()
            val x = 1.5f * controller.boardGeometry.tileSize
            controller.onTap(x, x, false, view)
            val regular = checkNotNull(controller.exportSgtp())
            controller.undo(view)
            controller.onTap(x, x, true, view)
            val daily = checkNotNull(controller.exportSgtp())
            storage.flushGameNow("slant", regular, elapsedSeconds = 12)
            storage.flushGameNow("slant", daily, today, elapsedSeconds = 73)
            controller.startDailyChallenge(today)
            assertTrue(controller.hud.isDaily)
            assertEquals(73, controller.hud.elapsedSeconds)
            assertEquals(daily, controller.exportSgtp())
            controller.onPauseOrStop()
            assertEquals(regular, storage.loadGameSave("slant"))
            controller.startOrResume()
            assertFalse(controller.hud.isDaily)
            assertEquals(12, controller.hud.elapsedSeconds)
            assertEquals(regular, controller.exportSgtp())
        }
    }

    @Test
    fun undoAfterReopeningAWinCannotDuplicateTheScore() = SessionFixture("slant").use { fixture ->
        with(fixture) {
            loadLesson()
            val ts = controller.boardGeometry.tileSize
            val won = checkNotNull(controller.exportSgtp())
            storage.flushGameNow("slant", won, scoreClosed = true)
            controller.startOrResume()
            listOf("BBS", "SSB", "SBB").forEachIndexed { y, row ->
                row.forEachIndexed { x, mark ->
                    controller.onTap((x + 1.5f) * ts, (y + 1.5f) * ts, mark == 'S', view)
                }
            }
            assertEquals(1, controller.hud.status)
            assertEquals(0, storage.loadStats("slant").solvedCount)
        }
    }

    @Test
    fun importingAnotherGameDoesNotDestroyTheActiveBoard() = SessionFixture("slant").use { fixture ->
        with(fixture) {
            loadLesson()
            val previous = controller.exportSgtp()
            val mines = Midend.fromGameId(name.boyle.chris.sgtpuzzles.engine.Mines, "4x4:0,0,me36a")
            assertNotNull(controller.loadFromGameIdOrSave(mines.serialise().serialise()))
            assertEquals(previous, controller.exportSgtp())
            assertNotNull(controller.loadFromGameIdOrSave(" "))
            assertEquals(previous, controller.exportSgtp())
            assertNull(controller.loadFromGameIdOrSave(checkNotNull(previous)))
        }
    }
}
