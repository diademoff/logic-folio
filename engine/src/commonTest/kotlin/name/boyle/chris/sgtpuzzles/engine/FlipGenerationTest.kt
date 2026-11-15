package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertEquals

class FlipGenerationTest {
    @Test
    fun `random matrices preserve edge rows and retries on rectangular boards`() {
        assertEquals("dd8,2", generate(1, 3, "0", 13))
        assertEquals("dd8,2", generate(3, 1, "0", 13))
        assertEquals("f34e172c7,bc", generate(2, 3, "11", 62))
        assertEquals("d382e69db,c0", generate(3, 2, "21", 90))
    }

    @Test
    fun `random matrices preserve the draw stream across duplicate row retries`() {
        // These seeds need 6, 3, and 23 matrix attempts, respectively.
        assertEquals(
            "cc00e000710033008c80cc403220113008c804cc0323023100cc000e00170013,f942",
            generate(4, 4, "35", 304),
        )
        assertEquals(1_708_132_423, generate(8, 8, "42", 736).hashCode())
        assertEquals(-97_753_355, generate(16, 16, "3", 22_336).hashCode())
    }

    private fun generate(width: Int, height: Int, seed: String, expectedDraws: Int): String {
        val random = RandomState.fromSeed(seed)
        var draws = 0
        val desc = FlipGeneration.newDesc(width, height, true) {
            check(++draws <= expectedDraws) { "Unexpected matrix retry" }
            random.upto(it)
        }
        assertEquals(expectedDraws, draws)
        return desc
    }
}
