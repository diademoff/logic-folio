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
import com.logicfolio.app.board.render.BoardTextPainter
import com.logicfolio.app.board.render.drawBridgesBoard
import com.logicfolio.app.theme.BoardVisualTheme
import com.logicfolio.app.theme.BoardVisualThemes
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import name.boyle.chris.sgtpuzzles.engine.BoardSnapshotFactory
import name.boyle.chris.sgtpuzzles.engine.Bridges
import name.boyle.chris.sgtpuzzles.engine.BridgesSnapshot
import name.boyle.chris.sgtpuzzles.engine.Midend
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class BridgesFeedbackTest {
    private val tile = 96

    @Test
    fun eachParallelBridgeHasItsOwnStroke() {
        for (theme in listOf(BoardVisualThemes.Light, BoardVisualThemes.Dark)) {
            for (count in 1..4) {
                val image = render("3x3m4:4a4f", "L0,0,2,0,$count", theme)
                val ink = (tile / 2 until 3 * tile / 2).map { y ->
                    image.getPixel(tile * 3 / 2, y) == theme.indigo.toArgb()
                }
                assertEquals(count, ink.zipWithNext().count { (a, b) -> !a && b })
            }
        }
    }

    @Test
    fun aBlockLeavesInkAtBothEndsAndLockingAFullIslandChangesItsOutline() {
        val id = "4x4m2:a1a2h1b2"
        for (theme in listOf(BoardVisualThemes.Light, BoardVisualThemes.Dark)) {
            val blocked = render(id, "N1,0,3,0", theme)
            for (x in listOf(2 * tile + 3 * tile / 5, 4 * tile - 3 * tile / 5)) {
                assertEquals(theme.inkMuted.toArgb(), blocked.getPixel(x, tile))
            }
            val bridge = "L1,0,3,0,1"
            val full = render(id, bridge, theme)
            val locked = render(id, "$bridge;M1,0", theme)
            assertFalse(full.sameAs(locked))
        }
    }

    @Test
    fun aFourLaneBridgeLeavesBothCrossesVisibleOnAShortPerpendicularRoute() {
        val id = "7x7m4:2b3b2j1c3a5a5a3c1j2b3b2"
        for (theme in listOf(BoardVisualThemes.Light, BoardVisualThemes.Dark)) {
            val image = render(id, "N3,2,3,4;L2,3,4,3,4", theme)
            for (y in listOf(3 * tile + 3 * tile / 5, 5 * tile - 3 * tile / 5)) {
                assertEquals(theme.inkMuted.toArgb(), image.getPixel(4 * tile, y))
            }
        }
    }

    private fun render(id: String, move: String, theme: BoardVisualTheme): Bitmap {
        val game = Midend.fromGameId(Bridges, id)
        val state = requireNotNull(Bridges.executeMove(game.state, move))
        val snap = BoardSnapshotFactory.capture(Bridges, state, game.ui, tile) as BridgesSnapshot
        val side = (snap.width + 1) * tile
        val image = ImageBitmap(side, side)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(side.toFloat(), side.toFloat())) {
            drawBridgesBoard(snap, tile.toFloat(), theme, NativeBoardAnimator(), BoardTextPainter(), 0L)
        }
        return image.asAndroidBitmap()
    }
}
