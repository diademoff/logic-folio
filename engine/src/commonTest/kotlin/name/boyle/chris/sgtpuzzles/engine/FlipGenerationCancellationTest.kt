package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class FlipGenerationCancellationTest {
    @Test
    fun `random matrix setup stops before the first pick`() {
        stopDuringSetup(random = true)
    }

    @Test
    fun `cross matrix setup stops before drawing the grid`() {
        stopDuringSetup(random = false)
    }

    private fun stopDuringSetup(random: Boolean) {
        val token = object : Cancellation() {
            var checks = 0
            override fun check() {
                if (++checks == 4) cancel()
                super.check()
            }
        }
        assertFailsWith<GenerationCancelled> {
            FlipGeneration.newDesc(16, 16, random, token) {
                error("Matrix setup must stop before any random draws")
            }
        }
    }

    @Test
    fun `random row comparisons stop before the next random draw`() {
        val random = RandomState.fromSeed("42")
        val picks = 4 * 8 * 8 - 2 * (8 + 8)
        var draws = 0
        val token = object : Cancellation() {
            var checks = 0
            override fun check() {
                if (draws == picks && ++checks == 4) cancel()
                super.check()
            }
        }
        assertFailsWith<GenerationCancelled> {
            FlipGeneration.newDesc(8, 8, true, token) {
                check(++draws <= picks) { "Row comparisons must stop before the next draw" }
                random.upto(it)
            }
        }
    }

    @Test
    fun `an interrupted grid stops before drawing every row`() {
        val token = Cancellation()
        var draws = 0
        assertFailsWith<GenerationCancelled> {
            FlipGeneration.newDesc(16, 16, false, token) {
                if (++draws == 1) token.cancel()
                if (draws == 1) 1L else 0L
            }
        }
        assertTrue(draws < 16 * 16)
    }

    @Test
    fun `bitmap encoding observes cancellation after the final grid draw`() {
        val token = Cancellation()
        var draws = 0
        assertFailsWith<GenerationCancelled> {
            FlipGeneration.newDesc(16, 16, false, token) {
                if (++draws == 16 * 16) token.cancel()
                if (draws == 1) 1L else 0L
            }
        }
    }
}
