package com.logicfolio.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.showcase.ShowcaseRegistry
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
        rule.onNodeWithContentDescription("Puzzle menu").assertExists()
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()

        rule.onNodeWithText("Skip").assertDoesNotExist()
        rule.onNodeWithContentDescription("Puzzle menu").assertIsDisplayed()
    }
}
