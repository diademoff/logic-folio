package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LightupGenerationTest {
    @Test
    fun `tiny grids with only basic deductions cannot request a harder puzzle`() {
        for (text in listOf("2x2b90s0d1", "2x2b20s0d1", "3x3b90s0d2")) {
            val params = Lightup.decodeParams(text)
            assertNotNull(Lightup.validateParams(params, true), text)
            assertNull(Lightup.validateParams(params, false), text)
        }
        assertNull(Lightup.validateParams(Lightup.decodeParams("2x2b90s0d0"), true))
    }

    @Test
    fun `a board with no playable cells cannot start a game`() {
        val params = Lightup.decodeParams("2x2b100s0d0")
        assertNotNull(Lightup.validateParams(params, true))
        assertNull(Lightup.validateParams(params, false))
    }

    @Test
    fun `two remaining white cells cannot require advanced deductions`() {
        for (text in listOf("3x3b80s0d1", "3x3b90s1d2", "2x3b90s2d1")) {
            assertNotNull(Lightup.validateParams(Lightup.decodeParams(text), true), text)
        }
    }

    @Test
    fun `one white square reflected across an odd board can only make an easy puzzle`() {
        for (text in listOf("2x3b90s3d1", "3x2b90s3d1", "5x6b89s3d2", "5x5b89s3d1")) {
            val params = Lightup.decodeParams(text)
            assertNotNull(Lightup.validateParams(params, true), text)
            assertNull(Lightup.validateParams(params, false), text)
        }
        for (text in listOf("2x3b90s3d0", "5x6b88s3d2", "6x6b89s3d1", "6x6b89s4d1", "5x5b90s4d1")) {
            assertNull(Lightup.validateParams(Lightup.decodeParams(text), true), text)
        }
    }

    @Test
    fun `a generator stuck at its final wall density reports a failure`() {
        // A 3x3 quarter turn leaves either isolated corners or a cross.
        // Neither can require a recursive guess. Bound the test by work
        // so an unbounded retry loop fails even without a timeout.
        val params = Lightup.decodeParams("3x3b90s4d2")
        val token = object : Cancellation() {
            var checks = 0
            override fun check() {
                if (++checks > 4096 * 10) cancel()
                super.check()
            }
        }
        assertFailsWith<IllegalArgumentException> {
            Lightup.newDesc(params, RandomState.fromSeed("42"), token)
        }
        assertTrue(token.checks > 0)
    }

    @Test
    fun `half turns on an odd grid leave at least one playable cell`() {
        val game = Midend.newGame(Lightup, "2x3b90s2d0", "4")
        val state = game.state as Lightup.State
        assertTrue(state.flags.any { it and Lightup.F_BLACK == 0 }, game.id())
    }
}
