package com.logicfolio.app.board

import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ExperimentalComposeRuntimeApi
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.logicfolio.app.theme.LocalReducedMotion
import com.logicfolio.showcase.ShowcaseRegistry
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.BoardGeometry
import name.boyle.chris.sgtpuzzles.engine.MinesSnapshot
import name.boyle.chris.sgtpuzzles.engine.NetSnapshot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock

@OptIn(ExperimentalComposeRuntimeApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BoardAnimationClockTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val camera = BoardCameraState()
    private var displayed: NetSnapshot? = null
    private val net = mutableStateOf(
        NetSnapshot(
            width = 2, height = 1, wrapping = false, sourceX = 0, sourceY = 0, orgX = 0, orgY = 0,
            wires = intArrayOf(1, 2), barriers = IntArray(2), powered = booleanArrayOf(true, false),
            locked = BooleanArray(2), hasError = BooleanArray(2), completed = false, progress = 0.5f,
        ),
    )

    private fun show(effect: UnitVisualEffect? = null, reducedMotion: Boolean = false) {
        rule.mainClock.autoAdvance = false
        val game = checkNotNull(ShowcaseRegistry.byBackend(if (effect == null) "net" else "flip"))
        val palette = game.paletteMapper.resolve(game.game, false)
        val bitmap = if (effect == null) null else ImageBitmap(136, 72)
        rule.setContent {
            CompositionLocalProvider(LocalReducedMotion provides reducedMotion) {
                val snapshot = if (bitmap == null) net.value else null
                SideEffect { displayed = snapshot }
                PuzzleBoardCanvas(
                    snapshot = snapshot,
                    backingBitmap = bitmap,
                    frameVersion = { 1 },
                    boardGeometry = BoardGeometry(64, 4, 4, 136, 72),
                    palette = palette,
                    inputMode = game.inputMode,
                    isTerminalState = bitmap != null,
                    spokenBoard = null,
                    unitEffects = listOfNotNull(effect),
                    spotlightUnits = emptyList(),
                    hintHighlight = null,
                    camera = camera,
                    onTap = { _, _, _ -> },
                    onBeginStroke = { _, _, _, _ -> },
                    onDragStep = { _, _, _, _ -> },
                    onCommitStroke = { _, _ -> },
                    onCancelStroke = {},
                    backendName = game.backendName,
                )
            }
        }
    }

    // Let composition settle, then check whether the board still requests another frame.
    private fun needsFrameAfter(ms: Long): Boolean {
        ShadowSystemClock.advanceBy(Duration.ofMillis(ms))
        rule.mainClock.advanceTimeBy(64)
        return rule.runOnIdle { Recomposer.runningRecomposers.value.any { it.hasPendingWork } }
    }

    @Test
    fun scrubbingShowsEachMinesPositionImmediatelyWithoutReplayingItsCascade() {
        val animator = NativeBoardAnimator()
        val hidden = MinesSnapshot(3, 3, 1, IntArray(9) { -2 }, BooleanArray(9), BooleanArray(9), false, false, 0f)
        val revealed = hidden.copy(cells = intArrayOf(0, 0, 0, 0, 1, 1, 0, 1, -2))
        animator.synchronize(1, hidden, false, false, 64f, 10L)
        animator.synchronize(1, revealed, false, false, 64f, 20L)
        assertEquals(-2, animator.effectiveMinesCell(0, 0, 20L))
        assertTrue(animator.hasActiveAnimations(20L))
        for ((i, snapshot) in listOf(hidden, revealed, hidden, revealed).withIndex()) {
            val now = 30L + 16L * i
            animator.synchronize(1, snapshot, false, true, 64f, now)
            assertFalse(animator.hasActiveAnimations(now))
            for (index in snapshot.cells.indices) {
                val cell = snapshot.cells[index]
                assertEquals(cell, animator.effectiveMinesCell(index, cell, now))
            }
        }
        animator.synchronize(1, revealed, false, false, 64f, 100L)
        assertFalse(animator.hasActiveAnimations(100L))
        animator.synchronize(2, hidden, false, false, 64f, 110L)
        assertFalse(animator.hasActiveAnimations(110L))
    }

    @Test
    fun netPulsesOnEntryAndAfterRotationButStopsAtRest() {
        show()
        assertTrue(needsFrameAfter(0))
        assertFalse(needsFrameAfter(2_000))
        val rotated = net.value.copy(wires = intArrayOf(1, 8))
        rule.runOnIdle {
            net.value = rotated
            // Publish this write before advancing the paused frame clock.
            Snapshot.sendApplyNotifications()
        }
        assertTrue(needsFrameAfter(0))
        assertSame(rotated, displayed)
        assertFalse(needsFrameAfter(2_000))
    }

    @Test
    fun reducedMotionDoesNotStartANetPulse() {
        show(reducedMotion = true)
        assertFalse(needsFrameAfter(0))
    }

    @Test
    fun bitmapVictoryKeepsDrawingUntilTheLastDelayedTileSettles() {
        show(UnitVisualEffect(64, 0, 64, 64, UnitEffectKind.WIN_WAVE, 480, SystemClock.uptimeMillis()))
        assertTrue(needsFrameAfter(0))
        assertTrue(needsFrameAfter(650))
        assertFalse(needsFrameAfter(600))
    }

    @Test
    fun zoomControlRecomposesOnlyWhenItsVisibilityChanges() {
        val observed = mutableListOf<Boolean>()
        rule.setContent {
            val visible = camera.isZoomed
            SideEffect { observed += visible }
        }
        for (scale in listOf(1.005f, 1.5f, 2f, 3f, 1f)) {
            rule.runOnIdle { camera.scale = scale }
        }
        rule.runOnIdle { assertEquals(listOf(false, true, false), observed) }
    }
}
