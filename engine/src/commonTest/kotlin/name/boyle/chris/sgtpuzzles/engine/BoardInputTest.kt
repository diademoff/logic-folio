package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BoardInputTest {
    private val tile = 60

    private fun Midend.tap(x: Int, y: Int, button: Int = Buttons.LEFT_BUTTON) {
        processKey(x, y, button, tile)
        processKey(x, y, button + Buttons.LEFT_RELEASE - Buttons.LEFT_BUTTON, tile)
    }

    @Test
    fun unequalHintCanFinishTheLastCell() {
        val board = Midend.fromGameId(Unequal, "3:3,1,2,1,2L,3,2,0U,1,")
        assertEquals(0, board.status())
        board.processKey(0, 0, 'H'.code, tile)
        assertEquals(3, (board.state as Unequal.State).num(1, 2))
        assertEquals(1, board.status())
        board.processKey(0, 0, Buttons.UI_UNDO, tile)
        assertEquals(0, board.status())
        board.processKey(0, 0, Buttons.UI_REDO, tile)
        assertEquals(1, board.status())
    }

    @Test
    fun unequalReplaysEditsAfterAHintInOlderSaves() {
        val board = Midend.fromGameId(Unequal, "3:3,1,2,1,2L,3,2,0U,1,")
        board.processKey(0, 0, 'H'.code, tile)
        val cell = Unequal.spokenBoard(board.state, board.ui, tile).units.single { it.row == 3 && it.column == 2 }
        board.tap(cell.left + tile / 2, cell.top + tile / 2)
        board.processKey(0, 0, '\b'.code, tile)
        val save = board.serialise()
        assertEquals(listOf("H", "R1,2,0"), save.values("MOVE"))
        val loaded = Midend.fromSave(Unequal, save)
        assertEquals(0, loaded.status())
        loaded.undo()
        assertEquals(1, loaded.status())
        loaded.redo()
        assertEquals(0, loaded.status())
    }

    @Test
    fun largeSoloDistinguishesTheMarkKeyFromDigit22() {
        val board = Midend.fromGameId(Solo, "5x5:" + "z".repeat(24) + "a")
        val keys = Solo.requestKeys(board.params).labels
        board.tap(tile, tile)
        board.processKey(0, 0, keys.single { it.name == "Mark" }.button, tile)
        board.processKey(0, 0, keys.single { it.name == "m" }.button, tile)
        assertEquals(listOf("M", "R0,0,22"), board.serialise().values("MOVE"))
    }

    @Test
    fun unselectedSoloSymbolsDoNotUndoOrRedo() {
        val board = Midend.fromGameId(Solo, "6x5:" + "z".repeat(34) + "p")
        board.tap(tile, tile)
        board.processKey(0, 0, '1'.code, tile)
        assertTrue(board.canUndo)
        board.tap(0, 0)
        board.processKey(0, 0, 'u'.code, tile)
        assertTrue(board.canUndo)
        board.processKey(0, 0, Buttons.UI_UNDO, tile)
        board.processKey(0, 0, 'r'.code, tile)
        assertTrue(board.canRedo)
    }

    @Test
    fun keypadLettersDoNotTriggerShortcutsOnLockedTargets() {
        val solo = Midend.fromGameId(Solo, "6x5:1" + "z".repeat(34) + "o")
        solo.processKey(0, 0, 'M'.code, tile)
        solo.processKey(0, 0, Buttons.CURSOR_UP, tile)
        solo.processKey(0, 0, 'u'.code, tile)
        assertTrue(solo.canUndo)
        val unequal = Midend.fromGameId(Unequal, "31:" + "0,".repeat(31 * 31))
        unequal.processKey(0, 0, 'M'.code, tile)
        val before = unequal.statePos
        for (c in "uhrm") unequal.processKey(0, 0, c.code, tile)
        assertEquals(before, unequal.statePos)
        assertEquals(listOf("M"), unequal.serialise().values("MOVE"))
    }

    @Test
    fun selectedSoloDigitOffersOnlyTheActionThatDeselectsIt() {
        val board = Midend.fromGameId(Solo, "2x2:p")
        board.tap(tile, tile)
        board.processKey(0, 0, '1'.code, tile)
        val actions = Solo.spokenBoard(board.state, board.ui, tile).units.first().actions
        assertEquals(listOf("Unselect"), actions.map { it.label })
        board.tap(tile, tile, actions.single().button)
        assertFalse((board.ui as Solo.Ui).hshow)
        assertEquals(listOf("R0,0,1"), board.serialise().values("MOVE"))
    }

    @Test
    fun galaxiesDoesNotReplaceRedoWithTheSameArrow() {
        val board = Midend.fromGameId(Galaxies, "7x7:hzctytezyah")
        board.tap(5 * tile, tile + tile / 2, Buttons.RIGHT_BUTTON)
        assertEquals(listOf("A9,1,8,1"), board.serialise().values("MOVE"))
        board.tap(2 * tile, tile + tile / 2)
        board.processKey(0, 0, Buttons.UI_UNDO, tile)
        assertTrue(board.canRedo)
        board.tap(5 * tile, tile + tile / 2, Buttons.RIGHT_BUTTON)
        assertTrue(board.canRedo)
        board.processKey(0, 0, Buttons.UI_REDO, tile)
        assertEquals(listOf("A9,1,8,1", "E2,1"), board.serialise().values("MOVE"))
    }

    @Test
    fun fillingOffersOnlyDigitsThatFitTheBoard() {
        fun keys(w: Int, h: Int) = Filling.requestKeys(Filling.Params(w, h)).labels.map { it.name }
        assertEquals(listOf("1", "2", "3", "0", "Clear"), keys(3, 3))
        assertEquals(keys(3, 3), keys(2, 2))
        assertEquals(listOf("1", "2", "3", "4", "0", "Clear"), keys(4, 3))
        assertEquals(keys(9, 9), keys(12, 12))
    }

    @Test
    fun signpostOffersClearOnlyWhenCursorControlsArePresent() {
        val keys = Signpost.requestKeys(Signpost.defaultParams())
        assertTrue(keys.labels.single { it.name == "Clear" }.needsArrows)
    }

    @Test
    fun rectEraseOnlyRemovesExistingEdgesInEitherDirection() {
        val board = Midend.fromGameId(Rect, "4x4:a2a2a2c2_3_2_3c")
        val cell = Rect.spokenBoard(board.state, board.ui, tile).units.first { it.row == 1 && it.column == 1 }
        val right = cell.left + cell.width
        val bottom = cell.top + cell.height
        val midX = right - cell.width / 2
        val midY = bottom - cell.height / 2
        board.tap(right, midY, Buttons.RIGHT_BUTTON)
        board.tap(midX, bottom, Buttons.RIGHT_BUTTON)
        assertFalse(board.canUndo)
        board.tap(right, midY)
        board.tap(midX, bottom)
        board.tap(right, midY, Buttons.RIGHT_BUTTON)
        board.tap(midX, bottom, Buttons.RIGHT_BUTTON)
        assertEquals(listOf("V1,0", "H0,1", "V1,0", "H0,1"), board.serialise().values("MOVE"))
    }
}
