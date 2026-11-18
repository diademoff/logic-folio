package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CustomGenerationTest {
    @Test
    fun `a two digit Killer Solo cannot distinguish the two Latin squares`() {
        assertNotNull(Solo.validateParams(Solo.decodeParams("2jk"), true))
        assertNull(Solo.validateParams(Solo.decodeParams("2j"), true))
    }

    @Test
    fun `a two cell random Flip matrix can never have two distinct rows`() {
        for (text in listOf("1x2r", "2x1r")) {
            val params = Flip.decodeParams(text)
            assertNotNull(Flip.validateParams(params, true), text)
            assertNull(Flip.validateParams(params, false), text)
        }
        assertNull(Flip.validateParams(Flip.decodeParams("1x2c"), true))
    }

    @Test
    fun `expanding a single Rect row or column needs a nonempty base grid`() {
        for (text in listOf("1x5e1", "5x1e1")) {
            val params = Rect.decodeParams(text)
            assertNotNull(Rect.validateParams(params, true), text)
            assertNull(Rect.validateParams(params, false), text)
        }
        assertNull(Rect.validateParams(Rect.decodeParams("1x5"), true))
    }
}
