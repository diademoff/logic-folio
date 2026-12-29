package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertEquals

class TentsFeedbackTest {
    // Trees at (0,1), (1,2), (3,3). A solution is T0,0;T0,2;T2,3.
    private val initial = Tents.newState(Tents.decodeParams("4x4dt"), "dde_,2,0,1,0,1,0,1,1")

    @Test
    fun `a tent without a tree is wrong even when both clues are met`() {
        assertFeedback("T2,0", cells = listOf(2))
    }

    @Test
    fun `a tree with every adjacent space marked is wrong`() {
        assertFeedback("N3,2;N2,3", cells = listOf(15))
    }

    @Test
    fun `a row with no space left for its tent is wrong`() {
        assertFeedback("N0,0;N1,0;N2,0;N3,0", rows = listOf(0))
    }

    @Test
    fun `a column with one space left for two tents is wrong until a space reopens`() {
        assertFeedback("N0,0;N0,3", columns = listOf(0))
        assertFeedback("N0,0;N0,3;B0,3")
    }

    @Test
    fun `diagonal tents share a corner with a valid tree and an empty cell`() {
        assertFeedback(
            "T0,2;T1,3",
            cells = listOf(8, 13),
            columns = listOf(1),
            cornerOnly = mapOf(9 to Tents.ERR_ADJ_BOTLEFT, 12 to Tents.ERR_ADJ_TOPRIGHT),
        )
    }

    @Test
    fun `grass beside diagonal tents is not an error`() {
        assertFeedback(
            "N0,3;T0,2;T1,3",
            cells = listOf(8, 13),
            columns = listOf(1),
            cornerOnly = mapOf(9 to Tents.ERR_ADJ_BOTLEFT, 12 to Tents.ERR_ADJ_TOPRIGHT),
        )
    }

    private fun assertFeedback(
        move: String,
        cells: List<Int> = emptyList(),
        rows: List<Int> = emptyList(),
        columns: List<Int> = emptyList(),
        cornerOnly: kotlin.collections.Map<Int, Int> = emptyMap(),
    ) {
        val state = Tents.executeMove(initial, move) as Tents.State
        val ui = Tents.newUi(state)
        val size = Tents.preferredTileSize
        val errors = Tents.findErrors(state.width, state.height, state.shared.numbers, state.grid)
        val speech = Tents.spokenBoard(state, ui, size).units
        val snapshot = BoardSnapshotFactory.capture(Tents, state, ui, size) as TentsSnapshot

        // The renderer draws a shared corner in all four tiles around it.
        for ((cell, bit) in cornerOnly) {
            assertEquals(1 shl bit, errors[cell], "Corner at $cell after $move")
        }
        val drawnCells = (cells + cornerOnly.keys).sorted()
        // The engine lists columns before rows. Speech lists rows before columns.
        val area = state.grid.size
        val engineErrors = drawnCells + columns.map { area + it } + rows.map { area + state.width + it }
        val spokenErrors = cells + rows.map { area + it } + columns.map { area + state.height + it }
        assertEquals(engineErrors, errors.indices.filter { errors[it] != 0 }, "Engine after $move")
        assertEquals(spokenErrors, speech.indices.filter { SPOKEN_WRONG in speech[it].text }, "Speech after $move")
        assertEquals(cells, snapshot.cellErrors.indices.filter { snapshot.cellErrors[it] }, "Cells after $move")
        assertEquals(rows, snapshot.rowError.indices.filter { snapshot.rowError[it] }, "Rows after $move")
        assertEquals(columns, snapshot.colError.indices.filter { snapshot.colError[it] }, "Columns after $move")
    }
}
