package com.logicfolio.app.parity

import androidx.activity.ComponentActivity
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.logicfolio.app.theme.LogicFolioTheme
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.app.ui.ActivePresses
import com.logicfolio.app.ui.InkPillRow
import com.logicfolio.app.ui.UndoTimeMachineBar
import com.logicfolio.app.ui.pressScale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-port-mdpi")
class ParityTouchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun compressionHasFixedEdgeTravelAndWaitsForEveryFinger() {
        for (extent in listOf(48f, 90f, 240f, 480f)) {
            val scale = pressScale(extent, 1f)
            assertTrue(extent * (1f - scale) / 2f in 2.99f..4.01f)
            assertEquals(scale, pressScale(3f * extent, 3f))
        }
        val presses = ActivePresses()
        val a = PressInteraction.Press(Offset.Zero)
        val b = PressInteraction.Press(Offset.Zero)
        assertTrue(presses.changed(a))
        assertFalse(presses.changed(b))
        assertFalse(presses.changed(PressInteraction.Cancel(a)))
        assertFalse(presses.changed(PressInteraction.Release(a)))
        assertTrue(presses.changed(PressInteraction.Release(b)))
    }

    @Test
    fun pillDragCommitsOnceOnReleaseAndCancelRestoresSelection() {
        var selected by mutableIntStateOf(0)
        val calls = mutableListOf<Int>()
        rule.setContent {
            LogicFolioTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, reducedMotion = false) {
                InkPillRow(
                    labels = listOf("One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight"),
                    selectedIndex = selected,
                    onSelect = { selected = it; calls.add(it) },
                    pillColor = { Color.Black },
                    chipTagPrefix = "tab",
                )
            }
        }
        val first = rule.onNodeWithTag("tab0")
        assertTrue(first.getUnclippedBoundsInRoot().height >= 48.dp)
        val third = rule.onNodeWithTag("tab2")
        val distance = third.fetchSemanticsNode().boundsInRoot.center.x -
            first.fetchSemanticsNode().boundsInRoot.center.x
        first.performTouchInput {
            down(center)
            moveTo(center + Offset(distance, 0f))
        }
        rule.runOnIdle { assertTrue(calls.isEmpty()) }
        first.performTouchInput { up() }
        rule.runOnIdle { assertEquals(listOf(2), calls) }
        third.performTouchInput {
            down(center)
            moveTo(center - Offset(distance, 0f))
            cancel()
        }
        rule.runOnIdle { assertEquals(listOf(2), calls) }
        assertEquals(
            third.getUnclippedBoundsInRoot().left.value,
            rule.onNodeWithTag("inkPill").getUnclippedBoundsInRoot().left.value,
            1f,
        )
    }

    @Test
    fun scrubberClampsRtlDragsDeduplicatesStepsAndAcceptsAccessibleSeek() {
        var pos by mutableIntStateOf(3)
        val calls = mutableListOf<Int>()
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                LogicFolioTheme(themeMode = ThemeMode.DARK, dynamicColor = false, reducedMotion = true) {
                    UndoTimeMachineBar(
                        historyPos = pos,
                        historyCount = 5,
                        onSeek = { pos = it; calls.add(it) },
                        onDone = {},
                    )
                }
            }
        }
        val track = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
        assertEquals(48.dp, track.getUnclippedBoundsInRoot().height)
        track.performTouchInput {
            down(center)
            moveTo(Offset(-10f, center.y))
            moveTo(Offset(-30f, center.y))
            moveTo(Offset(right + 30f, center.y))
            up()
        }
        rule.runOnIdle { assertEquals(listOf(5, 1), calls) }
        track.performSemanticsAction(SemanticsActions.SetProgress) { it(2f) }
        rule.runOnIdle { assertEquals(3, pos) }
    }
}
