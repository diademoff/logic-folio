package com.logicfolio.app.board

import android.graphics.Bitmap
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.graphics.ColorUtils
import androidx.core.view.drawToBitmap
import com.logicfolio.app.theme.LocalReducedMotion
import com.logicfolio.showcase.ShowcaseRegistry
import kotlin.math.roundToInt
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.BoardGeometry
import name.boyle.chris.sgtpuzzles.engine.Flood
import name.boyle.chris.sgtpuzzles.engine.Midend
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class FloodAccessibilityTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val item = requireNotNull(ShowcaseRegistry.byBackend(Flood.backendName))

    @Test
    fun eachColorHasADistinctRepeatedShapeWithoutHue() {
        val game = Midend.fromGameId(Flood, "10x2:01234567890123456789,30")
        val mismatches = mutableListOf<String>()
        for (dark in listOf(false, true)) {
            for (size in (24..40) + 96) {
                val bitmap = render(game, size, dark)
                fun shape(column: Int, row: Int): Set<Int> {
                    val left = size / 2 + column * size
                    val top = size / 2 + row * size
                    val fill = bitmap.getPixel(left + size * 3 / 4, top + size / 2)
                    // Strip the border and hue, keeping only legible interior marks.
                    val interior = size / 8 until size * 7 / 8
                    return buildSet {
                        for (y in interior) for (x in interior) {
                            val pixel = bitmap.getPixel(left + x, top + y)
                            if (ColorUtils.calculateContrast(pixel, fill) >= 3.0) add(y * size + x)
                        }
                    }
                }
                val shapes = (0..9).map { shape(it, 0) }
                val context = "dark=$dark, tile=$size"
                val missing = shapes.indices.filter { shapes[it].isEmpty() }
                assertTrue(missing.isEmpty(), "Missing marks for colors $missing, $context")
                // Anti-aliasing can move edge pixels across the contrast threshold.
                // Each repeated shape must still match its own color better than every other color.
                for (column in shapes.indices) {
                    val repeat = shape(column, 1)
                    val own = overlap(repeat, shapes[column])
                    val tiesOrBetter = shapes.indices.filter { it != column && overlap(repeat, shapes[it]) >= own }
                    if (own < 0.8f || tiesOrBetter.isNotEmpty()) {
                        mismatches += "$context, color=$column, overlap=$own, competing colors=$tiesOrBetter"
                    }
                }
            }
        }
        assertTrue(mismatches.isEmpty(), "Indistinguishable marks $mismatches")
    }

    private fun overlap(a: Set<Int>, b: Set<Int>): Float {
        val shared = a.count { it in b }
        return shared.toFloat() / (a.size + b.size - shared)
    }

    @Test
    fun lightLessonTargetHasAContrastingOutlineAndTapPoint() = checkLessonTarget(dark = false)

    @Test
    fun darkLessonTargetHasAContrastingOutlineAndTapPoint() = checkLessonTarget(dark = true)

    private fun checkLessonTarget(dark: Boolean) {
        val game = Midend.fromGameId(Flood, item.tutorial.frozenGameId)
        val step = item.tutorial.steps.first()
        val size = 96
        val bitmap = render(game, size, dark)
        val board = Flood.spokenBoard(game.state, game.ui, size)
        val target = requireNotNull(step.spotlightUnits.single().resolve(board))
        val camera = BoardCameraState()
        lateinit var boardView: View
        rule.setContent {
            boardView = LocalView.current
            CompositionLocalProvider(LocalReducedMotion provides true) {
                PuzzleBoardCanvas(
                    snapshot = null,
                    backingBitmap = bitmap.asImageBitmap(),
                    frameVersion = { 1 },
                    boardGeometry = BoardGeometry(size, 0, 0, bitmap.width, bitmap.height),
                    palette = item.paletteMapper.resolve(Flood, dark),
                    inputMode = item.inputMode,
                    isTerminalState = false,
                    spokenBoard = board,
                    unitEffects = emptyList(),
                    spotlightUnits = listOf(target),
                    hintHighlight = null,
                    camera = camera,
                    onTap = { _, _, _ -> },
                    onBeginStroke = { _, _, _, _ -> },
                    onDragStep = { _, _, _, _ -> },
                    onCommitStroke = { _, _ -> },
                    onCancelStroke = {},
                    gestureCoach = step.gestureCoach,
                    backendName = item.backendName,
                )
            }
        }
        val image = rule.runOnIdle { boardView.drawToBitmap() }
        val fill = bitmap.getPixel(target.left + size * 3 / 4, target.top + size / 2)
        fun contrast(x: Float, y: Float): Double {
            val px = (camera.offsetX + camera.scale * (target.left + size * x)).roundToInt()
            val py = (camera.offsetY + camera.scale * (target.top + size * y)).roundToInt()
            return ColorUtils.calculateContrast(image.getPixel(px, py), fill)
        }
        // A blank image or an opaque overlay must not pass the contrast checks.
        assertTrue((70..85).any { contrast(it / 100f, 0.5f) < 1.05 }, "Visible tile fill")
        // Sample inside the grid lines, leaving room for stroke width and rounding.
        val edges = (4..10).map { it / 100f }
        assertTrue(edges.any { contrast(it, 0.5f) >= 3.0 }, "Left outline")
        assertTrue(edges.any { contrast(1f - it, 0.5f) >= 3.0 }, "Right outline")
        assertTrue(edges.any { contrast(0.5f, it) >= 3.0 }, "Top outline")
        assertTrue(edges.any { contrast(0.5f, 1f - it) >= 3.0 }, "Bottom outline")
        assertTrue(contrast(0.5f, 0.5f) >= 3.0, "Tap point")
    }

    private fun render(game: Midend, size: Int, dark: Boolean): Bitmap {
        val sink = RetainedDrawSink(item.paletteMapper.resolve(Flood, dark))
        val dimensions = Flood.computeSize(game.params, size)
        sink.ensureSurface(dimensions.width, dimensions.height)
        sink.updateTileScale(size)
        val state = Flood.newDrawState(game.state, size, sink)
        Flood.redraw(game.state, game.ui, state, sink, size)
        Flood.freeDrawState(state, sink)
        return requireNotNull(sink.imageBitmap).asAndroidBitmap()
    }
}
