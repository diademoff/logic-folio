package com.logicfolio.app.board

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.logicfolio.app.board.render.BoardTextPainter
import com.logicfolio.app.board.render.drawSoloBoard
import com.logicfolio.app.theme.BoardVisualTheme
import com.logicfolio.app.theme.BoardVisualThemes
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.BoardSnapshotFactory
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.Solo
import name.boyle.chris.sgtpuzzles.engine.SoloSnapshot
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SoloPencilBoardTest {
    private val tile = 72

    @Test
    fun tappingAnEmptySelectionChangesItsOutlineBeforeTyping() {
        val game = Midend.newGame(Solo, "3x3", "12345")
        val index = (game.state as Solo.State).grid.indexOf(0)
        game.tap(index)
        val ink = game.snapshot()
        game.tap(index)
        val pencil = game.snapshot()
        assertTrue(pencil.pencilMode)
        for ((name, theme) in themes) {
            val first = ink.render(theme)
            val second = pencil.render(theme)
            assertFalse(first.sameAs(second), "Pencil mode must be visible before the first mark")
            first.save("solo-ink-selection-$name")
            second.save("solo-pencil-selection-$name")
        }
    }

    @Test
    fun theLastLetterStaysInItsOwnCellAndMatchesTheKeypad() {
        for (params in listOf("3x4db", "4x4db")) {
            val game = Midend.newGame(Solo, params, "12345")
            val state = game.state as Solo.State
            val answer = Solo.executeMove(state, assertNotNull(game.auxInfo)) as Solo.State
            val n = state.cr
            val index = (0 until n * (n - 1)).first { state.grid[it] == 0 && answer.grid[it] == n }
            val key = Solo.requestKeys(game.params).labels[n - 1]
            val left = tile / 2 + index % n * tile
            val top = tile / 2 + index / n * tile
            game.tap(index)
            game.tap(index)
            val before = game.snapshot()
            game.processKey(0, 0, key.button, tile)
            val marked = game.snapshot()
            assertEquals(1 shl n, marked.pencilMasks[index])
            game.tap(index)
            game.processKey(0, 0, key.button, tile)
            val filled = game.snapshot()
            assertEquals(n, filled.grid[index])

            for ((name, theme) in themes) {
                val blank = before.render(theme)
                val notes = marked.render(theme)
                fun Bitmap.cell(y: Int) = Bitmap.createBitmap(this, left, y, tile, tile)
                assertTrue(notes.cell(top + tile).sameAs(blank.cell(top + tile)), "Mark leaked below $params")
                assertFalse(notes.cell(top).sameAs(blank.cell(top)), "Missing mark in $params")
                notes.save("solo-pencil-$n-$name")

                val ink = filled.render(theme)
                val expected = draw(tile) {
                    drawRect(theme.tileSelected)
                    BoardTextPainter().drawCentered(this, key.name, tile / 2f, tile / 2f, tile * 0.58f, theme.indigo, false)
                }
                // Compare the glyph inside the focus ring.
                fun Bitmap.center() = Bitmap.createBitmap(this, tile / 6, tile / 6, tile * 2 / 3, tile * 2 / 3)
                assertTrue(ink.cell(top).center().sameAs(expected.center()), "Expected keypad label ${key.name}")
                ink.save("solo-ink-$n-$name")
            }
        }
    }

    private val themes = listOf("light" to BoardVisualThemes.Light, "dark" to BoardVisualThemes.Dark)

    private fun Midend.tap(index: Int) {
        val n = (state as Solo.State).cr
        val x = (index % n + 1) * tile
        val y = (index / n + 1) * tile
        processKey(x, y, Buttons.LEFT_BUTTON, tile)
        processKey(x, y, Buttons.LEFT_RELEASE, tile)
    }

    private fun Midend.snapshot() = BoardSnapshotFactory.capture(Solo, state, ui, tile) as SoloSnapshot

    private fun SoloSnapshot.render(theme: BoardVisualTheme): Bitmap = draw((cr + 1) * tile) {
        drawSoloBoard(this@render, tile.toFloat(), theme, NativeBoardAnimator(), BoardTextPainter(), 0L)
    }

    private fun draw(side: Int, block: DrawScope.() -> Unit): Bitmap {
        val image = ImageBitmap(side, side)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(side.toFloat(), side.toFloat()), block)
        return image.asAndroidBitmap()
    }

    private fun Bitmap.save(name: String) {
        val dir = File(System.getProperty("logicfolio.qa.dir") ?: "build/visual-qa")
        dir.mkdirs()
        File(dir, "$name.png").outputStream().use { assertTrue(compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }
}
