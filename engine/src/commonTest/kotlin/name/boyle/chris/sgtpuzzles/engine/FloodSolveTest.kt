package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class FloodSolveTest {
    @Test
    fun `canceling a color search preserves the board and the next solve`() {
        // Nine moves cross the ten diagonal bands. Check inside the lookahead.
        val game = Midend.fromGameId(Flood, "6x5c10m0:012345123456234567345678456789,9")
        val before = game.serialise()
        val state = game.state.copy()
        val token = object : Cancellation() {
            var checks = 0
            override fun check() {
                if (++checks == 32) cancel()
                super.check()
            }
        }
        assertFailsWith<GenerationCancelled> { game.solveAttempt(token) }
        assertEquals(before, game.serialise())
        assertEquals(state, game.state)
        assertNull(game.solveAttempt())
        assertEquals("S1,2,3,4,5,6,7,8,9", game.serialise().value("SOLVE"))
    }
}
