package com.logicfolio.app.board

import com.logicfolio.app.SessionFixture
import kotlinx.coroutines.runBlocking
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.Mines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BoardLimitSessionTest {

    @Test
    fun oversizedCustomSettingsKeepTheCurrentBoard() {
        checkRejected { fixture ->
            val settings = Mines.configure(Mines.Params(85, 8, 10, true, -1, -1))
            runBlocking { fixture.controller.applyCustomConfig(settings) }
        }
    }

    @Test
    fun oversizedGameIdKeepsTheCurrentBoard() {
        val gameId = Midend.newGame(Mines, "85x8n10", "42").id()
        checkRejected { it.controller.loadFromGameIdOrSave(gameId) }
    }

    @Test
    fun oversizedSaveKeepsTheCurrentBoard() {
        val save = Midend.newGame(Mines, "85x8n10", "42").serialise().serialise()
        checkRejected { it.controller.loadFromGameIdOrSave(save) }
    }

    private fun checkRejected(attempt: (SessionFixture) -> String?) {
        SessionFixture("mines").use { fixture ->
            fixture.loadLesson()
            val controller = fixture.controller
            val frame = requireNotNull(controller.boardSnapshot)
            val previousId = controller.hud.gameId
            assertFalse(attempt(fixture).isNullOrBlank())
            assertFalse(controller.hud.isGenerating)
            assertEquals(previousId, controller.hud.gameId)
            assertSame(frame, controller.boardSnapshot)
        }
    }
}
