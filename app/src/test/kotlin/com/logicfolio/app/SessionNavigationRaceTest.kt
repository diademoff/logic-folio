package com.logicfolio.app

import android.view.accessibility.AccessibilityManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.showcase.ShowcaseRegistry
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import name.boyle.chris.sgtpuzzles.engine.Midend
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class SessionNavigationRaceTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun systemBackDuringTutorialEntryReturnsToTheBoard() {
        val mines = checkNotNull(ShowcaseRegistry.byBackend("mines"))
        val board = Midend.fromGameId(mines.game, mines.tutorial.frozenGameId)
        FolioStorage(rule.activity).flushGameNow(mines.backendName, board.serialise().serialise())
        rule.onNodeWithContentDescription("Play · Mines").performClick()
        val tutorial = rule.onNodeWithContentDescription("Interactive tutorial")
        tutorial.assertIsDisplayed()
        val loading = rule.activity.getString(R.string.generating_board)
        rule.waitUntil(timeoutMillis = 5_000) {
            rule.onAllNodesWithText(loading).fetchSemanticsNodes().isEmpty()
        }

        // Check that both screens are composed when the system delivers Back.
        rule.mainClock.autoAdvance = false
        tutorial.performClick()
        rule.mainClock.advanceTimeBy(64)
        rule.onNodeWithText("Skip").assertExists()
        // The departing route still draws but no longer advertises controls to accessibility.
        rule.onNodeWithContentDescription("Puzzle menu", useUnmergedTree = true).assertExists()
        rule.onNodeWithContentDescription("Puzzle menu").assertDoesNotExist()
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()

        rule.onNodeWithText("Skip").assertDoesNotExist()
        rule.onNodeWithContentDescription("Puzzle menu").assertIsDisplayed()
    }

    @Test
    fun systemBackWhileHoldingSkipCannotOpenTheGameOnRelease() {
        rule.onNodeWithContentDescription("Interactive tutorial · Mines").performClick()
        val skip = rule.onNodeWithText("Skip").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        backBeforeRelease(skip.center)
        rule.onNodeWithContentDescription("Settings").assertIsDisplayed()
        rule.onNodeWithContentDescription("Puzzle menu").assertDoesNotExist()
    }

    @Test
    fun systemBackWhileHoldingTheTutorialButtonCannotOpenALessonOnRelease() {
        val mines = checkNotNull(ShowcaseRegistry.byBackend("mines"))
        val board = Midend.fromGameId(mines.game, mines.tutorial.frozenGameId)
        FolioStorage(rule.activity).flushGameNow(mines.backendName, board.serialise().serialise())
        rule.onNodeWithContentDescription("Play · Mines").performClick()
        val tutorial = rule.onNodeWithContentDescription("Interactive tutorial")
        val button = tutorial.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        backBeforeRelease(button.center)
        rule.onNodeWithContentDescription("Settings").assertIsDisplayed()
        rule.onNodeWithText("Skip").assertDoesNotExist()
    }

    private fun backBeforeRelease(center: Offset) {
        rule.mainClock.autoAdvance = false
        rule.onRoot().performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(32)
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.onRoot().performTouchInput { up() }
        rule.mainClock.advanceTimeBy(350)
    }

    @Test
    fun systemBackDiscardsTheFinalDigitReleasedBeforeTheNextFrame() {
        val activity = rule.activity
        val storage = FolioStorage(activity)
        val item = checkNotNull(ShowcaseRegistry.byBackend("unequal"))
        val game = Midend.fromGameId(item.game, "3:3,1,2,1,2L,3,2,0U,1,")
        storage.flushGameNow("unequal", game.serialise().serialise())
        val manager = shadowOf(checkNotNull(activity.getSystemService(AccessibilityManager::class.java)))
        try {
            rule.runOnIdle { manager.setTouchExplorationEnabled(true) }
            val play = hasContentDescription("Play · Unequal")
            rule.onNode(hasScrollToIndexAction()).performScrollToNode(play)
            rule.mainClock.autoAdvance = false
            rule.onNode(play).performClick()
            val cell = activity.getString(R.string.board_cell, 3, 2, "")
            rule.waitUntil(timeoutMillis = 5_000) {
                rule.mainClock.advanceTimeBy(32)
                rule.onAllNodesWithContentDescription(cell, substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            rule.mainClock.advanceTimeBy(500)
            rule.onNodeWithContentDescription("Puzzle menu").assertIsDisplayed()
            rule.onNodeWithContentDescription(cell, substring = true).performClick()
            rule.mainClock.advanceTimeBy(350)
            val digit = rule.onNodeWithText("3").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            backBeforeRelease(digit.center)
            rule.onNodeWithContentDescription("Puzzle menu").assertDoesNotExist()
            assertEquals(0, storage.loadStats("unequal").solvedCount)
        } finally {
            rule.runOnIdle { manager.setTouchExplorationEnabled(false) }
            rule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun systemBackDiscardsTheLastTutorialTapBeforeRelease() = leaveInertiaBeforeRelease(drag = false)

    @Test
    fun systemBackRollsBackTheLastTutorialDragBeforeRelease() = leaveInertiaBeforeRelease(drag = true)

    @Test
    fun systemBackDiscardsATapReleasedBeforeTheNextFrame() =
        leaveInertiaBeforeRelease(drag = false, immediate = true)

    @Test
    fun systemBackDiscardsADragReleasedBeforeTheNextFrame() =
        leaveInertiaBeforeRelease(drag = true, immediate = true)

    private fun leaveInertiaBeforeRelease(drag: Boolean, immediate: Boolean = false) {
        val activity = rule.activity
        val storage = FolioStorage(activity)
        val manager = shadowOf(checkNotNull(activity.getSystemService(AccessibilityManager::class.java)))
        fun cell(row: Int, column: Int, text: String) =
            rule.onNodeWithContentDescription(activity.getString(R.string.board_cell, row, column, text))

        try {
            rule.runOnIdle { manager.setTouchExplorationEnabled(true) }
            val lesson = hasContentDescription("Interactive tutorial · Inertia")
            rule.onNode(hasScrollToIndexAction()).performScrollToNode(lesson)
            rule.onNode(lesson).performClick()
            rule.onNodeWithText("Got it →").assertIsDisplayed()
            rule.mainClock.autoAdvance = false
            rule.onNodeWithText("Got it →").performClick()
            rule.mainClock.advanceTimeBy(500)
            cell(1, 3, "gem").performClick()
            rule.mainClock.advanceTimeBy(500)
            cell(4, 3, "empty").performClick()
            rule.mainClock.advanceTimeBy(500)
            cell(4, 3, "player, cursor").assertIsDisplayed()

            val gem = cell(4, 2, "gem").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            rule.onRoot().performTouchInput {
                down(gem.center)
                if (drag) moveTo(gem.center - Offset(gem.width * 0.3f, 0f))
            }
            rule.mainClock.advanceTimeBy(32)
            // Inertia previews the slide on press but only commits it on release.
            if (drag) cell(4, 1, "player, cursor").assertIsDisplayed()
            assertFalse(storage.loadStats("inertia").tutorialCompleted)
            rule.runOnIdle { activity.onBackPressedDispatcher.onBackPressed() }
            if (!immediate) {
                rule.mainClock.advanceTimeBy(64)
                rule.onNodeWithText("Skip", useUnmergedTree = true).assertExists()
                rule.onNodeWithText("Skip").assertDoesNotExist()
                rule.onNodeWithContentDescription("Settings").assertExists()
            }
            rule.onRoot().performTouchInput { up() }
            rule.mainClock.advanceTimeBy(300)
            rule.onNodeWithText("Skip").assertDoesNotExist()
            assertFalse(storage.loadStats("inertia").tutorialCompleted)
        } finally {
            rule.runOnIdle { manager.setTouchExplorationEnabled(false) }
            rule.mainClock.autoAdvance = true
        }
    }
}
