package com.logicfolio.app

import android.content.res.Configuration
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.logicfolio.app.audio.PuzzleSoundEngine
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.theme.LogicFolioTheme
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.app.ui.KeyStripRow
import com.logicfolio.app.ui.PlayScreen
import com.logicfolio.showcase.ShowcaseRegistry
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.Solo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "de-w390dp-h844dp-port-mdpi")
class CompactPlayLayoutTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val board = SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionInfo)

    private fun SemanticsNodeInteraction.reveal(): Rect {
        val before = fetchSemanticsNode()
        if (before.boundsInRoot.width < before.size.width || before.boundsInRoot.height < before.size.height) {
            performScrollTo()
        }
        val node = assertIsDisplayed().fetchSemanticsNode()
        val bounds = node.boundsInRoot
        assertTrue(bounds.width >= 48f && bounds.height >= 48f, "Undersized key at $bounds")
        assertTrue(bounds.width >= node.size.width && bounds.height >= node.size.height, "Clipped key at $bounds")
        return bounds
    }

    private fun verifySoloKeys(params: String, expectedCount: Int) {
        val keys = Solo.requestKeys(Solo.decodeParams(params)).labels
        assertEquals(expectedCount, keys.size)
        val presses = mutableListOf<Int>()
        rule.setContent {
            LogicFolioTheme(ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                KeyStripRow(keys) { presses += it }
            }
        }
        val previous = mutableListOf<Rect>()
        for (key in keys) {
            val label = when (key.name) {
                "Clear" -> "Löschen"
                "Mark" -> "Alle markieren"
                else -> key.name
            }
            val button = rule.onNodeWithText(label)
            val bounds = button.reveal()
            assertTrue(previous.none { it.overlaps(bounds) }, "Overlapping key $label at $bounds")
            previous += bounds
            button.performTouchInput { click() }
        }
        assertEquals(keys.map { it.button }, presses)
    }

    @Test
    fun soloNineByNineKeepsEveryDigitReachable() = verifySoloKeys("3x3db", 11)

    @Test
    fun soloFourByFourBlocksKeepEveryLetterReachable() = verifySoloKeys("4x4db", 18)

    private fun playWithLargeText(backend: String, gameId: String? = null, checkScreen: (ComponentActivity) -> Unit) {
        val activity = rule.activity
        val game = checkNotNull(ShowcaseRegistry.byBackend(backend))
        val storage = FolioStorage(activity)
        val session = Midend.fromGameId(game.game, gameId ?: game.tutorial.frozenGameId)
        storage.flushGameNow(game.backendName, session.serialise().serialise())
        session.freeDrawState()
        val manager = shadowOf(checkNotNull(activity.getSystemService(AccessibilityManager::class.java)))
        val sound = PuzzleSoundEngine(activity)
        val haptics = PuzzleHapticsEngine(activity)
        try {
            rule.runOnUiThread { manager.setTouchExplorationEnabled(true) }
            rule.setContent {
                val config = Configuration(LocalConfiguration.current).apply { fontScale = 2f }
                CompositionLocalProvider(
                    LocalConfiguration provides config,
                    LocalDensity provides Density(LocalDensity.current.density, 2f),
                ) {
                    LogicFolioTheme(ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                        PlayScreen(game, null, false, storage, haptics, sound, onBack = {}, onOpenTutorial = {})
                    }
                }
            }
            rule.waitUntil(timeoutMillis = 5_000) { rule.onAllNodes(board).fetchSemanticsNodes().isNotEmpty() }
            checkScreen(activity)
        } finally {
            rule.runOnUiThread { manager.setTouchExplorationEnabled(false) }
            sound.release()
        }
    }

    @Test
    @Config(qualifiers = "de-w1280dp-h800dp-land-mdpi")
    fun tabletKeepsLargeTextControlsBesideTheBoundedBoard() =
        playWithLargeText("undead") {
            val viewport = rule.onNode(board).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val hint = rule.onNodeWithContentDescription("Hinweis").reveal()
            assertTrue(viewport.width in 280f..560f, "Board width outside tablet bounds: $viewport")
            assertTrue(hint.left >= viewport.right, "Controls must sit beside the board: $hint vs $viewport")
        }

    @Test
    @Config(qualifiers = "de-w640dp-h320dp-land-mdpi")
    fun shortLandscapePlayKeepsTheBoardReachableWhileScrollingTheKeys() =
        playWithLargeText("undead") { activity ->
            val viewport = rule.onNode(board).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue(viewport.height >= 120f && viewport.width >= 120f, "Collapsed board at $viewport")
            fun cell(row: Int, column: Int) = rule.onNodeWithContentDescription(
                activity.getString(R.string.board_cell, row, column, "").trimEnd(),
                substring = true,
            )
            val first = cell(1, 1)
            val last = cell(3, 3)
            first.assertIsDisplayed()
            last.assertIsDisplayed()
            for (label in listOf("Geist", "Vampir", "Zombie", "Löschen", "Alle markieren")) {
                val key = rule.onNodeWithText(label).reveal()
                assertTrue(!key.overlaps(viewport), "$label overlaps the board")
            }
            rule.onNodeWithContentDescription("Hinweis").reveal()
            assertEquals(viewport, rule.onNode(board).fetchSemanticsNode().boundsInRoot)
            first.assertIsDisplayed()
            last.assertIsDisplayed()
        }

    @Test
    @Config(qualifiers = "de-w640dp-h320dp-land-mdpi")
    fun solverErrorIsReadableInTheSidePanel() {
        val id = "6x6:" + "800000000400000000200000000100000000".repeat(9) + ",f00000000"
        playWithLargeText("flip", id) {
            val viewport = rule.onNode(board).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val hint = rule.onNodeWithContentDescription("Hinweis")
            hint.reveal()
            hint.performTouchInput { click() }
            val error = "Finding the shortest solution would take too long"
            rule.waitUntil(timeoutMillis = 5_000) { rule.onAllNodesWithText(error).fetchSemanticsNodes().isNotEmpty() }
            val node = rule.onNodeWithText(error).assertIsDisplayed().fetchSemanticsNode()
            rule.runOnIdle {
                val results = mutableListOf<TextLayoutResult>()
                checkNotNull(node.config[SemanticsActions.GetTextLayoutResult].action)(results)
                val layout = results.single()
                assertTrue(layout.lineCount > 2)
                assertTrue((0 until layout.lineCount).none(layout::isLineEllipsized))
                assertEquals(error.length, layout.getLineEnd(layout.lineCount - 1, visibleEnd = true))
                assertTrue(layout.getLineBottom(layout.lineCount - 1) <= node.boundsInRoot.height + 1f)
            }
            assertEquals(viewport, rule.onNode(board).fetchSemanticsNode().boundsInRoot)
        }
    }
}
