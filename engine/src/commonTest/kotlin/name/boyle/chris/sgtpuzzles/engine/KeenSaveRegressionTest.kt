package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KeenSaveRegressionTest {
    @Test
    fun `multiplication clues survive save and restart on the easy preset`() {
        checkClues("5dem")
    }

    @Test
    fun `multiplication clues survive save and restart on the normal preset`() {
        checkClues("6dnm")
    }

    private fun checkClues(params: String) {
        val original = Midend.newGame(Keen, params, "42")
        val expected = Keen.spokenBoard(original.state, original.ui, 32)
        assertTrue(expected.units.any { it.text.endsWith(" times") })
        val imported = Midend.fromGameId(Keen, original.id())
        assertEquals(expected, Keen.spokenBoard(imported.state, imported.ui, 32))
        val save = original.serialise()
        val restored = Midend.fromSave(Keen, SgtpSave.parse(save.serialise()))
        assertEquals(save, restored.serialise())
        assertEquals(original.id(), restored.id())
        assertEquals(expected, Keen.spokenBoard(restored.state, restored.ui, 32))
        original.processKey(0, 0, 'm'.code, 32)
        val moved = Midend.fromSave(Keen, original.serialise())
        assertEquals(
            Keen.spokenBoard(original.state, original.ui, 32),
            Keen.spokenBoard(moved.state, moved.ui, 32),
        )
        assertTrue(moved.restart())
        assertEquals(expected, Keen.spokenBoard(moved.state, moved.ui, 32))
        val restarted = Midend.fromSave(Keen, moved.serialise())
        assertEquals(expected, Keen.spokenBoard(restarted.state, restarted.ui, 32))
    }
}
