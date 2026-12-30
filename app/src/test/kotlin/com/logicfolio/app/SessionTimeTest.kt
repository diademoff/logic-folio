package com.logicfolio.app

import android.os.Looper
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.SgtpSave
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SessionTimeTest {
    private fun SessionFixture.assertTime(seconds: Int) {
        val save = SgtpSave.parse(checkNotNull(controller.exportSgtp()))
        assertEquals(seconds, checkNotNull(save.value("TIME")).toFloat().toInt())
        assertEquals(seconds, controller.hud.elapsedSeconds)
        assertFalse(controller.hud.statusText.startsWith("["))
    }

    @Test
    fun lateMainThreadCallbackKeepsEveryWholeSecondOfPlay() = SessionFixture("mines").use { fixture ->
        with(fixture) {
            assertNull(controller.loadFromGameIdOrSave("4x4:u8000"))
            val mine = 8f + 0.5f * controller.boardGeometry.tileSize
            controller.onTap(mine, mine, true, view)
            org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMillis(3_250))
            val main = shadowOf(Looper.getMainLooper())
            main.idle()
            assertTime(3)
            main.idleFor(Duration.ofMillis(800))
            assertTime(4)
        }
    }

    @Test
    fun flagsBeforeTheFirstUncoverDoNotStartTheClock() = SessionFixture("mines").use { fixture ->
        with(fixture) {
            val main = shadowOf(Looper.getMainLooper())
            controller.startNewGame("9x9n10", "42")
            val flag = 8f + 4.5f * controller.boardGeometry.tileSize
            controller.onTap(flag, flag, true, view)
            assertTrue(controller.hud.canUndo)
            main.idleFor(Duration.ofSeconds(2))
            assertTime(0)
            controller.onPauseOrStop()
            assertEquals(0, storage.loadGameSession("mines")?.elapsedSeconds)
            controller.startOrResume()
            controller.onResume()
            main.idleFor(Duration.ofSeconds(1))
            assertTime(0)

            val open = 8f + 1.5f * controller.boardGeometry.tileSize
            controller.onTap(open, open, false, view)
            main.idleFor(Duration.ofSeconds(2))
            assertTime(2)
            controller.onPauseOrStop()
            main.idleFor(Duration.ofSeconds(3))
            controller.startOrResume()
            assertTime(2)
            controller.onResume()
            main.idleFor(Duration.ofSeconds(1))
            assertTime(3)
        }
    }

    @Test
    fun cancelingADragKeepsTimeSpentOnTheLiveBoard() = SessionFixture("mines").use { fixture ->
        with(fixture) {
            val main = shadowOf(Looper.getMainLooper())
            assertNull(controller.loadFromGameIdOrSave("4x4:u8000"))
            val ts = controller.boardGeometry.tileSize
            val mine = 8f + 0.5f * ts
            controller.onTap(mine, mine, true, view)
            val moves = SgtpSave.parse(checkNotNull(controller.exportSgtp())).values("MOVE")
            val start = 8f + 1.5f * ts
            controller.onBeginStroke(start, start, start + ts, start, view)
            main.idleFor(Duration.ofSeconds(3))
            assertEquals(3, controller.hud.elapsedSeconds)
            controller.onCancelStroke()
            assertEquals(moves, SgtpSave.parse(checkNotNull(controller.exportSgtp())).values("MOVE"))
            assertTime(3)
            main.idleFor(Duration.ofSeconds(1))
            assertTime(4)
            controller.onPauseOrStop()
            controller.startOrResume()
            assertTime(4)
        }
    }

    @Test
    fun undoAfterWinningKeepsTheFinalMinesTime() = SessionFixture("mines").use { fixture ->
        with(fixture) {
            assertNull(controller.loadFromGameIdOrSave("4x4:u8000"))
            val ts = controller.boardGeometry.tileSize
            val mine = 8f + 0.5f * ts
            val safe = 8f + 3.5f * ts
            assertNull(storage.loadStats("mines").bestSeconds)
            controller.onTap(mine, mine, true, view)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
            assertTime(2)
            controller.onTap(safe, safe, false, view)
            assertEquals(1, controller.hud.status)
            assertEquals(2, storage.loadStats("mines").bestSeconds)
            controller.undo(view)
            assertEquals(0, controller.hud.status)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))
            assertTime(2)
        }
    }
}
