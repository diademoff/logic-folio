package com.logicfolio.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.logicfolio.app.board.BoardCameraState
import com.logicfolio.app.board.PuzzleBoardCanvas
import com.logicfolio.app.theme.LocalReducedMotion
import com.logicfolio.showcase.ShowcaseRegistry
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.BoardGeometry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class BoardCameraPanTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val camera = BoardCameraState()
    private val viewportSide = mutableIntStateOf(280)
    private val tileSize = mutableIntStateOf(100)

    private fun showBoard() {
        val game = checkNotNull(ShowcaseRegistry.byBackend("solo"))
        val palette = game.paletteMapper.resolve(game.game, false)
        rule.setContent {
            val tile = tileSize.intValue
            CompositionLocalProvider(LocalReducedMotion provides true) {
                PuzzleBoardCanvas(
                    snapshot = null,
                    backingBitmap = null,
                    frameVersion = { 0 },
                    boardGeometry = BoardGeometry(tile, 0, 0, tile * 10, tile * 10),
                    palette = palette,
                    inputMode = game.inputMode,
                    isTerminalState = false,
                    spokenBoard = null,
                    unitEffects = emptyList(),
                    spotlightUnits = emptyList(),
                    hintHighlight = null,
                    camera = camera,
                    onTap = { _, _, _ -> error("Pan triggered a tap") },
                    onBeginStroke = { _, _, _, _ -> error("Pan started a stroke") },
                    onDragStep = { _, _, _, _ -> error("Pan moved a stroke") },
                    onCommitStroke = { _, _ -> error("Pan committed a stroke") },
                    onCancelStroke = { error("Pan canceled a stroke") },
                    modifier = Modifier.size(viewportSide.intValue.dp).testTag("board"),
                )
            }
        }
    }

    @Test
    fun fitKeepsTheWholeBoardVisibleInAShortViewport() {
        camera.fitTo(IntSize(900, 240), 1700, 2048)
        assertTrue(camera.offsetX >= 0f)
        assertTrue(camera.offsetY >= 0f)
        assertTrue(2048 * camera.scale <= camera.viewport.height)
    }

    @Test
    fun viewportAndTileResizeKeepTheSameCenterAndRelativeZoomUntilReset() {
        showBoard()
        rule.runOnIdle {
            camera.scale *= 2f
            camera.offsetX = camera.viewport.width / 2f - 400f * camera.scale
            camera.offsetY = camera.viewport.height / 2f - 600f * camera.scale
            viewportSide.intValue = 210
        }
        rule.runOnIdle { tileSize.intValue = 80 }
        rule.runOnIdle {
            val center = Offset(camera.viewport.width / 2f, camera.viewport.height / 2f)
            val point = camera.screenToGame(center)
            assertEquals(2f, camera.scale / camera.fitScale, 0.001f)
            assertEquals(0.4f, point.x / 800f, 0.001f)
            assertEquals(0.6f, point.y / 800f, 0.001f)
            camera.fitTo(camera.viewport, 800, 800)
            assertFalse(camera.isZoomed)
            assertEquals(400f, camera.screenToGame(center).x, 0.01f)
        }
    }

    @Test
    fun singleFingerPanKeepsFittedBoardCenteredAndClampsZoomedBoard() {
        showBoard()
        fun panRight() {
            rule.onNodeWithTag("board").performTouchInput {
                down(center)
                moveTo(center + Offset(width * 0.1f, 0f))
                moveTo(center + Offset(width * 0.25f, 0f))
                up()
            }
        }
        val start = rule.runOnIdle { camera.offsetX }
        panRight()
        val width = rule.runOnIdle {
            assertEquals(start, camera.offsetX, 0.1f)
            camera.scale *= 2f
            camera.offsetX = -camera.viewport.width * 0.35f
            camera.viewport.width
        }
        panRight()
        rule.runOnIdle { assertEquals(-width * 0.1f, camera.offsetX, 0.1f) }
        panRight()
        rule.runOnIdle { assertEquals(0f, camera.offsetX, 0.1f) }
    }
}
