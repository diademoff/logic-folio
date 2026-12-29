package com.logicfolio.app.board

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.logicfolio.app.board.render.drawGalaxiesBoard
import com.logicfolio.app.theme.BoardVisualTheme
import com.logicfolio.app.theme.BoardVisualThemes
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.BoardSnapshotFactory
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.Galaxies
import name.boyle.chris.sgtpuzzles.engine.GalaxiesSnapshot
import name.boyle.chris.sgtpuzzles.engine.Midend
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class GalaxiesFeedbackTest {
    private val tile = 96
    private val center = 5 * tile / 2

    @Test
    fun markedCellsPointTowardTheDotAndThePreviewFollowsBothEnds() {
        for (theme in listOf(BoardVisualThemes.Light, BoardVisualThemes.Dark)) {
            val game = Midend.fromGameId(Galaxies, "3x3:all")
            game.processKey(center, center, Buttons.RIGHT_BUTTON, tile)
            game.processKey(center, center - tile, Buttons.RIGHT_RELEASE, tile)
            val marked = render(game, theme)
            game.processKey(center, center - tile, Buttons.RIGHT_BUTTON, tile)
            game.processKey(center + tile, center, Buttons.RIGHT_DRAG, tile)
            val preview = render(game, theme)
            for (sign in listOf(-1, 1)) {
                val cell = center + sign * tile
                assertEquals(theme.indigo.toArgb(), marked.getPixel(center, cell))
                // Sample beside the shaft to check which end has the arrowhead.
                assertTrue((1..tile / 3).any { d ->
                    marked.getPixel(center + tile / 10, cell - sign * d) == theme.indigo.toArgb()
                })
                assertEquals(theme.tileWell.toArgb(), preview.getPixel(center, cell))
                assertEquals(theme.accent.toArgb(), preview.getPixel(cell, center))
            }
        }
    }

    private fun render(game: Midend, theme: BoardVisualTheme): Bitmap {
        val snap = BoardSnapshotFactory.capture(Galaxies, game.state, game.ui, tile) as GalaxiesSnapshot
        val side = 5 * tile
        val image = ImageBitmap(side, side)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(side.toFloat(), side.toFloat())) {
            drawGalaxiesBoard(snap, tile.toFloat(), theme, NativeBoardAnimator(), 0L)
        }
        return image.asAndroidBitmap()
    }
}
