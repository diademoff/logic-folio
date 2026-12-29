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
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.logicfolio.app.audio.PuzzleSoundEngine
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.theme.LogicFolioTheme
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.app.ui.PlayScreen
import com.logicfolio.showcase.ShowcaseRegistry
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.Midend
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-port-mdpi")
class PlayChromeLayoutTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val sound by lazy { PuzzleSoundEngine(rule.activity) }
    private val manager by lazy { shadowOf(checkNotNull(rule.activity.getSystemService(AccessibilityManager::class.java))) }
    private val board = SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionInfo)

    @After
    fun release() {
        rule.runOnUiThread { manager.setTouchExplorationEnabled(false) }
        sound.release()
    }

    private fun Midend.tap(row: Int, column: Int) {
        val cell = game.spokenBoard(state, ui, tileSize).units.single { it.row == row && it.column == column }
        val x = cell.left + cell.width / 2
        val y = cell.top + cell.height / 2
        processKey(x, y, Buttons.LEFT_BUTTON, tileSize)
        processKey(x, y, Buttons.LEFT_RELEASE, tileSize)
    }

    private fun show(
        backend: String = "tents",
        locale: String = "ru",
        scale: Float = 2f,
        gameId: String? = null,
        prepare: Midend.() -> Unit = {},
    ) {
        val item = checkNotNull(ShowcaseRegistry.byBackend(backend))
        val session = Midend.fromGameId(item.game, gameId ?: item.tutorial.frozenGameId)
        val storage = FolioStorage(rule.activity)
        try {
            session.prepare()
            storage.flushGameNow(backend, session.serialise().serialise(), elapsedSeconds = 78)
        } finally {
            session.freeDrawState()
        }
        val haptics = PuzzleHapticsEngine(rule.activity)
        rule.runOnUiThread { manager.setTouchExplorationEnabled(true) }
        rule.setContent {
            val config = Configuration(LocalConfiguration.current).apply { fontScale = scale }
            CompositionLocalProvider(
                LocalConfiguration provides config,
                LocalDensity provides Density(LocalDensity.current.density, scale),
            ) {
                LocalizedContextProvider(locale) {
                    LogicFolioTheme(ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                        PlayScreen(item, null, false, storage, haptics, sound, onBack = {}, onOpenTutorial = {})
                    }
                }
            }
        }
        rule.waitUntil(timeoutMillis = 5_000) { rule.onAllNodes(board).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
    }

    private fun assertFullLine(text: String) {
        val node = rule.onNodeWithText(text, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode()
        rule.runOnIdle {
            val results = mutableListOf<TextLayoutResult>()
            checkNotNull(node.config[SemanticsActions.GetTextLayoutResult].action)(results)
            val result = results.single()
            assertEquals(1, result.lineCount, text)
            assertFalse(result.isLineEllipsized(0) || result.multiParagraph.didExceedMaxLines, text)
            assertEquals(text.length, result.getLineEnd(0, visibleEnd = true), text)
            // The cached paragraph can be wider than a short label. Measure the rendered line.
            val width = result.getLineRight(0) - result.getLineLeft(0)
            val height = result.getLineBottom(0)
            val bounds = node.boundsInRoot
            assertTrue(width <= bounds.width + 1f, "$text needs $width px in ${bounds.width} px")
            assertTrue(height <= bounds.height + 1f, "$text needs $height px in ${bounds.height} px")
        }
    }

    @Test
    fun floodLossOffersUndoWithoutAMineWarning() {
        // The middle color must be chosen first to finish in two moves.
        show(backend = "flood", locale = "en", gameId = "3x3:011111112,2") {
            tap(3, 3)
            tap(1, 2)
            assertEquals(-1, status())
        }
        rule.onNodeWithText("Game over").assertIsDisplayed()
        rule.onNodeWithText("Mine Triggered").assertDoesNotExist()
        rule.onNodeWithText("Undo").performClick()
        rule.onNodeWithText("Game over").assertDoesNotExist()
    }

    @Test
    fun aTriggeredMineKeepsItsSpecificWarning() {
        show(backend = "mines", locale = "en", gameId = "4x4:u8000") { tap(1, 1) }
        rule.onNodeWithText("Mine Triggered").assertIsDisplayed()
        rule.onNodeWithText("Undo").assertIsDisplayed().assertHasClickAction()
    }

    @Test
    fun noLegalOpeningMoveOffersANewPuzzle() {
        show(backend = "samegame", locale = "en", gameId = "2x2c2s2:1,2,2,1")
        rule.onNodeWithText("Game over").assertIsDisplayed()
        rule.onNodeWithText("New Puzzle").assertIsDisplayed().assertHasClickAction()
        rule.onNodeWithText("Undo").assertDoesNotExist()
    }

    @Test
    fun standardModeLabelsStayBesideTheHistoryButtons() {
        show(locale = "en", scale = 1f)
        val undo = rule.onNodeWithContentDescription("Undo").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val mode = rule.onNodeWithText("Tent").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(undo.center.y, mode.center.y, 1f)
    }

    @Test
    fun largeFlipPresetLeavesRoomForTheTimer() {
        show(backend = "flip")
        assertFullLine("Переворот")
        assertFullLine("3×3 Crosses ▾")
        assertFullLine("1:18")
    }

    @Test
    fun largeRectangleTitleFitsOnOneLine() {
        show(backend = "rect")
        assertFullLine("Прямоугольники")
        assertFullLine("1:18")
    }

    @Test
    fun largeModeLabelsStayReadable() {
        show()
        assertFullLine("Палатка")
        assertFullLine("Трава")
    }

    @Test
    fun largeVictoryMessageAndActionFitBelowTheBoard() {
        show {
            tap(1, 1)
            tap(2, 3)
            tap(4, 4)
            assertEquals(1, status())
        }
        val viewport = rule.onNode(board).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val title = rule.onNodeWithText("Задача решена!").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(viewport.bottom <= title.top, "Board $viewport overlaps the title $title")
        assertFullLine("Задача решена!")
        assertFullLine("Новая задача")
    }
}
