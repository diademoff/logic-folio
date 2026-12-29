package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SlantFeedbackTest {
    @Test
    fun `both pointer buttons draw the diagonal named by speech`() {
        val game = Midend.fromGameId(Slant, "2x2:i")
        game.tap(0, Buttons.LEFT_BUTTON)
        game.tap(1, Buttons.RIGHT_BUTTON)
        assertEquals(listOf("backslash", "slash", "blank", "blank"), game.shapes())
        assertContentEquals(intArrayOf(1, -1, 0, 0), game.snapshot().cells)

        game.tap(0, Buttons.LEFT_BUTTON)
        game.tap(1, Buttons.LEFT_BUTTON)
        assertEquals(listOf("slash", "blank", "blank", "blank"), game.shapes())
        assertContentEquals(intArrayOf(-1, 0, 0, 0), game.snapshot().cells)
    }

    @Test
    fun `correcting a misplaced slash clears the four affected clues and allows a win`() {
        // All four diagonals must meet at the center.
        val game = Midend.fromGameId(Slant, "2x2:101040101")
        game.tap(0, Buttons.RIGHT_BUTTON)
        val wrong = game.snapshot()
        assertEquals(listOf(0, 1, 3, 4), wrong.clueError.indices.filter { wrong.clueError[it] })
        assertEquals(listOf(5, 7), wrong.clueDone.indices.filter { wrong.clueDone[it] })

        game.tap(0, Buttons.RIGHT_BUTTON)
        val corrected = game.snapshot()
        assertFalse(corrected.clueError.any { it })
        assertTrue(corrected.clueDone[0])
        assertFalse(corrected.clueDone[4])
        assertFalse(corrected.completed)

        game.tap(1, Buttons.RIGHT_BUTTON)
        game.tap(2, Buttons.RIGHT_BUTTON)
        game.tap(3, Buttons.LEFT_BUTTON)
        val solved = game.snapshot()
        assertEquals(1, game.status())
        assertTrue(solved.completed)
        assertTrue(solved.clueDone.all { it })
        assertFalse(solved.clueError.any { it })
        assertFalse(solved.cellLoopError.any { it })
    }

    @Test
    fun `a closed diamond marks only its four diagonals and blocks completion`() {
        val game = Midend.fromGameId(Slant, "3x2:l")
        // The two diagonals in the first column touch the diamond at its left vertex.
        for (cell in listOf(0, 2, 4)) game.tap(cell, Buttons.LEFT_BUTTON)
        for (cell in listOf(1, 3, 5)) game.tap(cell, Buttons.RIGHT_BUTTON)
        val loop = game.snapshot()
        assertContentEquals(intArrayOf(1, -1, 1, -1, 1, -1), loop.cells)
        assertContentEquals(booleanArrayOf(false, true, true, false, true, true), loop.cellLoopError)
        assertFalse(loop.completed)
        assertEquals(0, game.status())

        game.tap(5, Buttons.RIGHT_BUTTON)
        val opened = game.snapshot()
        assertFalse(opened.cellLoopError.any { it })
        assertTrue(opened.completed)
    }

    private fun Midend.tap(index: Int, button: Int) {
        val cell = Slant.spokenBoard(state, ui, tileSize).units[index]
        val x = cell.left + cell.width / 2
        val y = cell.top + cell.height / 2
        val release = if (button == Buttons.LEFT_BUTTON) Buttons.LEFT_RELEASE else Buttons.RIGHT_RELEASE
        assertEquals(KeyOutcome.SomeEffect, processKey(x, y, button, tileSize))
        processKey(x, y, release, tileSize)
    }

    private fun Midend.shapes() =
        Slant.spokenBoard(state, ui, tileSize).units.map { it.text.substringBefore(',') }

    private fun Midend.snapshot() =
        BoardSnapshotFactory.capture(Slant, state, ui, tileSize) as SlantSnapshot
}
