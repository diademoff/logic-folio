package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Level: semantic. Game: slant.
 *
 * The app draws, reads input, places the cursor, and negotiates the tile
 * size through one [BoardGeometry]. These tests pin the arithmetic in
 * that value so a view point cannot be interpreted with another tile
 * size or another origin.
 */
class BoardGeometryTest {

    private val viewports = listOf(
        411 to 702,
        320 to 480,
        720 to 1280,
        1024 to 600,
        200 to 200,
        50 to 50,
    )

    @Test
    fun `geometry fits and centres the board`() {
        for ((viewWidth, viewHeight) in viewports) {
            val midend = Midend.newGame(Slant, "5x5", "12345")
            val geometry = midend.geometryFor(viewWidth, viewHeight)
            val where = "$viewWidth x $viewHeight (tile ${geometry.tileSize})"

            assertEquals(
                midend.largestTileFor(viewWidth, viewHeight),
                geometry.tileSize,
                "tile $where",
            )
            val size = Slant.computeSize(midend.currentParams, geometry.tileSize)
            assertEquals(size.width, geometry.width, "width $where")
            assertEquals(size.height, geometry.height, "height $where")
            assertTrue(geometry.width <= viewWidth, "board fits width $where")
            assertTrue(geometry.height <= viewHeight, "board fits height $where")
            assertEquals((viewWidth - geometry.width) / 2, geometry.originX, "origin x $where")
            assertEquals((viewHeight - geometry.height) / 2, geometry.originY, "origin y $where")
        }
    }

    @Test
    fun `view coordinates become game coordinates`() {
        val midend = Midend.newGame(Slant, "5x5", "12345")
        val geometry = midend.geometryFor(411, 702)

        assertEquals(0, geometry.toGameX(geometry.originX))
        assertEquals(0, geometry.toGameY(geometry.originY))
        assertEquals(
            geometry.width - 1,
            geometry.toGameX(geometry.originX + geometry.width - 1),
        )
        assertEquals(
            geometry.height - 1,
            geometry.toGameY(geometry.originY + geometry.height - 1),
        )
    }

    @Test
    fun `contains only accepts points on the board`() {
        val midend = Midend.newGame(Slant, "5x5", "12345")
        val geometry = midend.geometryFor(411, 702)

        assertTrue(geometry.contains(geometry.originX, geometry.originY))
        assertTrue(
            geometry.contains(
                geometry.originX + geometry.width - 1,
                geometry.originY + geometry.height - 1,
            ),
        )
        assertFalse(geometry.contains(geometry.originX - 1, geometry.originY))
        assertFalse(geometry.contains(geometry.originX, geometry.originY - 1))
        assertFalse(geometry.contains(geometry.originX + geometry.width, geometry.originY))
        assertFalse(geometry.contains(geometry.originX, geometry.originY + geometry.height))
    }

    @Test
    fun `input uses the geometry on screen`() {
        val midend = Midend.newGame(Slant, "5x5", "12345")
        val geometry = midend.geometryFor(411, 702)
        val unit = Slant.spokenBoard(midend.state, midend.ui, geometry.tileSize).units.first()
        val viewX = geometry.originX + unit.left + unit.width / 2
        val viewY = geometry.originY + unit.top + unit.height / 2

        assertEquals(
            KeyOutcome.SomeEffect,
            midend.processKey(
                geometry.toGameX(viewX),
                geometry.toGameY(viewY),
                Buttons.LEFT_BUTTON,
                geometry.tileSize,
            ),
        )
        assertTrue(midend.canUndo)
    }
}
