package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UntangleTest {
    private val tile = 173
    private val board = Midend.fromGameId(Untangle, "6:0-1,0-2,0-3,0-4,1-2,1-5,2-4,2-5,3-4")

    @Test
    fun realDragCommitsOnceAndRepeatedTapsAfterUndoPreserveRedo() {
        board.processKey(89, 193, Buttons.LEFT_BUTTON, tile)
        board.processKey(180, 240, Buttons.LEFT_DRAG, tile)
        board.processKey(245, 273, Buttons.LEFT_DRAG, tile)
        assertFalse(board.canUndo)
        board.processKey(245, 273, Buttons.LEFT_RELEASE, tile)
        val moved = board.serialise()
        assertEquals(listOf("P5:245,273/173"), moved.values("MOVE"))
        assertTrue(board.undo())
        val undone = board.serialise()

        repeat(2) {
            board.processKey(89, 193, Buttons.LEFT_BUTTON, tile)
            board.processKey(89, 193, Buttons.LEFT_RELEASE, tile)
            assertEquals(undone, board.serialise())
            assertTrue(board.canRedo)
        }
        assertTrue(board.redo())
        assertEquals(moved, board.serialise())
    }

    @Test
    fun touchingTheEdgeOfAPointDoesNotMoveItOrSnapItToTheGrid() {
        val ui = board.ui as Untangle.Ui
        ui.snapToGrid = true
        val point = (board.state as Untangle.State).point(0)
        val x = (point.x * tile / point.d).toInt() + Untangle.CIRCLE_RADIUS
        val y = (point.y * tile / point.d).toInt()
        board.processKey(x, y, Buttons.LEFT_BUTTON, tile)
        assertEquals(0, ui.dragPoint)
        assertEquals(point, ui.newPoint)
        board.processKey(x, y, Buttons.LEFT_RELEASE, tile)
        assertEquals(-1, ui.dragPoint)
        assertFalse(board.canUndo)
    }

    @Test
    fun draggingBackToTheOriginalPixelPreservesTheExactPosition() {
        val original = board.state
        board.processKey(346, 51, Buttons.LEFT_BUTTON, tile)
        board.processKey(240, 200, Buttons.LEFT_DRAG, tile)
        board.processKey(346, 51, Buttons.LEFT_DRAG, tile)
        board.processKey(346, 51, Buttons.LEFT_RELEASE, tile)
        assertEquals(original, board.state)
        assertFalse(board.canUndo)
    }

    @Test
    fun keyboardDropKeepsFocusAndOnlyRecordsMovement() {
        fun select() = board.processKey(0, 0, Buttons.CURSOR_SELECT, tile)
        select()
        select()
        assertTrue(Untangle.spokenBoard(board.state, board.ui, tile).units.first().text.contains("held"))
        select()
        assertFalse(board.canUndo)
        assertTrue(Untangle.spokenBoard(board.state, board.ui, tile).units.first().text.contains("cursor"))

        select()
        board.processKey(0, 0, Buttons.CURSOR_RIGHT, tile)
        select()
        assertEquals(listOf("P0:432,51/173"), board.serialise().values("MOVE"))
    }
}
