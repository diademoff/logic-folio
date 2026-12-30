package com.logicfolio.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import com.logicfolio.app.board.BoardCameraState
import com.logicfolio.app.board.PuzzleBoardCanvas
import com.logicfolio.app.theme.LocalReducedMotion
import com.logicfolio.showcase.ShowcaseRegistry
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.BoardGeometry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class BoardPinchInterruptionTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val geometry = BoardGeometry(100, 0, 0, 1000, 1000)

    private fun showBoard(isTerminalState: Boolean, onTap: (Float, Float, Boolean) -> Unit): BoardCameraState {
        val camera = BoardCameraState()
        val game = requireNotNull(ShowcaseRegistry.byBackend("solo"))
        val palette = game.paletteMapper.resolve(game.game, false)
        rule.setContent {
            CompositionLocalProvider(LocalReducedMotion provides false) {
                PuzzleBoardCanvas(
                    snapshot = null,
                    backingBitmap = null,
                    frameVersion = { 0 },
                    boardGeometry = geometry,
                    palette = palette,
                    inputMode = game.inputMode,
                    isTerminalState = isTerminalState,
                    spokenBoard = null,
                    unitEffects = emptyList(),
                    spotlightUnits = emptyList(),
                    hintHighlight = null,
                    camera = camera,
                    onTap = onTap,
                    onBeginStroke = { _, _, _, _ -> error("A pinch started a stroke") },
                    onDragStep = { _, _, _, _ -> },
                    onCommitStroke = { _, _ -> },
                    onCancelStroke = {},
                    modifier = Modifier.testTag("board"),
                )
            }
        }
        rule.runOnIdle {
            val center = Offset(camera.viewport.width / 2f, camera.viewport.height / 2f)
            camera.zoomAt(center, 1.5f)
            assertTrue(camera.isZoomed)
        }
        return camera
    }

    @Test
    fun quickTapAfterPinchCannotStrandTheCameraBelowFit() {
        val camera = showBoard(isTerminalState = true) { _, _, _ -> error("A finished board received a tap") }

        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("board").performTouchInput {
            down(0, center - Offset(width * 0.3f, 0f))
            down(1, center + Offset(width * 0.3f, 0f))
            moveTo(1, center - Offset(width * 0.15f, 0f))
            up(1)
            up(0)
            // Interrupt the return spring before it can draw its first frame.
            down(0, center)
            up(0)
        }
        rule.mainClock.advanceTimeBy(1_500L)
        rule.runOnIdle {
            assertEquals(camera.fitScale, camera.scale, 0.001f)
            assertEquals((camera.viewport.width - geometry.width * camera.fitScale) / 2f, camera.offsetX, 0.1f)
            assertEquals((camera.viewport.height - geometry.height * camera.fitScale) / 2f, camera.offsetY, 0.1f)
        }
    }

    @Test
    fun quickTapAfterPinchTargetsTheCellVisibleUnderTheFinger() {
        val taps = mutableListOf<Offset>()
        val camera = showBoard(isTerminalState = false) { x, y, _ -> taps.add(Offset(x, y)) }
        rule.mainClock.autoAdvance = false
        val board = rule.onNodeWithTag("board")
        board.performTouchInput {
            down(0, center - Offset(width * 0.3f, 0f))
            down(1, center + Offset(width * 0.3f, 0f))
            moveTo(1, center - Offset(width * 0.15f, 0f))
        }
        // The last column moves by more than one cell as the board returns to fit.
        val cell = Offset(950f, 550f)
        val target = rule.runOnIdle {
            assertTrue(camera.scale < camera.fitScale)
            Offset(camera.offsetX, camera.offsetY) + cell * camera.scale
        }
        board.performTouchInput {
            up(1)
            up(0)
            down(0, target)
            up(0)
        }
        rule.mainClock.advanceTimeBy(1_500L)
        rule.runOnIdle {
            val tap = taps.single()
            assertEquals(cell.x, tap.x, 1f)
            assertEquals(cell.y, tap.y, 1f)
            assertEquals(camera.fitScale, camera.scale, 0.001f)
        }
    }
}
