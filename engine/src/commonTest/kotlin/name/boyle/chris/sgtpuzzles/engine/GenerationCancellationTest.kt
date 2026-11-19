package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class GenerationCancellationTest {
    @Test
    fun `every backend stops a canceled generation`() {
        val ignored = PortedGames.all.filter { game ->
            val cancel = Cancellation().apply { cancel() }
            try {
                game.newDesc(game.defaultParams(), RandomState.fromSeed("42"), cancel)
                true
            } catch (_: GenerationCancelled) {
                false
            }
        }
        assertEquals(emptyList(), ignored.map { it.backendName })
    }

    @Test
    fun `a canceled result cannot become a live game`() {
        val token = Cancellation()
        val game = object : Game by Mines {
            override fun newDesc(params: Game.Params, random: RandomState, cancel: Cancellation): Description {
                val desc = Mines.newDesc(params, random)
                cancel.cancel()
                return desc
            }
        }
        assertFailsWith<GenerationCancelled> {
            Midend.newGame(game, "9x9n10", "42", cancel = token)
        }
    }

    @Test
    fun `long shuffles and clue removal stop after work begins`() {
        val cases = listOf(
            Fifteen to "4x4",
            Flip to "3x3r",
            Flood to "4x4c3",
            Galaxies to "3x3",
            Keen to "3",
            Magnets to "4x4",
            Pegs to "5x5random",
            Range to "3x3",
            Rect to "7x7",
            SameGame to "5x5c3s2",
            Signpost to "4x4c",
            Sixteen to "3x3m10",
            Slant to "4x4de",
            Solo to "2x2",
            Tracks to "4x4",
            Twiddle to "3x3n2m10",
            Undead to "3x3de",
            Unequal to "3",
        )
        for ((game, params) in cases) {
            val random = RandomState.fromSeed("42")
            val start = random.encodeState()
            val token = object : Cancellation() {
                override fun check() {
                    if (random.encodeState() != start) cancel()
                    super.check()
                }
            }
            assertFailsWith<GenerationCancelled>(game.backendName) {
                game.newDesc(game.decodeParams(params), random, token)
            }
        }
    }

    @Test
    fun `Light Up checks cancellation between attempts`() {
        val cancel = object : Cancellation() {
            var checks = 0
            override fun check() {
                if (++checks == 3) cancel()
                super.check()
            }
        }
        // The first density gives zero walls, so the first two attempts
        // cannot produce a unique solution.
        assertFailsWith<GenerationCancelled> {
            Lightup.newDesc(Lightup.decodeParams("4x4b5s0d0"), RandomState.fromSeed("42"), cancel)
        }
        assertEquals(3, cancel.checks)
    }
}
