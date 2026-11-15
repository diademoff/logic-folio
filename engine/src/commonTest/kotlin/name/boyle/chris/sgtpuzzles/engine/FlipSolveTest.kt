package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FlipSolveTest {
    @Test
    fun `canceling a hint during the search preserves history and allows a retry`() {
        // Two independent lights and six free clicks give 64 candidate masks.
        val game = Midend.fromGameId(Flip, "4x2:8040804080408040,c0")
        val before = game.serialise()
        val token = object : Cancellation() {
            var checks = 0
            override fun check() {
                if (++checks == 32) cancel()
                super.check()
            }
        }
        assertFailsWith<GenerationCancelled> { game.solveAttempt(token) }
        assertEquals(before, game.serialise())
        assertNull(game.solveAttempt())
        assertEquals("S11000000", game.serialise().value("SOLVE"))
    }

    @Test
    fun `the hint uses the fewest clicks even when the first solution is longer`() {
        val game = Midend.fromGameId(Flip, "4x1:84c1,d")
        assertNull(game.solveAttempt(Cancellation()))
        assertEquals("S0011", game.serialise().value("SOLVE"))
    }

    @Test
    fun `too many masks gives a distinct error without publishing a partial hint`() {
        // Four independent effects repeated nine times leave 32 free clicks.
        val matrix = "800000000400000000200000000100000000".repeat(9)
        val game = Midend.fromGameId(Flip, "6x6:$matrix,f00000000")
        val before = game.serialise()
        val token = object : Cancellation() {
            var checks = 0
            override fun check() {
                check(++checks < 256) { "Solver entered the exponential search" }
            }
        }
        val tooLong = "Finding the shortest solution would take too long"
        assertEquals(tooLong, game.solveAttempt(token))
        assertEquals(before, game.serialise())

        // The 22-bit counter fits an Int but the full search exceeds the budget.
        val smaller = "800000400000".repeat(12)
        assertEquals(tooLong, Midend.fromGameId(Flip, "6x4:$smaller,c00000").solveAttempt(token))

        val impossible = Midend.fromGameId(Flip, "6x6:$matrix,080000000")
        assertEquals("No solution exists for this position", impossible.solveAttempt(token))
        val solved = Midend.fromGameId(Flip, "6x6:$matrix,000000000")
        assertNull(solved.solveAttempt(token))
        assertEquals("S" + "0".repeat(36), solved.serialise().value("SOLVE"))
    }

    @Test
    fun `all presets produce a hint that clears every light`() {
        for (preset in Flip.presets()) {
            val game = Midend.newGame(Flip, preset.params, "42")
            var state = game.state as Flip.State
            assertNull(game.solveAttempt(Cancellation()), preset.title)
            val mask = assertNotNull(game.serialise().value("SOLVE"), preset.title)
            assertEquals(Flip.solve(state), mask, preset.title)
            for ((i, bit) in mask.drop(1).withIndex()) {
                if (bit == '1') {
                    val move = "M${i % state.width},${i / state.width}"
                    state = Flip.executeMove(state, move) as Flip.State
                }
            }
            assertTrue(state.grid.all { it.toInt() and 1 == 0 }, preset.title)
        }
    }
}
