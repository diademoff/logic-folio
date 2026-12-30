package com.logicfolio.app.parity

import androidx.activity.BackEventCompat
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.logicfolio.app.MainActivity
import com.logicfolio.app.R
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.showcase.ShowcaseRegistry
import kotlin.test.Test
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.Midend
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ParityPredictiveBackTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun playScreenAllowsPredictiveBackCancelAndCommitAndFlushesPostMoveSave() {
        val mines = checkNotNull(ShowcaseRegistry.byBackend("mines"))
        val board = Midend.fromGameId(mines.game, mines.tutorial.frozenGameId)
        val initialSave = board.serialise().serialise()
        val storage = FolioStorage(rule.activity)
        storage.flushGameNow(mines.backendName, initialSave)

        rule.onNodeWithContentDescription("Play · Mines").performClick()
        val loading = rule.activity.getString(R.string.generating_board)
        rule.waitUntil(timeoutMillis = 5_000) {
            rule.onAllNodesWithText(loading).fetchSemanticsNodes().isEmpty()
        }
        val menuNode = rule.onNodeWithContentDescription("Puzzle menu").assertIsDisplayed()
        val restBounds = menuNode.getUnclippedBoundsInRoot()

        // Make a real flag move on the Mines board so state is dirty and Undo enables.
        rule.onNodeWithText(rule.activity.getString(R.string.action_flag)).performClick()
        rule.onRoot().performTouchInput {
            click(Offset(center.x + width * 0.14f, center.y + height * 0.08f))
        }
        rule.waitForIdle()
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.cd_undo)).assertIsEnabled()

        // Predictive back start -> progress(0.5) must visibly scale/shift the outgoing screen (C4), then cancel stays on Play.
        rule.runOnIdle {
            val d = rule.activity.onBackPressedDispatcher
            d.dispatchOnBackStarted(BackEventCompat(0f, 100f, 0f, BackEventCompat.EDGE_LEFT))
            d.dispatchOnBackProgressed(BackEventCompat(60f, 100f, 0.5f, BackEventCompat.EDGE_LEFT))
        }
        rule.waitForIdle()
        val midBounds = rule.onNodeWithContentDescription("Puzzle menu").getUnclippedBoundsInRoot()
        assertTrue(
            midBounds.top > restBounds.top + 10.dp,
            "Predictive back p=0.5 must scale PlayScreen inward (rest=$restBounds, mid=$midBounds)",
        )
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.dispatchOnBackCancelled() }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Puzzle menu").assertIsDisplayed()

        // Predictive back start -> progress -> commit must return to Gallery and flush the new save.
        rule.runOnIdle {
            val d = rule.activity.onBackPressedDispatcher
            d.dispatchOnBackStarted(BackEventCompat(0f, 100f, 0f, BackEventCompat.EDGE_LEFT))
            d.dispatchOnBackProgressed(BackEventCompat(90f, 100f, 0.6f, BackEventCompat.EDGE_LEFT))
            d.onBackPressed()
        }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Settings").assertIsDisplayed()
        val afterSave = storage.loadGameSave("mines")
        assertNotNull(afterSave)
        assertNotEquals(initialSave, afterSave, "Predictive back exit must flush dirty move state")
    }

    @Test
    fun tutorialScreenSupportsPredictiveBackCancelAndCommit() {
        rule.onNodeWithContentDescription("Interactive tutorial · Mines").performClick()
        rule.onNodeWithText("Skip").assertIsDisplayed()
        val restBounds = rule.onNodeWithText("Skip").getUnclippedBoundsInRoot()

        rule.runOnIdle {
            val d = rule.activity.onBackPressedDispatcher
            d.dispatchOnBackStarted(BackEventCompat(0f, 100f, 0f, BackEventCompat.EDGE_LEFT))
            d.dispatchOnBackProgressed(BackEventCompat(60f, 100f, 0.5f, BackEventCompat.EDGE_LEFT))
        }
        rule.waitForIdle()
        val midBounds = rule.onNodeWithText("Skip").getUnclippedBoundsInRoot()
        assertTrue(
            midBounds.top > restBounds.top + 10.dp,
            "Tutorial predictive back must scale inward at p=0.5 (rest=$restBounds, mid=$midBounds)",
        )
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.dispatchOnBackCancelled() }
        rule.waitForIdle()
        rule.onNodeWithText("Skip").assertIsDisplayed()

        rule.runOnIdle {
            val d = rule.activity.onBackPressedDispatcher
            d.dispatchOnBackStarted(BackEventCompat(0f, 100f, 0f, BackEventCompat.EDGE_LEFT))
            d.dispatchOnBackProgressed(BackEventCompat(90f, 100f, 0.6f, BackEventCompat.EDGE_LEFT))
            d.onBackPressed()
        }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Settings").assertIsDisplayed()
    }

    @Test
    fun predictiveBackCommitWorksCleanlyUnderReducedMotion() {
        val mines = checkNotNull(ShowcaseRegistry.byBackend("mines"))
        val board = Midend.fromGameId(mines.game, mines.tutorial.frozenGameId)
        val storage = FolioStorage(rule.activity)
        storage.updateSettings { it.copy(reducedMotion = true) }
        storage.flushGameNow(mines.backendName, board.serialise().serialise())

        rule.onNodeWithContentDescription("Play · Mines").performClick()
        val loading = rule.activity.getString(R.string.generating_board)
        rule.waitUntil(timeoutMillis = 5_000) {
            rule.onAllNodesWithText(loading).fetchSemanticsNodes().isEmpty()
        }
        rule.onNodeWithContentDescription("Puzzle menu").assertIsDisplayed()

        rule.runOnIdle {
            val d = rule.activity.onBackPressedDispatcher
            d.dispatchOnBackStarted(BackEventCompat(0f, 100f, 0f, BackEventCompat.EDGE_LEFT))
            d.dispatchOnBackProgressed(BackEventCompat(90f, 100f, 0.6f, BackEventCompat.EDGE_LEFT))
            d.onBackPressed()
        }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Settings").assertIsDisplayed()
    }
}
