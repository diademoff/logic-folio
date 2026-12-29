package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class SoloFeedbackTest {
    @Test
    fun `a hint points at the editable duplicate even when the given comes first`() {
        val board = Midend.fromGameId(Solo, "2x2:1o")
        val state = assertNotNull(Solo.executeMove(board.state, "R1,0,1"))
        assertEquals(listOf(0, 1), conflicts(state))
        assertEquals(listOf(1), spokenErrors(state))

        val corrected = assertNotNull(Solo.executeMove(state, "R1,0,2"))
        assertEquals(emptyList(), spokenErrors(corrected))
    }

    @Test
    fun `the center of an X board can conflict on either diagonal`() {
        // The matching entries share no row, column, or box.
        for ((x, y) in listOf(0 to 0, 7 to 1)) {
            val board = Midend.fromGameId(Solo, "3x3x:zzzc")
            val first = assertNotNull(Solo.executeMove(board.state, "R$x,$y,5"))
            val duplicate = assertNotNull(Solo.executeMove(first, "R4,4,5"))
            assertEquals(listOf(y * 9 + x, 40), conflicts(duplicate))
            assertEquals(conflicts(duplicate), spokenErrors(duplicate))

            val corrected = assertNotNull(Solo.executeMove(duplicate, "R4,4,6"))
            assertEquals(emptyList(), conflicts(corrected))
        }
    }

    @Test
    fun `different diagonals are separate and classic boards ignore both`() {
        for (params in listOf("3x3x", "3x3")) {
            val board = Midend.fromGameId(Solo, "$params:zzzc")
            val first = assertNotNull(Solo.executeMove(board.state, "R0,0,5"))
            val second = assertNotNull(Solo.executeMove(first, "R7,1,5"))
            assertEquals(emptyList(), conflicts(second))
            if (params == "3x3") {
                assertEquals(emptyList(), conflicts(assertNotNull(Solo.executeMove(second, "R4,4,5"))))
            }
        }
    }

    private fun spokenErrors(state: Game.State): List<Int> {
        val cells = Solo.spokenBoard(state, Solo.newUi(state), Solo.preferredTileSize).units
        return cells.indices.filter { SPOKEN_WRONG in cells[it].text }
    }

    private fun conflicts(state: Game.State): List<Int> {
        val snapshot = BoardSnapshotFactory.capture(Solo, state, Solo.newUi(state), Solo.preferredTileSize) as SoloSnapshot
        return snapshot.errors.indices.filter { snapshot.errors[it] }
    }
}
