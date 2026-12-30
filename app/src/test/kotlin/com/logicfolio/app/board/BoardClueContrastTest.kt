package com.logicfolio.app.board

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.graphics.ColorUtils
import com.logicfolio.showcase.ShowcaseRegistry
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.BlackBox
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.Flip
import name.boyle.chris.sgtpuzzles.engine.Game
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.Pearl
import name.boyle.chris.sgtpuzzles.engine.Towers
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class BoardClueContrastTest {
    // An odd tile keeps Pearl's effective size equal to the requested size.
    private val tile = 97
    private val first = tile - 1

    @Test
    fun digitsAndPencilsAreVisibleOnThePaperAndTheSelectedCell() {
        for ((name, indices) in mapOf("towers" to listOf(2, 5, 3), "keen" to listOf(3, 6, 4), "unequal" to listOf(3, 5, 6))) {
            val item = checkNotNull(ShowcaseRegistry.byBackend(name))
            val (digit, pencil, selection) = indices
            for (dark in listOf(true, false)) {
                val palette = item.paletteMapper.resolve(item.game, dark)
                for (foreground in listOf(digit, pencil)) for (background in listOf(0, selection)) {
                    visible(
                        palette.colourAt(foreground), palette.colourAt(background),
                        "$name foreground $foreground on $background, dark=$dark",
                    )
                }
            }
        }
    }

    @Test
    fun towerClueConflictsHaveAVisibleUnderlineEvenAboveATallTower() {
        val id = "4de:2/3/1/4/2/2/2/1/2/1/2/3/2/3/2/1"
        for (dark in listOf(true, false)) {
            val empty = render(Towers, id, dark)
            val blocked = render(Towers, id, dark, "R0,0,4")
            val border = tile * 9 / 8
            // The underline needs paper below it before the top edge of the roof.
            val left = border + tile * 2 / 5
            val right = border + tile * 3 / 5
            val top = border - tile
            val line = (top + tile * 3 / 5..top + tile * 7 / 10).first { y ->
                (left..right).all { x -> blocked.getPixel(x, y) != empty.getPixel(x, y) }
            }
            for (x in left..right) {
                visible(blocked.getPixel(x, line), empty.getPixel(x, line), "Tower clue at $x, dark=$dark")
                assertEquals(empty.getPixel(x, line + tile / 16), blocked.getPixel(x, line + tile / 16))
            }
        }
    }

    @Test
    fun flipKeepsTheGoalLightAndBothDiagramsVisible() {
        for (dark in listOf(true, false)) {
            val image = render(Flip, "3x3:d074191345d1644c17058,c40", dark)
            val third = first + 2 * tile
            val wrong = image.getPixel(first, first + tile / 3)
            val goal = image.getPixel(third, first + tile / 3)
            assertTrue(ColorUtils.calculateLuminance(wrong) < ColorUtils.calculateLuminance(goal), "Flip goal, dark=$dark")
            visible(goal, wrong, "Flip faces, dark=$dark")
            visible(image.getPixel(first, first), wrong, "Flip dark diagram, dark=$dark")
            visible(image.getPixel(third, first), goal, "Flip light diagram, dark=$dark")
        }
    }

    @Test
    fun blackBoxOutlinesBothTheLaserPortsAndTheArenaAndShowsTheBall() {
        for (dark in listOf(true, false)) {
            val image = render(BlackBox, "w3h3m1M1:8da45c2e", dark, "T1,1")
            val x = first + tile
            val border = x + tile / 2 + 1
            val cover = image.getPixel(x + tile, x)
            val port = image.getPixel(x, first)
            visible(image.getPixel(border, first), port, "Laser ports, dark=$dark")
            visible(cover, port, "Arena and ports, dark=$dark")
            // Sample away from the circular ball area at the middle of the edge.
            visible(image.getPixel(border, x + tile / 4), cover, "Arena cells, dark=$dark")
            visible(image.getPixel(x, x), cover, "Ball, dark=$dark")
        }
    }

    @Test
    fun blackBoxCursorRemainsVisibleOnCoveredCells() {
        for (dark in listOf(true, false)) {
            val image = render(BlackBox, "w3h3m1M1:8da45c2e", dark, cursorRight = true)
            val x = first + 2 * tile
            val y = first + tile
            val cursor = image.getPixel(x - tile / 2 + tile / 8, y)
            visible(cursor, image.getPixel(x, y), "Cursor on a covered square, dark=$dark")
        }
    }

    @Test
    fun pearlKeepsBlackAndWhiteCluesDistinctAndTheLoopVisible() {
        for (dark in listOf(true, false)) {
            // Draw the first horizontal segment from the black corner toward the white pearl.
            val image = render(Pearl, "5x5:BaWhWbWcWWBd", dark, "F1,0,0;F4,1,0")
            val third = first + 2 * tile
            val black = image.getPixel(first, first)
            val white = image.getPixel(third, first)
            val paper = image.getPixel(first, first + tile / 3)
            assertTrue(ColorUtils.calculateLuminance(black) < ColorUtils.calculateLuminance(white), "Pearl fills, dark=$dark")
            visible(white, black, "Pearl clues, dark=$dark")
            visible(image.getPixel(first - tile / 4, first), paper, "Black pearl edge, dark=$dark")
            visible(image.getPixel(third - tile / 4, first), paper, "White pearl edge, dark=$dark")
            visible(image.getPixel(first + tile / 3, first), paper, "Pearl loop, dark=$dark")
        }
    }

    private fun visible(mark: Int, background: Int, label: String) {
        val ratio = ColorUtils.calculateContrast(mark, background)
        assertTrue(ratio >= 3.0, "$label has contrast $ratio")
    }

    private fun render(
        game: Game, id: String, dark: Boolean, move: String? = null, cursorRight: Boolean = false,
    ): Bitmap {
        val midend = Midend.fromGameId(game, id)
        if (cursorRight) midend.processKey(0, 0, Buttons.CURSOR_RIGHT, tile)
        val state = if (move == null) midend.state else requireNotNull(game.executeMove(midend.state, move))
        val item = requireNotNull(ShowcaseRegistry.byBackend(game.backendName))
        val sink = RetainedDrawSink(item.paletteMapper.resolve(game, dark))
        val size = game.computeSize(midend.params, midend.ui, tile)
        sink.ensureSurface(size.width, size.height)
        sink.updateTileScale(tile)
        val drawState = game.newDrawState(state, tile, sink)
        game.redraw(state, midend.ui, drawState, sink, tile)
        game.freeDrawState(drawState, sink)
        return requireNotNull(sink.imageBitmap).asAndroidBitmap()
    }
}
