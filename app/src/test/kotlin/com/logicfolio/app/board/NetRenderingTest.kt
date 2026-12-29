package com.logicfolio.app.board

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.logicfolio.app.board.render.drawNetBoard
import com.logicfolio.app.theme.BoardVisualTheme
import com.logicfolio.app.theme.BoardVisualThemes
import kotlin.test.assertEquals
import name.boyle.chris.sgtpuzzles.engine.NetSnapshot
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class NetRenderingTest {
    private val tile = 96
    private val border = 4
    private val first = border + tile / 2
    private val board = NetSnapshot(
        width = 3, height = 3, wrapping = false, sourceX = 1, sourceY = 1, orgX = 0, orgY = 0,
        wires = intArrayOf(
            5, 3, 12,
            10, 1, 5,
            3, 12, 2,
        ),
        barriers = IntArray(9), powered = BooleanArray(9) { it == 4 || it == 5 },
        locked = BooleanArray(9), hasError = BooleanArray(9), completed = false, progress = 2f / 9f,
    )

    @Test
    fun shiftedOriginMovesTheSourceAndItsPoweredNeighborTogether() {
        val shifted = board.copy(wrapping = true, orgX = 1, orgY = 2)
        val sourceY = first + 2 * tile
        for (theme in listOf(BoardVisualThemes.Light, BoardVisualThemes.Dark)) {
            val image = render(shifted, theme)
            assertEquals(theme.accent.toArgb(), image.getPixel(first, sourceY + tile / 6), "Source")
            assertEquals(theme.indigo.toArgb(), image.getPixel(first + tile * 2 / 3, sourceY), "Powered wire")
            assertEquals(theme.inkMuted.toArgb(), image.getPixel(first, first + tile * 2 / 3), "Unpowered wire")
        }
    }

    @Test
    fun aPartialWireErrorLeavesTheOtherArmPowered() {
        val network = board.copy(
            powered = BooleanArray(9) { it == 1 || board.powered[it] },
            hasError = BooleanArray(9) { it == 1 },
            errorWires = IntArray(9) { if (it == 1) 2 else 0 },
        )
        for (theme in listOf(BoardVisualThemes.Light, BoardVisualThemes.Dark)) {
            val image = render(network, theme)
            assertEquals(theme.error.toArgb(), image.getPixel(first + tile, first - tile / 3), "Top arm")
            assertEquals(theme.indigo.toArgb(), image.getPixel(first + tile + tile / 3, first), "Right arm")
        }
    }

    @Test
    fun looseWiresAndTheirGlowStayInsideTheBoard() {
        val theme = BoardVisualThemes.Light.copy(boardShadow = Color.Transparent)
        val image = render(board, theme)
        val edge = border + 3 * tile
        assertEquals(theme.indigo.toArgb(), image.getPixel(edge - tile / 4, first + tile), "Right arm")
        assertEquals(theme.inkMuted.toArgb(), image.getPixel(first + tile, border + tile / 4), "Top arm")
        for (i in border until edge) {
            assertEquals(0, image.getPixel(i, border - 1), "Top at $i")
            assertEquals(0, image.getPixel(i, edge), "Bottom at $i")
            assertEquals(0, image.getPixel(border - 1, i), "Left at $i")
            assertEquals(0, image.getPixel(edge, i), "Right at $i")
        }
    }

    private fun render(snapshot: NetSnapshot, theme: BoardVisualTheme): Bitmap {
        val side = 3 * tile + 2 * border
        val image = ImageBitmap(side, side)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(side.toFloat(), side.toFloat())) {
            drawNetBoard(snapshot, tile.toFloat(), theme, NativeBoardAnimator(), nowMs = 0L)
        }
        return image.asAndroidBitmap()
    }
}
