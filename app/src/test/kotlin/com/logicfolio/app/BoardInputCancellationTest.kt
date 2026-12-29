package com.logicfolio.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import com.logicfolio.app.board.BoardCameraState
import com.logicfolio.app.board.PuzzleBoardCanvas
import com.logicfolio.app.theme.LocalReducedMotion
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.SgtpSave
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class BoardInputCancellationTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()
    private val visible = mutableStateOf(true)
    private val events = mutableListOf<String>()

    private fun showBoard(fixture: SessionFixture) {
        fixture.loadLesson()
        val camera = BoardCameraState()
        val c = fixture.controller
        val view = fixture.view
        rule.setContent {
            if (visible.value) CompositionLocalProvider(LocalReducedMotion provides true) {
                PuzzleBoardCanvas(
                    snapshot = c.boardSnapshot,
                    backingBitmap = c.backingBitmap,
                    frameVersion = c.frameVersion,
                    boardGeometry = c.boardGeometry,
                    palette = c.palette,
                    backendName = fixture.showcase.backendName,
                    inputMode = fixture.showcase.inputMode,
                    isTerminalState = false,
                    spokenBoard = c.spokenBoard,
                    unitEffects = emptyList(),
                    spotlightUnits = emptyList(),
                    hintHighlight = null,
                    camera = camera,
                    onTap = { x, y, secondary ->
                        events += if (secondary) "secondary" else "primary"
                        c.onTap(x, y, secondary, view)
                    },
                    onSpokenAction = { x, y, button ->
                        events += if (button == Buttons.RIGHT_BUTTON) "secondary" else "primary"
                        c.onSpokenAction(x, y, button, view)
                    },
                    onBeginStroke = { x, y, mx, my ->
                        events += "begin"
                        c.onBeginStroke(x, y, mx, my, view)
                    },
                    onDragStep = { x, y, mx, my -> c.onDragStep(x, y, mx, my, view) },
                    onCommitStroke = { x, y ->
                        events += "commit"
                        c.onCommitStroke(x, y, view)
                    },
                    onCancelStroke = {
                        events += "cancel"
                        c.onCancelStroke()
                    },
                    modifier = Modifier.testTag("board"),
                )
            }
        }
    }

    @Test
    fun canceledTapAndStrokeLeaveNoMoveOrHeldButton() {
        SessionFixture("slant").use { fixture ->
            showBoard(fixture)
            val board = rule.onNodeWithTag("board")
            board.performTouchInput {
                down(center)
                cancel()
                down(center)
                moveTo(center + Offset(width * 0.2f, 0f))
                cancel()
            }
            rule.runOnIdle {
                assertEquals(listOf("begin", "cancel"), events)
                assertFalse(fixture.controller.hud.canUndo)
            }
            board.performTouchInput {
                down(center)
                up()
            }
            rule.runOnIdle { assertEquals(listOf("begin", "cancel", "primary"), events) }
        }
    }

    @Test
    fun pinchAndRepinchNeverCommitTheInterruptedStroke() {
        SessionFixture("slant").use { fixture ->
            showBoard(fixture)
            rule.onNodeWithTag("board").performTouchInput {
                down(0, center)
                moveTo(0, center + Offset(width * 0.2f, 0f))
                down(1, center - Offset(width * 0.1f, 0f))
                moveTo(1, center - Offset(width * 0.3f, 0f))
                up(1)
                moveTo(0, center)
                down(2, center - Offset(width * 0.2f, 0f))
                moveTo(2, center - Offset(width * 0.3f, 0f))
                up(0)
                up(2)
            }
            rule.runOnIdle {
                assertEquals(listOf("begin", "cancel"), events)
                assertFalse(fixture.controller.hud.canUndo)
            }
        }
    }

    @Test
    fun removingBoardDuringNativeDragRollsBackBeforeRelease() {
        SessionFixture("mines").use { fixture ->
            showBoard(fixture)
            rule.onNodeWithTag("board").performTouchInput {
                down(center)
                moveTo(center + Offset(width * 0.2f, 0f))
            }
            rule.runOnIdle { visible.value = false }
            rule.runOnIdle {
                assertEquals(listOf("begin", "cancel"), events)
                assertFalse(fixture.controller.hud.canUndo)
            }
        }
    }

    @Test
    fun unsupportedRightClickAndLongPressDoNotFallBackToAPrimaryMove() {
        SessionFixture("untangle").use { fixture ->
            showBoard(fixture)
            val board = rule.onNodeWithTag("board")
            board.performTouchInput { down(center) }
            rule.mainClock.advanceTimeBy(1_200)
            board.performTouchInput { up() }
            board.performMouseInput {
                moveTo(center)
                press(MouseButton.Secondary)
                release(MouseButton.Secondary)
            }
            rule.runOnIdle { assertEquals(emptyList(), events) }
        }
    }

    @Test
    fun longPressWithASecondaryActionFiresOnlyOnce() {
        SessionFixture("slant").use { fixture ->
            showBoard(fixture)
            val board = rule.onNodeWithTag("board")
            board.performTouchInput { down(center) }
            rule.mainClock.advanceTimeBy(1_200)
            board.performTouchInput { up() }
            rule.runOnIdle { assertEquals(listOf("secondary"), events) }
        }
    }

    @Test
    fun rightClickAlwaysUsesRightButtonAndLeftClickFollowsSelectedMode() {
        SessionFixture("slant").use { fixture ->
            showBoard(fixture)
            rule.runOnIdle { fixture.controller.secondaryMode = true }
            rule.onNodeWithTag("board").performMouseInput {
                moveTo(center)
                press(MouseButton.Primary)
                release(MouseButton.Primary)
                moveTo(center + Offset(width * 0.2f, 0f))
                press(MouseButton.Secondary)
                release(MouseButton.Secondary)
            }
            rule.runOnIdle {
                val save = SgtpSave.parse(checkNotNull(fixture.controller.exportSgtp()))
                assertEquals(listOf("/1,1", "/2,1"), save.values("MOVE"))
            }
        }
    }

    @Test
    fun secondaryClickNeedsReleaseAndNeverPaintsWithThePrimaryButton() {
        SessionFixture("slant").use { fixture ->
            showBoard(fixture)
            rule.onNodeWithTag("board").performMouseInput {
                moveTo(center)
                press(MouseButton.Secondary)
                cancel()
                press(MouseButton.Secondary)
                moveTo(center + Offset(width * 0.2f, 0f))
                release(MouseButton.Secondary)
                press(MouseButton.Secondary)
                release(MouseButton.Secondary)
            }
            rule.runOnIdle { assertEquals(listOf("secondary"), events) }
        }
    }
}
