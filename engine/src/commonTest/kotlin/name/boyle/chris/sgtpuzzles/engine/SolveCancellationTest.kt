package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SolveCancellationTest {
    @Test
    fun `canceling while applying the solution keeps the redo branch`() {
        val token = Cancellation()
        val backend = object : Game by Fifteen {
            override fun executeMove(state: Game.State, move: String): Game.State? {
                val next = Fifteen.executeMove(state, move)
                if (move == "S") token.cancel()
                return next
            }
        }
        val game = Midend.fromGameId(backend, "2x2:1,2,0,3")
        game.processKey(0, 0, Buttons.CURSOR_DOWN, game.tileSize)
        val moved = game.serialise()
        assertTrue(game.undo())
        val before = game.serialise()
        assertFailsWith<GenerationCancelled> { game.solveAttempt(token) }
        assertEquals(before, game.serialise())
        assertTrue(game.redo())
        assertEquals(moved, game.serialise())
    }
}
