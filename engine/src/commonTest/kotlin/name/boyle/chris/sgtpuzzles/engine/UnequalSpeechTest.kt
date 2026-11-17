package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class UnequalSpeechTest {
    @Test
    fun `all four arrows point from a greater number to a smaller one`() {
        val game = Midend.fromGameId(Unequal, "3:1,2,3,2,0URDL,1,3,1,2,")
        val solved = assertNotNull(Unequal.executeMove(game.state, "R1,1,3"))
        assertEquals(1, Unequal.status(solved))
        val board = Unequal.spokenBoard(solved, game.ui, 32)
        val center = board.units.single { it.row == 2 && it.column == 2 }
        assertEquals("3, greater than up, greater than right, greater than down, greater than left", center.text)
    }
}
