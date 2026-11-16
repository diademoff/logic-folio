package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class MinesCancellationTest {
    @Test
    fun `canceling an uncover between two presses consumes the first release`() {
        val game = Midend.newGame(Mines, "9x9n35", "18")
        val before = game.serialise()
        game.processKey(18, 18, Buttons.LEFT_BUTTON, 20)
        val token = Cancellation().apply { cancel() }
        assertFailsWith<GenerationCancelled> {
            Mines.withGenerationCancellation(game.state, token) {
                game.processKey(18, 18, Buttons.LEFT_BUTTON, 20)
            }
        }
        assertEquals(KeyOutcome.Unused, game.processKey(18, 18, Buttons.LEFT_RELEASE, 20))
        assertEquals(before, game.serialise())
        uncover(game)
        assertEquals("0,0,mf4ac480d0763fb8209c80", game.desc)
    }

    @Test
    fun `canceling a first uncover leaves the pending layout and seed intact`() {
        // This first uncover needs 103 attempts.
        val game = Midend.newGame(Mines, "9x9n35", "18")
        val before = game.serialise()
        val layout = (game.state as Mines.State).layout
        val rng = layout.rs!!.encodeState()
        val token = object : Cancellation() {
            var checks = 0
            override fun check() {
                if (++checks == 3) cancel()
                super.check()
            }
        }
        assertFailsWith<GenerationCancelled> {
            Mines.withGenerationCancellation(game.state, token) { uncover(game) }
        }
        assertEquals(before, game.serialise())
        assertNull(layout.mines)
        assertEquals(rng, layout.rs!!.encodeState())
        assertEquals(KeyOutcome.Unused, game.processKey(18, 18, Buttons.LEFT_RELEASE, 20))
        uncover(game)
        assertEquals("0,0,mf4ac480d0763fb8209c80", game.desc)
        assertEquals(2, game.statePos)
    }

    private fun uncover(game: Midend) {
        game.processKey(18, 18, Buttons.LEFT_BUTTON, 20)
        game.processKey(18, 18, Buttons.LEFT_RELEASE, 20)
    }
}
