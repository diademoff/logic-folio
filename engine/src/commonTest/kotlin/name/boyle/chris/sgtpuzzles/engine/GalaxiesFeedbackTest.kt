package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GalaxiesFeedbackTest {
    private val game = Midend.fromGameId(Galaxies, "3x3:all")
    private val vertical = listOf(GalaxyArrowSnap(3f, 1f, 3, 3), GalaxyArrowSnap(3f, 5f, 3, 3))

    @Test
    fun `dragging from a dot previews both arrows before a single undoable move`() {
        pointer(3f, 3f, Buttons.RIGHT_BUTTON)
        assertTrue(snapshot().arrows.isEmpty())
        pointer(3.25f, 1.5f, Buttons.RIGHT_DRAG)
        val preview = snapshot()
        assertEquals(1, game.statePos)
        pointer(3.25f, 1.5f, Buttons.RIGHT_RELEASE)
        assertEquals(
            listOf(GalaxyArrowSnap(3.25f, 1.5f, 3, 3, true), GalaxyArrowSnap(2.75f, 4.5f, 3, 3, true)),
            preview.arrows,
        )
        assertEquals(vertical, snapshot().arrows)
        assertTrue(game.undo())
        assertTrue(snapshot().arrows.isEmpty())
        assertTrue(game.redo())
        assertEquals(vertical, snapshot().arrows)
    }

    @Test
    fun `moving one arrow hides its partner and dropping on the dot removes both`() {
        pointer(3f, 3f, Buttons.RIGHT_BUTTON)
        pointer(3f, 1f, Buttons.RIGHT_RELEASE)
        pointer(3f, 1f, Buttons.RIGHT_BUTTON)
        pointer(5f, 3f, Buttons.RIGHT_DRAG)
        assertEquals(
            listOf(GalaxyArrowSnap(5f, 3f, 3, 3, true), GalaxyArrowSnap(1f, 3f, 3, 3, true)),
            snapshot().arrows,
        )
        pointer(5f, 3f, Buttons.RIGHT_RELEASE)
        val horizontal = listOf(GalaxyArrowSnap(1f, 3f, 3, 3), GalaxyArrowSnap(5f, 3f, 3, 3))
        assertEquals(horizontal, snapshot().arrows)
        pointer(1f, 3f, Buttons.RIGHT_BUTTON)
        pointer(3f, 3f, Buttons.RIGHT_RELEASE)
        assertTrue(snapshot().arrows.isEmpty())
        assertTrue(game.undo())
        assertEquals(horizontal, snapshot().arrows)
    }

    @Test
    fun `closing the middle column hides only its arrows until a wall reopens`() {
        pointer(3f, 3f, Buttons.RIGHT_BUTTON)
        pointer(3f, 1f, Buttons.RIGHT_RELEASE)
        pointer(3f, 3f, Buttons.RIGHT_BUTTON)
        pointer(1f, 3f, Buttons.RIGHT_RELEASE)
        val marked = snapshot()
        assertEquals(4, marked.arrows.size)
        for (x in listOf(2f, 4f)) {
            for (y in listOf(1f, 3f, 5f)) {
                pointer(x, y, Buttons.LEFT_BUTTON)
                pointer(x, y, Buttons.LEFT_RELEASE)
            }
        }
        val solved = snapshot()
        assertFalse(solved.completed)
        assertEquals(1, solved.cellColors[1])
        assertTrue((game.state as Galaxies.State).isAssociated(3, 1))
        assertEquals(marked.arrows - vertical.toSet(), solved.arrows)
        assertTrue(game.undo())
        assertEquals(marked.arrows, snapshot().arrows)
    }

    private fun pointer(sx: Float, sy: Float, button: Int) {
        val tile = game.tileSize
        val x = tile + (sx * tile / 2).toInt()
        val y = tile + (sy * tile / 2).toInt()
        game.processKey(x, y, button, tile)
    }

    private fun snapshot() =
        BoardSnapshotFactory.capture(Galaxies, game.state, game.ui, game.tileSize) as GalaxiesSnapshot
}
