package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class MinesSaveRegressionTest {
    @Test
    fun `narrow custom boards round trip through saves and game IDs`() {
        for (text in listOf("2x10n1a", "10x2n1a", "1x20n1a")) {
            val original = Midend.newGame(Mines, text, "42")
            for (game in listOf(original, Midend.fromGameId(Mines, original.id()))) {
                val save = game.serialise()
                val restored = Midend.fromSave(Mines, SgtpSave.parse(save.serialise()))
                assertEquals(game.id(), restored.id(), text)
                assertEquals(save, restored.serialise(), text)
                assertNull(Mines.validateParams(restored.params, true), text)
            }
        }
    }

    @Test
    fun `old narrow board saves recover the default mine count without changing play`() {
        val game = Midend.newGame(Mines, "2x10n1a", "42")
        game.processKey(18, 18, Buttons.RIGHT_BUTTON, 20)
        game.processKey(18, 18, Buttons.RIGHT_RELEASE, 20)
        assertEquals(2, game.statePos)
        val legacy = withParams(game.serialise(), "2x10n2")
        val restored = Midend.fromSave(Mines, legacy)
        assertNull(Mines.validateParams(restored.params, true))
        assertEquals("2x10n1a", restored.serialise().value("CPARAMS"))
        assertEquals(game.id(), restored.id())
        assertEquals(game.textFormat(), restored.textFormat())
        assertEquals(game.statePos, restored.statePos)
        assertFailsWith<IllegalStateException> { Midend.fromSave(Mines, withParams(legacy, "2x10n99")) }
        assertFailsWith<IllegalStateException> { Midend.fromSave(Mines, withParams(legacy, "2x20n4")) }
    }

    private fun withParams(save: SgtpSave, text: String): SgtpSave =
        SgtpSave.of(save.records.map { if (it.key == "PARAMS") it.copy(value = text) else it })
}
