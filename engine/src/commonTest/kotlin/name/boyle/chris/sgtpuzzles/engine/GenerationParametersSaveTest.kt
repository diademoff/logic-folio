package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GenerationParametersSaveTest {
    @Test
    fun `all presets encode valid long and short term parameters`() {
        for (game in PortedGames.all) {
            for (preset in game.presets()) {
                val label = "${game.backendName} ${preset.params}"
                val current = game.decodeParams(preset.params)
                assertNull(game.validateParams(current, true), label)
                val params = Midend.longTermParams(game, current)
                val saved = game.decodeParams(game.encodeParams(params, true))
                val savedCurrent = game.decodeParams(game.encodeParams(current, true))
                assertNull(game.validateParams(saved, true), label)
                assertNull(game.validateParams(savedCurrent, false), label)
                val short = game.encodeParams(current, false)
                assertEquals(short, game.encodeParams(saved, false), label)
                assertEquals(short, game.encodeParams(savedCurrent, false), label)
                val legacy = game.decodeParams(game.encodeParams(game.decodeParams(short), true))
                assertEquals(short, game.encodeParams(legacy, false), label)
            }
        }
    }

    @Test
    fun `Pegs random preset survives a save when the cross shape cannot fit`() {
        checkRoundTrip(Pegs, "5x5random", "5x5cross")
    }

    @Test
    fun `wrapping Net with two columns survives a save`() {
        checkRoundTrip(Net, "2x5wa", "2x5w")
    }

    @Test
    fun `small Light Up without symmetry survives a save`() {
        checkRoundTrip(Lightup, "2x2b90s0d0", "2x2b20s3d0")
    }

    @Test
    fun `a two color Same Game board can be shared and reloaded`() {
        checkRoundTrip(SameGame, "5x5c2s2r", "5x5c2s2")
    }

    private fun checkRoundTrip(game: Game, full: String, legacyParams: String) {
        val original = Midend.newGame(game, full, "42")
        val save = original.serialise()
        val restored = Midend.fromSave(game, SgtpSave.parse(save.serialise()))
        assertNull(game.validateParams(restored.params, true))
        assertEquals(save, restored.serialise())
        val legacy = SgtpSave.of(save.records.map {
            if (it.key == "PARAMS") it.copy(value = legacyParams) else it
        })
        assertEquals(save, Midend.fromSave(game, legacy).serialise())
        val imported = Midend.fromGameId(game, original.id())
        assertEquals(original.id(), Midend.fromSave(game, imported.serialise()).id())
    }
}
