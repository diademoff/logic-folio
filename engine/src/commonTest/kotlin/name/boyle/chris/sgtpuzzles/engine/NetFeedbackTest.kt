package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NetFeedbackTest {
    @Test
    fun `blank tiles do not count toward the number of wires`() {
        val game = Midend.fromGameId(Net, "3x3:000015004")
        val board = game.snapshot()
        assertEquals("Active: 2/3", game.statusText())
        assertEquals(2f / 3, board.progress)
        assertEquals(listOf(4, 5), board.powered.indices.filter { board.powered[it] })
    }

    @Test
    fun `rotating the source disconnects both arms and history restores their power`() {
        // The middle row is isolated from the two pairs of rows above and below it.
        val game = Midend.fromGameId(Net, "5x5:1555c355563555c9555c35554")
        val row = setOf(10, 11, 12, 13, 14)
        game.assertFeedback(row)

        game.key(Buttons.CURSOR_SELECT)
        game.assertFeedback(setOf(12))
        assertTrue(game.undo())
        game.assertFeedback(row)
        assertTrue(game.redo())
        game.assertFeedback(setOf(12))
    }

    @Test
    fun `loop warnings follow the preference and spare the powered branch`() {
        // The two middle columns form a square with a single spur to the right.
        val game = Midend.fromGameId(Net, "4x2:99c42374")
        val loop = setOf(1, 2, 5, 6)
        val powered = loop + 7
        game.assertFeedback(powered, errors = loop)

        // Moving the source out of the loop leaves the same warning on unpowered wires.
        repeat(2) { game.key(Buttons.CURSOR_LEFT or Buttons.MOD_CTRL) }
        val leftColumn = setOf(0, 4)
        game.assertFeedback(leftColumn, errors = loop)
        assertNull(game.applyPrefs("unlocked-loops=false\n"))
        game.assertFeedback(leftColumn)
        assertNull(game.applyPrefs("unlocked-loops=true\n"))
        game.assertFeedback(leftColumn, errors = loop)
    }

    @Test
    fun `locked wires warn at barriers and at locked neighbors without a return wire`() {
        // The source points up at a barrier. Its left neighbor points at the source.
        val game = Midend.fromGameId(Net, "3x2:9ahc324")
        val source = setOf(4)
        game.key(Buttons.CURSOR_LEFT)
        game.key(Buttons.CURSOR_SELECT2)
        game.assertFeedback(source)

        game.key(Buttons.CURSOR_RIGHT)
        game.key(Buttons.CURSOR_SELECT2)
        game.assertFeedback(source, errors = setOf(3, 4))

        game.key(Buttons.CURSOR_LEFT)
        game.key(Buttons.CURSOR_SELECT2)
        game.assertFeedback(source, errors = setOf(4))
    }

    @Test
    fun `speech and actions track the shifted origin while power follows the source across a seam`() {
        val game = Midend.fromGameId(Net, "3x3w:15c653354")
        game.key(Buttons.CURSOR_SELECT2)
        game.key(Buttons.CURSOR_RIGHT or Buttons.MOD_SHFT)
        game.key(Buttons.CURSOR_DOWN or Buttons.MOD_SHFT)
        val corner = game.assertFeedback(setOf(4), spokenPowered = setOf(0)).first()
        assertTrue("cursor" in corner.text)
        assertEquals(
            Game.CursorRect(corner.left, corner.top, corner.width, corner.height),
            Net.cursorLocation(game.ui, game.state, game.tileSize),
        )
        val unlock = corner.actions.single()
        assertEquals("Unlock", unlock.label)
        assertTrue(game.snapshot().locked[4])
        val x = corner.left + corner.width / 2
        val y = corner.top + corner.height / 2
        game.processKey(x, y, unlock.button, game.tileSize)
        game.processKey(x, y, Buttons.RIGHT_RELEASE, game.tileSize)
        assertFalse(game.snapshot().locked[4])

        // The rightmost tile reaches the leftmost across the seam and the row above.
        game.key(Buttons.CURSOR_RIGHT or Buttons.MOD_CTRL)
        game.assertFeedback(setOf(0, 1, 2, 3, 5), spokenPowered = setOf(1, 2, 6, 7, 8))
    }

    private fun Midend.key(button: Int) {
        assertEquals(KeyOutcome.SomeEffect, processKey(0, 0, button, tileSize))
    }

    private fun Midend.snapshot() =
        BoardSnapshotFactory.capture(Net, state, ui, tileSize) as NetSnapshot

    private fun Midend.assertFeedback(
        powered: Set<Int>,
        errors: Set<Int> = emptySet(),
        spokenPowered: Set<Int> = powered,
    ): List<SpokenUnit> {
        val tiles = (state as Net.State).tiles.copyOf()
        assertEquals("Active: ${powered.size}/${tiles.size}", statusText())
        val board = snapshot()
        assertContentEquals(BooleanArray(tiles.size) { it in powered }, board.powered, "power")
        assertContentEquals(BooleanArray(tiles.size) { it in errors }, board.hasError, "errors")
        assertEquals(powered.size.toFloat() / tiles.size, board.progress)

        val units = Net.spokenBoard(state, ui, tileSize).units
        assertEquals(tiles.size, units.size)
        units.forEachIndexed { index, unit ->
            assertEquals(index in spokenPowered, "powered" in unit.text.split(", "), "power at $index")
            assertEquals(index in errors, SPOKEN_WRONG in unit.text, "warning at $index")
        }
        assertContentEquals(tiles, (state as Net.State).tiles)
        return units
    }
}
