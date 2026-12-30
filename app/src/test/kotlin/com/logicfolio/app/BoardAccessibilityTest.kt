package com.logicfolio.app

import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.logicfolio.app.audio.PuzzleSoundEngine
import com.logicfolio.app.board.BoardCameraState
import com.logicfolio.app.board.TalkBackSpokenOverlay
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.theme.LogicFolioTheme
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.app.ui.PlayScreen
import com.logicfolio.app.ui.TutorialScreen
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
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class BoardAccessibilityTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val sound by lazy { PuzzleSoundEngine(rule.activity) }

    @After
    fun tearDown() {
        exploreByTouch(false)
        sound.release()
    }

    private fun exploreByTouch(enabled: Boolean) {
        val manager = checkNotNull(rule.activity.getSystemService(AccessibilityManager::class.java))
        rule.runOnIdle { shadowOf(manager).setTouchExplorationEnabled(enabled) }
    }

    private fun openLesson(backend: String) {
        val game = checkNotNull(ShowcaseRegistry.byBackend(backend))
        val storage = FolioStorage(rule.activity)
        val haptics = PuzzleHapticsEngine(rule.activity)
        rule.setContent {
            LogicFolioTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                TutorialScreen(
                    showcase = game,
                    isDark = false,
                    storage = storage,
                    haptics = haptics,
                    sound = sound,
                    onBack = {},
                    onStartPlaying = {},
                )
            }
        }
        rule.onNodeWithText("Got it →").performClick()
        rule.onNodeWithText("Question").assertIsDisplayed()
    }

    private fun performBoardAction(cell: String, action: String) {
        val node = rule.onNodeWithContentDescription(cell, substring = true).fetchSemanticsNode()
        val named = node.config[SemanticsActions.CustomActions].single { it.label == action }
        rule.runOnIdle { assertTrue(named.action()) }
    }

    @Test
    fun netUsesTheAppLanguageForCursorAndCellActions() {
        val item = checkNotNull(ShowcaseRegistry.byBackend("net"))
        val session = Midend.fromGameId(item.game, item.tutorial.frozenGameId)
        session.setCursorVisible(true)
        fun snapshot() = item.game.spokenBoard(session.state, session.ui, session.tileSize)
        var board by mutableStateOf(snapshot())
        var language by mutableStateOf("ru")
        val cursor = board.units.single { ", cursor" in it.text }
        val cell = board.units.first { it.row != it.column && it.actions.size == 2 }
        val buttons = mutableListOf<Int>()
        val camera = BoardCameraState()
        rule.setContent {
            LocalizedContextProvider(language) {
                TalkBackSpokenOverlay(
                    spokenBoard = board,
                    camera = camera,
                    enabled = true,
                    onSpokenAction = { _, _, button -> buttons.add(button) },
                    backendName = item.backendName,
                    keyRequest = item.game.requestKeys(session.params, false),
                    onKeyInput = { button ->
                        buttons.add(button)
                        session.processKey(0, 0, button, session.tileSize)
                        board = snapshot()
                    },
                    onTap = { _, _, _ -> },
                    onBeginStroke = { _, _, _, _ -> },
                    onCommitStroke = { _, _ -> },
                )
            }
        }
        val controls = rule.onNodeWithContentDescription("Управление полем").fetchSemanticsNode().config
        assertEquals(
            listOf("Против часовой стрелки", "Заблокировать", "По часовой стрелке", "Перевернуть"),
            controls[SemanticsActions.CustomActions].takeLast(4).map { it.label },
        )
        assertEquals(
            "Строка ${cursor.row}, столбец ${cursor.column}, ${cursor.text}",
            controls[SemanticsProperties.StateDescription],
        )
        val label = "Строка ${cell.row}, столбец ${cell.column}, ${cell.text}"
        performBoardAction("Управление полем", "Заблокировать")
        val locked = board.units.single { ", cursor" in it.text }
        assertEquals("Unlock", locked.actions.single().label)
        fun commands(name: String) = rule.onNodeWithContentDescription(name)
            .fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label }
        val directions = listOf("Вверх", "Вниз", "Влево", "Вправо")
        assertEquals(directions + "Разблокировать", commands("Управление полем"))
        performBoardAction("Управление полем", "Вправо")
        assertTrue("Заблокировать" in commands("Управление полем"))
        performBoardAction("Управление полем", "Влево")
        assertEquals(directions + "Разблокировать", commands("Управление полем"))
        rule.runOnIdle { language = "en" }
        assertEquals("Unlock", commands("Board controls").last())
        rule.runOnIdle { language = "ru" }
        performBoardAction("Управление полем", "Разблокировать")
        assertEquals(cursor, board.units.single { ", cursor" in it.text })
        assertEquals(controls[SemanticsActions.CustomActions].map { it.label }, commands("Управление полем"))
        performBoardAction(label, "Повернуть")
        performBoardAction(label, "Заблокировать")
        assertEquals(
            listOf(
                'S'.code, Buttons.CURSOR_RIGHT, Buttons.CURSOR_LEFT, 'S'.code,
                Buttons.LEFT_BUTTON, Buttons.RIGHT_BUTTON,
            ),
            buttons,
        )
    }

    @Test
    fun boardTracksTouchExplorationWhileOpen() {
        exploreByTouch(false)
        openLesson("mines")
        val cell = rule.onNodeWithContentDescription("Row 3, column 3, unopened")
        cell.assertDoesNotExist()
        exploreByTouch(true)
        cell.assertIsDisplayed()
        exploreByTouch(false)
        cell.assertDoesNotExist()
    }

    @Test
    fun aDoubleTapAndTheNumberSwitchApplyToTheSameTower() {
        exploreByTouch(true)
        openLesson("towers")
        rule.onNodeWithText("Pencil").performClick()
        rule.onNodeWithContentDescription("Row 1, column 1, empty").performClick()
        val selected = rule.onNodeWithContentDescription("Row 1, column 1, empty, cursor")
        val actions = selected.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertTrue(actions.any { it.label == "Ink" })
        rule.onNodeWithText("Number").performClick()
        rule.onNodeWithText("4").performClick()
        rule.onNodeWithText("Complete the skyline").assertIsDisplayed()
        rule.onNodeWithContentDescription("Row 1, column 1, 4").assertIsDisplayed()
    }

    @Test
    fun namedActionsKeepTheirMeaningInFlagMode() {
        exploreByTouch(true)
        openLesson("mines")
        rule.onNodeWithText("Flag").performClick()
        performBoardAction("Row 3, column 3, unopened", "Mark")
        rule.onNodeWithContentDescription("Row 3, column 3, marked").assertIsDisplayed()
        rule.onNodeWithText("Got it →").performClick()
        rule.onNodeWithText("Flag").performClick()
        performBoardAction("Row 3, column 4, unopened", "Uncover")
        rule.onNodeWithContentDescription("Row 3, column 4, 1 mines nearby").assertIsDisplayed()
    }

    @Test
    fun resumedPlayHandlesMarkAndUnmarkInBothModes() {
        exploreByTouch(true)
        val game = checkNotNull(ShowcaseRegistry.byBackend("mines"))
        val session = Midend.fromGameId(game.game, game.tutorial.frozenGameId)
        val storage = FolioStorage(rule.activity)
        storage.flushGameNow(game.backendName, session.serialise().serialise())
        val haptics = PuzzleHapticsEngine(rule.activity)
        rule.setContent {
            LogicFolioTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                PlayScreen(
                    showcase = game,
                    startDailyDate = null,
                    isDark = false,
                    storage = storage,
                    haptics = haptics,
                    sound = sound,
                    onBack = {},
                    onOpenTutorial = {},
                )
            }
        }
        val covered = "Row 3, column 3, unopened"
        val marked = "Row 3, column 3, marked"
        rule.waitUntil(timeoutMillis = 5_000) {
            rule.onAllNodesWithContentDescription(covered).fetchSemanticsNodes().isNotEmpty()
        }
        for (mode in listOf("Flag", "Reveal")) {
            rule.onNodeWithText(mode).performClick()
            performBoardAction(covered, "Mark")
            performBoardAction(marked, "Unmark")
            rule.onNodeWithContentDescription(covered).assertIsDisplayed()
        }
    }

    @Test
    fun dragCanBeCancelledAndCompletedFromTwoIslandActions() {
        exploreByTouch(true)
        openLesson("bridges")
        val first = "Row 1, column 2, island 1"
        val second = "Row 1, column 4, island 2"
        performBoardAction(first, "Start drag")
        performBoardAction(second, "Cancel drag")
        rule.onNodeWithText("Question").assertIsDisplayed()
        performBoardAction(first, "Start drag")
        performBoardAction(second, "Drop here")
        rule.onNodeWithText("Your Turn").assertIsDisplayed()
        rule.onNodeWithContentDescription("$first, 1 bridge", substring = true).assertIsDisplayed()
    }

    @Test
    fun cellActionCanReachTheSharedEdge() {
        exploreByTouch(true)
        openLesson("galaxies")
        performBoardAction("Row 1, column 1,", "Tap right edge")
        rule.onNodeWithText("Your Turn").assertIsDisplayed()
        rule.onNode(
            hasContentDescription("Row 1, column 1,", substring = true) and
                hasContentDescription("wall right", substring = true),
        ).assertIsDisplayed()
    }

    @Test
    fun cursorCanBuildABridgeWithoutATouchGesture() {
        exploreByTouch(true)
        openLesson("bridges")
        performBoardAction("Board controls", "Select")
        rule.onNodeWithContentDescription("cursor", substring = true).assertIsDisplayed()
        performBoardAction("Board controls", "Select")
        performBoardAction("Board controls", "Move right")
        rule.onNodeWithText("Your Turn").assertIsDisplayed()
    }

    @Test
    fun completedBoardIsReadableButOffersNoMoreMoves() {
        exploreByTouch(true)
        openLesson("pegs")
        performBoardAction("Row 3, column 2, peg", "Start drag")
        performBoardAction("Row 3, column 4, hole", "Drop here")
        rule.onNodeWithText("Ready to Play!").assertIsDisplayed()
        val target = rule.onNodeWithContentDescription("Row 3, column 4, peg").fetchSemanticsNode()
        assertFalse(SemanticsActions.CustomActions in target.config)
        assertFalse(SemanticsActions.OnClick in target.config)
        rule.onNodeWithContentDescription("Board controls").assertDoesNotExist()
    }
}
