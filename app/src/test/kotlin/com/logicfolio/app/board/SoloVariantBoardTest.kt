package com.logicfolio.app.board

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.ColorUtils
import com.logicfolio.app.SessionFixture
import com.logicfolio.app.board.render.BoardTextPainter
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.Solo
import name.boyle.chris.sgtpuzzles.engine.SpokenUnit
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SoloVariantBoardTest {
    @Test
    fun killerKeepsItsCagesVisibleThroughSelectionPencilAndInk() {
        val game = Midend.newGame(Solo, "3x3ka", "12345")
        val state = game.state as Solo.State
        val solution = Solo.executeMove(state, assertNotNull(game.auxInfo)) as Solo.State
        val index = state.grid.indices.first { state.killerClueAt(it % state.cr, it / state.cr) >= 10 }
        val digit = solution.grid[index]

        for (dark in listOf(false, true)) {
            SessionFixture("solo").use { fixture ->
                val controller = fixture.controller
                val palette = fixture.showcase.paletteMapper.resolve(Solo, dark)
                controller.updatePalette(palette)
                assertNull(controller.loadFromGameIdOrSave(game.id()))
                val cells = assertNotNull(controller.spokenBoard).units
                assertEquals(state.grid.size, cells.size)
                val cell = cells[index]
                val x = cell.left + cell.width * 0.5f
                val y = cell.top + cell.height * 0.5f
                val key = assertNotNull(controller.hud.keyRequest).labels.single { it.button == '0'.code + digit }
                val cage = palette.colourAt(9)
                val selected = palette.colourAt(6)
                val theme = if (dark) "dark" else "light"

                val drawScope = CanvasDrawScope()
                val painter = BoardTextPainter()
                fun frame(): Bitmap {
                    assertNull(controller.boardSnapshot)
                    val w = controller.boardGeometry.width
                    val h = controller.boardGeometry.height
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    drawScope.draw(
                        density = Density(1f),
                        layoutDirection = LayoutDirection.Ltr,
                        canvas = ComposeCanvas(bmp.asImageBitmap()),
                        size = Size(w.toFloat(), h.toFloat()),
                    ) {
                        controller.vectorSink.drawTo(this, controller.palette, controller.palette, 0f, painter)
                    }
                    return bmp
                }

                val initial = frame()
                assertEquals(0f, controller.hud.progress)
                assertTrue(ColorUtils.calculateContrast(cage, palette.surfaceArgb) >= 3.0)
                for ((i, unit) in cells.withIndex()) {
                    val col = i % state.cr
                    val row = i / state.cr
                    val clue = state.killerClueAt(col, row)
                    // Inside the frame, the top left of an empty cell holds only its sum.
                    assertEquals(clue > 0, unit.hasColor(initial, cage, 16, 16, 48, 40), "Sum at $col,$row")
                    val group = state.killerBlockOf(col, row)
                    val left = col == 0 || state.killerBlockOf(col - 1, row) != group
                    val top = row == 0 || state.killerBlockOf(col, row - 1) != group
                    assertEquals(left, unit.hasColor(initial, cage, 4, 45, 15, 55), "Left edge at $col,$row")
                    assertEquals(top, unit.hasColor(initial, cage, 45, 4, 55, 15), "Top edge at $col,$row")
                }
                initial.save("solo-killer-$theme")

                controller.onTap(x, y, false, fixture.view)
                assertTrue(cell.hasColor(frame(), selected, 65, 65, 75, 75))
                controller.onTap(x, y, false, fixture.view)
                assertTrue(cell.hasColor(frame(), selected, 17, 12, 24, 16))
                assertTrue(cell.hasColor(frame(), palette.surfaceArgb, 65, 65, 75, 75))
                controller.onKeyInput(key.button, fixture.view)
                assertTrue(cell.hasColor(frame(), palette.colourAt(8), 16, 40, 60, 65))
                assertTrue("pencil $digit" in assertNotNull(controller.spokenBoard).units[index].text)
                assertEquals(0f, controller.hud.progress)
                frame().save("solo-killer-pencil-$theme")

                controller.onTap(x, y, false, fixture.view)
                controller.onKeyInput(key.button, fixture.view)
                val ink = frame()
                assertEquals(1f / state.immutable.count { !it }, controller.hud.progress)
                assertTrue(cell.hasColor(ink, palette.colourAt(5), 30, 40, 70, 65))
                assertTrue(cell.hasColor(ink, cage, 16, 16, 48, 40))
                assertEquals(digit.toString(), assertNotNull(controller.spokenBoard).units[index].text.substringBefore(','))
                ink.save("solo-killer-ink-$theme")
            }
        }
    }

    // Sample a region of the cell in percent so the test follows the session's tile size.
    private fun SpokenUnit.hasColor(bitmap: Bitmap, color: Int, x1: Int, y1: Int, x2: Int, y2: Int): Boolean {
        for (y in height * y1 / 100 until height * y2 / 100) {
            for (x in width * x1 / 100 until width * x2 / 100) {
                if (bitmap.getPixel(left + x, top + y) == color) return true
            }
        }
        return false
    }

    private fun Bitmap.save(name: String) {
        val dir = File(System.getProperty("logicfolio.qa.dir") ?: "build/visual-qa")
        dir.mkdirs()
        File(dir, "$name.png").outputStream().use { assertTrue(compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }
}
