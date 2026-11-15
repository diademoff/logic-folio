package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertEquals

class GuessTest {
    @Test
    fun countTheSolutionRowAndRoundOddPegCountsUpWithoutOverflow() {
        fun geometry(text: String) = Guess.Geometry(Guess.decodeParams(text) as Guess.Params, 24)

        val ordinary = geometry("c6p4g10Bm")
        assertEquals(197, ordinary.w)
        assertEquals(315, ordinary.h)
        assertEquals(2, ordinary.hintw)

        val tall = geometry("c6p4g2147483647Bm")
        assertEquals(Int.MAX_VALUE, tall.h)
        val wide = geometry("c6p2147483647g10Bm")
        assertEquals(Int.MAX_VALUE, wide.w)
        assertEquals(1_073_741_824, wide.hintw)
    }
}
