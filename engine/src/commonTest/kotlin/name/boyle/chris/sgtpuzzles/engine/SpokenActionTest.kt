package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SpokenActionTest {
    private val tile = 48

    private fun Midend.units() = game.spokenBoard(state, ui, tile).units

    private fun Midend.activate(unit: SpokenUnit, label: String) {
        val action = assertNotNull(unit.actions.singleOrNull { it.label == label }, "$label on $unit")
        val x = unit.left + unit.width / 2
        val y = unit.top + unit.height / 2
        val before = statePos
        processKey(x, y, action.button, tile)
        processKey(x, y, action.button + Buttons.LEFT_RELEASE - Buttons.LEFT_BUTTON, tile)
        assertEquals(before + 1, statePos, "$label on ${unit.text}")
    }

    // Both paths to a mark must agree. Clearing either mark restores the original board.
    private fun Midend.checkMarks(
        first: String,
        second: String,
        clearFirst: String = "Clear",
        clearSecond: String = "Clear",
        target: (SpokenUnit) -> Boolean = { it.row == 1 && it.column == 1 },
    ) {
        fun play(label: String): Game.State {
            activate(units().single(target), label)
            return state
        }

        val empty = state
        val a = play(first)
        val b = play(second)
        assertNotEquals(empty, a)
        assertNotEquals(empty, b)
        assertNotEquals(a, b)
        assertEquals(empty, play(clearSecond), "$clearSecond after $second")
        assertEquals(b, play(second), second)
        assertEquals(a, play(first), first)
        assertEquals(empty, play(clearFirst), "$clearFirst after $first")
    }

    @Test
    fun `Tents actions follow the current mark`() {
        Midend.fromGameId(Tents, "4x4:aecd,1,0,1,1,1,1,0,1").checkMarks("Tent", "Green")
    }

    @Test
    fun `Lightup actions follow the current mark`() {
        Midend.fromGameId(Lightup, "4x4:a3bBg0c").checkMarks("Light", "No light")
    }

    @Test
    fun `Singles distinguishes restoring a number from removing a circle`() {
        Midend.fromGameId(Singles, "4x4:3344123424333324").checkMarks("Black", "Circle", "Restore", "Remove")
    }

    @Test
    fun `cursor labels follow the same cycle in Lightup and Singles`() {
        fun Midend.checkLabels(
            label: (Game.Ui, Game.State, Int) -> String,
            vararg expected: Pair<String, String>,
        ) {
            game.setCursorVisible(ui, true)
            for ((primary, alternate) in expected) {
                assertEquals(primary, label(ui, state, Buttons.CURSOR_SELECT))
                assertEquals(alternate, label(ui, state, Buttons.CURSOR_SELECT2))
                processKey(0, 0, Buttons.CURSOR_SELECT, tile)
            }
        }
        Midend.fromGameId(Lightup, "4x4:a3bBg0c").checkLabels(
            Lightup::currentKeyLabel, "Light" to "Mark", "Mark" to "Clear", "Clear" to "Light",
        )
        Midend.fromGameId(Singles, "4x4:3344123424333324").checkLabels(
            Singles::currentKeyLabel, "Black" to "Circle", "Circle" to "Restore", "Remove" to "Black",
        )
    }

    @Test
    fun `Palisade actions follow the current border in either direction`() {
        for (edge in listOf("row 1 and row 2, column 1", "column 1 and column 2, row 1")) {
            Midend.fromGameId(Palisade, "3x3n3:3b3b3").checkMarks("Line", "Cross") {
                it.text.startsWith("Border between $edge,")
            }
        }
    }

    @Test
    fun `Netslide names the direction the wires move on every side`() {
        // The top-left wire tile is unique. Follow it through each wraparound.
        val m = Midend.fromGameId(Netslide, "3x3m1:c159d6234")
        val origin = (m.state as Netslide.State).tileAt(0, 0)
        val row = mapOf("Slide left" to (2 to 0), "Slide right" to (1 to 0))
        val column = mapOf("Slide up" to (0 to 2), "Slide down" to (0 to 1))
        val bands = mapOf(
            "Row 1, left band" to row, "Row 1, right band" to row,
            "Column 1, top band" to column, "Column 1, bottom band" to column,
        )
        val units = m.units()
        for ((band, directions) in bands) {
            val unit = units.single { it.text.startsWith(band) }
            for ((label, destination) in directions) {
                m.activate(unit, label)
                val (x, y) = destination
                assertEquals(origin, (m.state as Netslide.State).tileAt(x, y), "$label on $band")
                assertTrue(m.undo())
            }
        }
        for (unit in units) {
            if (unit.text.startsWith("Row 2,") || unit.text.startsWith("Column 2,")) {
                assertTrue(unit.actions.isEmpty(), "The center line cannot slide")
            }
        }
    }

    private fun Midend.checkCursor(vararg keys: Int) {
        for (key in keys) processKey(0, 0, key, tile)
        val cursor = assertNotNull(game.cursorLocation(ui, state, tile))
        val unit = units().single()
        val x = cursor.left + cursor.width / 2
        val y = cursor.top + cursor.height / 2
        assertTrue(x in unit.left until unit.left + unit.width && y in unit.top until unit.top + unit.height)
        assertEquals(2, unit.actions.size, unit.text)
    }

    @Test
    fun `large Netslide boards expose the band under the cursor`() {
        val m = Midend.newGame(Netslide, "19x19m1", "71038")
        m.checkCursor(Buttons.CURSOR_RIGHT)
        m.checkCursor(Buttons.CURSOR_LEFT, Buttons.CURSOR_LEFT, Buttons.CURSOR_DOWN)
    }

    @Test
    fun `large Palisade boards expose the selected edge even where it overlaps a cell`() {
        val id = "15x12n15:" + ("3" + "2".repeat(13) + "3").repeat(12)
        Midend.fromGameId(Palisade, id).checkCursor(Buttons.CURSOR_DOWN)
        Midend.fromGameId(Palisade, id).checkCursor(Buttons.CURSOR_RIGHT)
    }
}
