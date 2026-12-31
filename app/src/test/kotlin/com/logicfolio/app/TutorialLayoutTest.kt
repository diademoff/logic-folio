package com.logicfolio.app

import android.content.res.Configuration
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.logicfolio.app.audio.PuzzleSoundEngine
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.theme.LogicFolioTheme
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.app.ui.FolioSheetHost
import com.logicfolio.app.ui.TutorialScreen
import com.logicfolio.showcase.ShowcaseRegistry
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w390dp-h844dp-port-mdpi")
class TutorialLayoutTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun lesson(name: String, scale: Float = 2f, check: (ComponentActivity) -> Unit) {
        val item = requireNotNull(ShowcaseRegistry.byBackend(name))
        val activity = rule.activity
        val manager = shadowOf(checkNotNull(activity.getSystemService(AccessibilityManager::class.java)))
        val storage = FolioStorage(activity)
        val haptics = PuzzleHapticsEngine(activity)
        val sound = PuzzleSoundEngine(activity)
        try {
            rule.runOnIdle { manager.setTouchExplorationEnabled(true) }
            rule.setContent {
                val config = Configuration(LocalConfiguration.current).apply { fontScale = scale }
                CompositionLocalProvider(
                    LocalConfiguration provides config,
                    LocalDensity provides Density(LocalDensity.current.density, scale),
                ) {
                    LogicFolioTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                        FolioSheetHost {
                            TutorialScreen(item, false, storage, haptics, sound, onBack = {}, onStartPlaying = {})
                        }
                    }
                }
            }
            check(activity)
        } finally {
            rule.runOnIdle { manager.setTouchExplorationEnabled(false) }
            sound.release()
        }
    }

    private fun cell(row: Int, column: Int): SemanticsNodeInteraction {
        val label = rule.activity.getString(R.string.board_cell, row, column, "").trimEnd()
        return rule.onNodeWithContentDescription(label, substring = true)
    }

    private fun assertFullText(text: String, singleLine: Boolean = true) {
        val node = rule.onNodeWithText(text, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode()
        rule.runOnIdle {
            val results = mutableListOf<TextLayoutResult>()
            checkNotNull(node.config[SemanticsActions.GetTextLayoutResult].action)(results)
            val layout = results.single()
            if (singleLine) assertEquals(1, layout.lineCount, text)
            assertFalse(layout.multiParagraph.didExceedMaxLines, text)
            for (line in 0 until layout.lineCount) {
                assertFalse(layout.isLineEllipsized(line), text)
                val width = layout.getLineRight(line) - layout.getLineLeft(line)
                assertTrue(width <= node.boundsInRoot.width + 1f, text)
            }
            assertTrue(layout.getLineBottom(layout.lineCount - 1) <= node.boundsInRoot.height + 1f, text)
        }
    }

    private fun assertContinueButtonFullyVisible(): SemanticsNodeInteraction {
        val label = rule.activity.getString(R.string.tut_btn_got_it)
        assertFullText(label)
        val button = rule.onNodeWithText(label)
        val node = button.fetchSemanticsNode()
        assertTrue(node.size.height <= node.boundsInRoot.height + 1f, label)
        return button
    }

    @Test
    fun pearlShowsTheWholeRuleAboveTheContinueButton() = lesson("pearl") { activity ->
        assertFullText(activity.getString(R.string.tut_pearl_s1_explain), singleLine = false)
        assertContinueButtonFullyVisible()
    }

    @Test
    fun undeadShowsAllThreeVisibilityRulesAboveTheContinueButton() = lesson("undead") { activity ->
        assertFullText(activity.getString(R.string.tut_undead_s1_explain), singleLine = false)
        assertContinueButtonFullyVisible()
    }

    @Test
    @Config(qualifiers = "ru-w390dp-h620dp-xxhdpi")
    fun largeTextLeavesTheRuleButtonAndBoardReachable() = lesson("undead") { activity ->
        assertContinueButtonFullyVisible().performClick()
        rule.onNodeWithText(activity.getString(R.string.key_vampire)).assertIsDisplayed()
        cell(1, 1).assertIsDisplayed()
        cell(3, 3).assertIsDisplayed()
    }

    @Test
    @Config(sdk = [33], qualifiers = "ru-w640dp-h320dp-land-mdpi")
    fun shortLandscapeLessonKeepsTheBoardPlayableBesideTheKeys() = lesson("undead") { activity ->
        fun assertPlayableBoard(phase: String) {
            val board = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionInfo))
            val bounds = board.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val first = cell(1, 1).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            cell(3, 3).assertIsDisplayed()
            val minimum = 120f * rule.density.density
            assertTrue(bounds.width >= minimum && bounds.height >= minimum, "$phase board $bounds, first cell $first")
        }
        assertPlayableBoard("EXPLAIN")
        assertContinueButtonFullyVisible().performTouchInput { click() }
        assertPlayableBoard("ASK")
        cell(1, 1).performTouchInput { click() }
        val key = rule.onNodeWithText(activity.getString(R.string.key_vampire))
        val node = key.fetchSemanticsNode()
        if (node.boundsInRoot.height + 1f < node.size.height) key.performScrollTo()
        assertPlayableBoard("ASK after scrolling")
        key.assertIsDisplayed().performTouchInput { click() }
        assertPlayableBoard("FREE_FINISH")
        rule.onNodeWithText(activity.getString(R.string.tut_free_finish_badge)).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "ru-sw768dp-w1024dp-h768dp-land-mdpi")
    fun landscapeTabletKeepsTheControlsBesideTheBoard() = lesson("undead") { activity ->
        assertContinueButtonFullyVisible().performClick()
        val key = rule.onNodeWithText(activity.getString(R.string.key_vampire)).assertIsDisplayed()
        val lastCell = cell(3, 3).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val button = key.fetchSemanticsNode().boundsInRoot
        assertTrue(lastCell.right <= button.left, "Last cell $lastCell, key $button")
        assertTrue(lastCell.width >= 48f * rule.density.density, "Tablet target $lastCell")
    }

    @Test
    fun largeTextKeepsTheWholeRuleAndButtonVisibleOnAPhone() = lesson("tents") { activity ->
        assertContinueButtonFullyVisible()
        assertFullText(activity.getString(R.string.tut_tents_s1_explain), singleLine = false)
    }

    @Test
    fun largeTextKeepsTheTitleAndStepCounterTogether() = lesson("tents") { activity ->
        fun checkHeader() {
            assertFullText(activity.getString(R.string.game_tents_title))
            assertFullText(activity.getString(R.string.tut_step_counter, 1, 3))
            assertFullText(activity.getString(R.string.btn_skip))
        }
        checkHeader()
        rule.onNodeWithText(activity.getString(R.string.tut_btn_got_it)).performClick()
        checkHeader()
    }

    @Test
    fun largeRectangleTitleFitsOnOneLineWithoutCrowdingTheControls() = lesson("rect") { activity ->
        val title = activity.getString(R.string.game_rect_title)
        val progress = activity.getString(R.string.tut_step_counter, 1, 2)
        val skip = activity.getString(R.string.btn_skip)
        assertFullText(title)
        assertFullText(progress)
        assertFullText(skip)
        val back = rule.onNodeWithContentDescription(activity.getString(R.string.cd_back))
        val stepBounds = rule.onNodeWithText(progress).fetchSemanticsNode().boundsInRoot
        assertTrue(back.fetchSemanticsNode().boundsInRoot.right <= stepBounds.left)
        assertTrue(stepBounds.right <= rule.onNodeWithText(skip).fetchSemanticsNode().boundsInRoot.left)
        assertContinueButtonFullyVisible().performClick()
        assertFullText(title)
        cell(1, 1).assertIsDisplayed()
        cell(4, 4).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "ru-w390dp-h840dp-port-xhdpi")
    fun defaultTextKeepsTheTowersInstructionsOpen() = lesson("towers", scale = 1f) { activity ->
        reachTowersFreeFinish()
        assertFullText(activity.getString(R.string.tut_towers_s2_body), singleLine = false)
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand)).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "ru-w390dp-h840dp-port-xhdpi")
    fun largeTextLeavesRoomForTowersAndItsInstructions() = checkTowers(1.5f)

    @Test
    @Config(qualifiers = "ru-w390dp-h840dp-port-xhdpi")
    fun maximumTextLeavesRoomForTowersAndItsInstructions() = checkTowers(2f)

    private fun reachTowersFreeFinish() {
        assertContinueButtonFullyVisible().performClick()
        cell(1, 1).performClick()
        rule.onNodeWithText("4").performClick()
    }

    private fun checkTowers(scale: Float) = lesson("towers", scale) { activity ->
        reachTowersFreeFinish()
        val body = activity.getString(R.string.tut_towers_s2_body)
        fun assertPlayable() {
            val bounds = cell(4, 4).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val minimum = 40f * rule.density.density
            assertTrue(bounds.width >= minimum && bounds.height >= minimum, "Tower cell at $scale: $bounds")
            assertFullText(activity.getString(R.string.tut_free_finish_badge))
            assertFullText(activity.getString(R.string.tut_towers_s2_title), singleLine = false)
            rule.onNodeWithText(body).assertDoesNotExist()
            assertFullText(activity.getString(R.string.btn_reset))
            assertFullText(activity.getString(R.string.action_pencil))
        }
        assertPlayable()
        val bounds = cell(4, 4).fetchSemanticsNode().boundsInRoot
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand)).performTouchInput { click() }
        assertFullText(body, singleLine = false)
        cell(4, 4).assertDoesNotExist()
        rule.onNodeWithText(activity.getString(R.string.btn_close)).assertIsDisplayed().performClick()
        assertTrue(cell(4, 4).fetchSemanticsNode().boundsInRoot == bounds, "Reading must preserve the board bounds")
        assertPlayable()
        cell(1, 2).performClick()
        rule.onNodeWithText("3").performClick()
        rule.onNodeWithContentDescription(activity.getString(R.string.board_cell, 1, 2, "3"), substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun largeTextLeavesRoomForBothModesAndHistoryInFreeFinish() = lesson("tents") { activity ->
        val gotIt = activity.getString(R.string.tut_btn_got_it)
        val grass = activity.getString(R.string.action_grass)
        rule.onNodeWithText(gotIt).performClick()
        cell(1, 1).performClick()
        rule.onNodeWithText(gotIt).performClick()
        rule.onNodeWithText(grass).performClick()
        cell(2, 1).performClick()
        rule.onNodeWithText(activity.getString(R.string.tut_free_finish_badge)).assertIsDisplayed()
        assertFullText(activity.getString(R.string.action_tent))
        assertFullText(grass)
        assertFullText(activity.getString(R.string.btn_undo))
        assertFullText(activity.getString(R.string.btn_reset))
        cell(4, 4).assertIsDisplayed()
    }
}
