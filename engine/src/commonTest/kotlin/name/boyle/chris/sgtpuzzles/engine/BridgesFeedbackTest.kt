package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BridgesFeedbackTest {
    @Test
    fun `a blocked route survives release and undo restores the available route`() {
        val game = Midend.fromGameId(Bridges, "4x4m2:a1a2h1b2")
        val initial = game.snapshot()
        game.drag(3, 0, 1, 0, secondary = true)
        val blocked = game.snapshot()
        assertEquals(BridgeSegmentSnap(1, 0, 3, 0, 0, false), blocked.bridges.single())
        assertTrue(blocked.islands.all { it.current == 0 })
        assertEquals(initial.progress, blocked.progress)
        assertTrue("no horizontal bridge" in game.speech(2, 0))
        assertTrue(blocked.islands.first().isError)
        assertTrue(SPOKEN_WRONG in game.speech(1, 0))

        assertTrue(game.undo())
        assertEquals(initial, game.snapshot())
        assertTrue(game.redo())
        assertEquals(blocked, game.snapshot())
        game.drag(1, 0, 3, 0, secondary = true)
        assertEquals(initial, game.snapshot())
    }

    @Test
    fun `a vertical exclusion can cross a real horizontal bridge`() {
        val game = Midend.fromGameId(Bridges, "5x5m2:2a2a2e3c3e2a2a2")
        game.drag(2, 0, 2, 4, secondary = true)
        game.drag(0, 2, 4, 2)
        val board = game.snapshot()
        assertEquals(1, board.bridges.single { it.y1 == it.y2 }.count)
        assertEquals(0, board.bridges.single { it.x1 == it.x2 }.count)
        assertTrue("no vertical bridge" in game.speech(2, 2))
        assertTrue("horizontal bridge 1" in game.speech(2, 2))
        assertFalse(board.islands.any { it.isError })
    }

    @Test
    fun `a marked island needs its full clue and an unmarked one can still be edited`() {
        val game = Midend.fromGameId(Bridges, "4x4m2:a1a2h1b2")
        game.mark(1, 0)
        val locked = game.snapshot().islands.first()
        assertTrue(locked.marked)
        assertTrue(locked.isError)
        assertTrue(SPOKEN_WRONG in game.speech(1, 0))
        game.mark(1, 0)
        game.drag(1, 0, 3, 0)
        val full = game.snapshot().islands.first()
        assertFalse(full.marked)
        assertFalse(full.isError)
        game.mark(1, 0)
        assertEquals(full.copy(marked = true), game.snapshot().islands.first())
        assertFalse(SPOKEN_WRONG in game.speech(1, 0))
    }

    @Test
    fun `the custom four bridge limit is reachable one drag at a time`() {
        val game = Midend.fromGameId(Bridges, "3x3m4:4a4f")
        for (n in 1..4) {
            game.drag(0, 0, 2, 0)
            val board = game.snapshot()
            assertEquals(n, board.bridges.single().count)
            assertEquals(n == 4, board.completed)
        }
    }

    private fun Midend.snapshot() =
        BoardSnapshotFactory.capture(Bridges, state, ui, tileSize) as BridgesSnapshot

    private fun Midend.speech(x: Int, y: Int) =
        Bridges.spokenBoard(state, ui, tileSize).units[y * (state as Bridges.State).width + x].text

    private fun Midend.pointer(x: Int, y: Int, button: Int) {
        processKey((x + 1) * tileSize, (y + 1) * tileSize, button, tileSize)
    }

    private fun Midend.drag(x: Int, y: Int, tx: Int, ty: Int, secondary: Boolean = false) {
        pointer(x, y, if (secondary) Buttons.RIGHT_BUTTON else Buttons.LEFT_BUTTON)
        pointer(tx, ty, if (secondary) Buttons.RIGHT_DRAG else Buttons.LEFT_DRAG)
        pointer(tx, ty, if (secondary) Buttons.RIGHT_RELEASE else Buttons.LEFT_RELEASE)
    }

    private fun Midend.mark(x: Int, y: Int) {
        pointer(x, y, Buttons.LEFT_BUTTON)
        pointer(x, y, Buttons.LEFT_RELEASE)
    }
}
