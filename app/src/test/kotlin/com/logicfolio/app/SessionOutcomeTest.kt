package com.logicfolio.app

import android.os.Looper
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.Buttons
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SessionOutcomeTest {
    @Test
    fun aMineEndsTheAttemptAndUndoStartsTheClockAgain() = SessionFixture("mines").use { fixture ->
        with(fixture) {
            assertNull(controller.loadFromGameIdOrSave("4x4:u8000"))
            val center = 8f + 0.5f * controller.boardGeometry.tileSize
            controller.onTap(center, center, false, view)
            assertTrue(controller.hud.canUndo)
            assertEquals(-1, controller.hud.status)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
            assertEquals(0, controller.hud.elapsedSeconds)
            controller.undo(view)
            assertEquals(0, controller.hud.status)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
            assertEquals(1, controller.hud.elapsedSeconds)
            controller.redo(view)
            assertEquals(-1, controller.hud.status)
        }
    }

    @Test
    fun inertiaReportsALossAfterRunningIntoAMine() = SessionFixture("inertia").use { fixture ->
        with(fixture) {
            assertNull(controller.loadFromGameIdOrSave("4x4:Smgwbbbbbbbbbgbw"))
            controller.onKeyInput(Buttons.CURSOR_RIGHT, view)
            assertTrue(controller.hud.canUndo)
            assertEquals(-1, controller.hud.status)
        }
    }

    @Test
    fun sameGameReportsALossWhenNoPairsRemain() = SessionFixture("samegame").use { fixture ->
        with(fixture) {
            assertNull(controller.loadFromGameIdOrSave("2x2c2s2:1,2,2,1"))
            assertEquals(-1, controller.hud.status)
        }
    }

    @Test
    fun unsupportedHintsLeaveTheScoreVisible() = SessionFixture("samegame").use { fixture ->
        with(fixture) {
            assertNull(controller.loadFromGameIdOrSave("2x2c2s2:1,1,2,2"))
            controller.requestHint(view)
            assertNull(controller.hud.errorBanner)
            assertTrue(controller.hud.statusText.contains("Score"))
        }
    }

    @Test
    fun hintReportsWhenTheSolverCannotFindAShortestSolutionWithinItsBudget() =
        SessionFixture("flip").use { fixture ->
            with(fixture) {
                val id = "6x6:" + "800000000400000000200000000100000000".repeat(9) + ",f00000000"
                assertNull(controller.loadFromGameIdOrSave(id))
                val before = controller.exportSgtp()
                controller.requestHint(view)
                assertTrue(!controller.hud.errorBanner.isNullOrBlank())
                assertEquals(before, controller.exportSgtp())
                val center = controller.boardGeometry.tileSize.toFloat()
                controller.onTap(center, center, false, view)
                assertNull(controller.hud.errorBanner)
            }
        }

    @Test
    fun completingASolverMarkedFlipDoesNotRecordAWin() = SessionFixture("flip").use { fixture ->
        with(fixture) {
            assertNull(controller.loadFromGameIdOrSave("1x1:8,8"))
            controller.solveFull(view)
            assertEquals(0, controller.hud.status)
            val center = controller.boardGeometry.tileSize.toFloat()
            controller.onTap(center, center, false, view)
            assertEquals(1, controller.hud.status)
            assertEquals(0, storage.loadStats("flip").solvedCount)
            assertEquals(0, controller.hud.winTrigger)
        }
    }

    @Test
    fun solvingBridgesWithAKeyDoesNotAwardTheDailyChallenge() = SessionFixture("bridges").use { fixture ->
        with(fixture) {
            val today = "2026-03-20"
            loadLesson()
            storage.flushGameNow("bridges", checkNotNull(controller.exportSgtp()), today)
            controller.startDailyChallenge(today)
            controller.onKeyInput('H'.code, view)
            assertEquals(1, controller.hud.status)
            assertEquals(0, storage.loadStats("bridges").solvedCount)
            assertNull(storage.loadStats("bridges").bestSeconds)
        }
    }
}
