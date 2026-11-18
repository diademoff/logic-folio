package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class PartialGameIdSaveTest {
    @Test
    fun `a narrow Pegs ID survives canceling a drag and replaying a jump`() {
        checkPegs("3x1:PPH", 32)
    }

    @Test
    fun `a small square Pegs ID survives canceling a drag and replaying a jump`() {
        checkPegs("3x3:OOOPPHOOO", 64)
    }

    private fun checkPegs(id: String, y: Int) {
        val restored = cancelDrag(Pegs, id, y)
        restored.processKey(32, y, Buttons.LEFT_BUTTON, 32)
        restored.processKey(96, y, Buttons.LEFT_RELEASE, 32)
        assertEquals(2, restored.statePos)
        val played = restored.serialise()
        assertEquals(played, Midend.fromSave(Pegs, played).serialise())
    }

    @Test
    fun `a two-symbol Killer Solo ID survives canceling a drag`() {
        cancelDrag(Solo, "2jk:1c,b__,b__,3a3a", 32)
    }

    private fun cancelDrag(game: Game, id: String, y: Int): Midend {
        val original = Midend.fromGameId(game, id)
        val snapshot = original.serialise()
        original.processKey(32, y, Buttons.LEFT_BUTTON, 32)
        original.processKey(96, y, Buttons.LEFT_DRAG, 32)
        val restored = Midend.fromSave(game, SgtpSave.parse(snapshot.serialise()))
        assertEquals(id, restored.id())
        assertEquals(KeyOutcome.Unused, restored.processKey(96, y, Buttons.LEFT_RELEASE, 32))
        assertEquals(snapshot, restored.serialise())
        return restored
    }

    @Test
    fun `old short Pegs IDs accept the original cross default only`() {
        val original = Midend.fromGameId(Pegs, "3x1:PPH")
        val save = original.serialise()
        val legacy = withParams(save, "3x1cross")
        assertEquals(original.id(), Midend.fromSave(Pegs, legacy).id())
        assertFailsWith<IllegalStateException> {
            Midend.fromSave(Pegs, withParams(save, "3x1octagon"))
        }
        assertFailsWith<IllegalStateException> {
            Midend.fromSave(Pegs, SgtpSave.of(legacy.records + SaveRecord("SEED", "42")))
        }
    }

    @Test
    fun `different generation settings on the same board are valid`() {
        for ((game, text) in listOf(Pegs to "7x7octagon", Mines to "9x9n35")) {
            val save = Midend.newGame(game, text, "42").serialise()
            assertNotEquals(save.value("PARAMS"), save.value("CPARAMS"))
            assertEquals(save, Midend.fromSave(game, save).serialise())
        }
    }

    @Test
    fun `an inconsistent state count is rejected before building the history`() {
        val save = Midend.newGame(Pegs, "7x7cross", "42").serialise()
        val malformed = SgtpSave.of(save.records.map {
            if (it.key == "NSTATES") it.copy(value = "65536") else it
        })
        val game = object : Game by Pegs {
            var built = false
            override fun newState(params: Game.Params, desc: String): Game.State {
                built = true
                return Pegs.newState(params, desc)
            }
        }
        assertFailsWith<IllegalArgumentException> { Midend.fromSave(game, malformed) }
        assertFalse(game.built)
    }

    @Test
    fun `Pegs rejects a valid cross with a different width`() {
        val original = Midend.newGame(Pegs, "7x7cross", "42")
        rejectMismatch(original, "5x7cross")
    }

    @Test
    fun `Mines rejects a valid parameter set for a different layout size`() {
        val original = Midend.fromGameId(Mines, "4x4:0,0,me36a")
        rejectMismatch(original, "9x9n10")
    }

    private fun rejectMismatch(original: Midend, text: String) {
        val game = original.game
        assertNull(game.validateParams(game.decodeParams(text), true))
        assertFailsWith<IllegalStateException> {
            Midend.fromSave(game, withParams(original.serialise(), text))
        }
    }

    private fun withParams(save: SgtpSave, text: String): SgtpSave =
        SgtpSave.of(save.records.map { if (it.key == "PARAMS") it.copy(value = text) else it })
}
