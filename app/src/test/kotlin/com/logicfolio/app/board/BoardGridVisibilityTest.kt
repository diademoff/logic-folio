package com.logicfolio.app.board

import android.graphics.Bitmap
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.graphics.ColorUtils
import androidx.core.view.drawToBitmap
import com.logicfolio.app.session.renderFallbackBitmap
import com.logicfolio.app.theme.LocalReducedMotion
import com.logicfolio.showcase.ShowcaseRegistry
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.BoardGeometry
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.Pattern
import name.boyle.chris.sgtpuzzles.engine.SpokenUnit
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class BoardGridVisibilityTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun lightGridSurvivesCameraFit() = checkPatternGrid(dark = false)

    @Test
    fun darkGridSurvivesCameraFit() = checkPatternGrid(dark = true)

    @Test
    @Config(qualifiers = "w360dp-h800dp-xhdpi")
    fun highDensityGridSurvivesCameraFit() = checkPatternGrid(dark = false)

    private fun checkPatternGrid(dark: Boolean) {
        val item = requireNotNull(ShowcaseRegistry.byBackend(Pattern.backendName))
        val game = Midend.fromGameId(Pattern, "3x3:2/1/1.1/2/1/1.1")
        val width = rule.activity.resources.displayMetrics.widthPixels
        val tile = computeCrispTileSize(Pattern, game.params, game.ui, width)
        val size = Pattern.computeSize(game.params, game.ui, tile)
        val cells = Pattern.spokenBoard(game.state, game.ui, tile).units
        assertEquals(9, cells.size)
        val palette = item.paletteMapper.resolve(Pattern, dark)
        val sink = RetainedDrawSink(palette)
        sink.updateTileScale(tile)
        sink.ensureSurface(size.width, size.height)
        renderFallbackBitmap(Pattern, game, sink, tile, size)
        game.freeDrawState()
        val source = requireNotNull(sink.imageBitmap).asAndroidBitmap()
        val camera = BoardCameraState()
        lateinit var boardView: View
        rule.setContent {
            boardView = LocalView.current
            CompositionLocalProvider(LocalReducedMotion provides true) {
                PuzzleBoardCanvas(
                    snapshot = null,
                    backingBitmap = sink.imageBitmap,
                    frameVersion = { 1 },
                    boardGeometry = BoardGeometry(tile, 0, 0, size.width, size.height),
                    palette = palette,
                    inputMode = item.inputMode,
                    isTerminalState = false,
                    spokenBoard = null,
                    unitEffects = emptyList(),
                    spotlightUnits = emptyList(),
                    hintHighlight = null,
                    camera = camera,
                    onTap = { _, _, _ -> },
                    onBeginStroke = { _, _, _, _ -> },
                    onDragStep = { _, _, _, _ -> },
                    onCommitStroke = { _, _ -> },
                    onCancelStroke = {},
                )
            }
        }
        val fitted = rule.runOnIdle { boardView.drawToBitmap() }
        assertEquals(width, camera.viewport.width)
        checkGrid(source, fitted, camera, cells)

        val center = cells[4]
        rule.runOnIdle {
            val focus = Offset(
                camera.offsetX + camera.scale * (center.left + tile / 2f),
                camera.offsetY + camera.scale * (center.top + tile / 2f),
            )
            camera.zoomAt(focus, 2f)
        }
        val zoomed = rule.runOnIdle { boardView.drawToBitmap() }
        checkGrid(source, zoomed, camera, cells)
    }

    private fun checkGrid(source: Bitmap, image: Bitmap, camera: BoardCameraState, cells: List<SpokenUnit>) {
        fun screenX(x: Int) = (camera.offsetX + camera.scale * x).roundToInt()
        fun screenY(y: Int) = (camera.offsetY + camera.scale * y).roundToInt()
        val missing = mutableListOf<String>()
        for (cell in cells) {
            val cx = cell.left + cell.width / 2
            val cy = cell.top + cell.height / 2
            val fill = source.getPixel(cx, cy)
            assertEquals(fill, image.getPixel(screenX(cx), screenY(cy)), "Cell center $cell")

            // Pattern leaves one source pixel between adjacent blank cells. Check every
            // segment at its midpoint, allowing for rounding and antialiasing on screen.
            fun checkEdge(x: Int, y: Int, vertical: Boolean) {
                assertTrue(ColorUtils.calculateContrast(source.getPixel(x, y), fill) >= 1.5, "Source ($x, $y)")
                val best = (-2..2).maxOf { delta ->
                    val px = screenX(x) + if (vertical) delta else 0
                    val py = screenY(y) + if (vertical) 0 else delta
                    ColorUtils.calculateContrast(image.getPixel(px, py), fill)
                }
                if (best < 1.5) missing += "($x, $y) contrast=$best"
            }
            if (cell.column > 1) checkEdge(cell.left, cy, vertical = true)
            if (cell.row > 1) checkEdge(cx, cell.top, vertical = false)
        }
        assertTrue(missing.isEmpty(), "Missing grid segments at scale ${camera.scale} $missing")
    }
}
