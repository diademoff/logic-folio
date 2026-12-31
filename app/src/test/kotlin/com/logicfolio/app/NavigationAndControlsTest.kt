package com.logicfolio.app

import android.content.ComponentName
import android.content.pm.ActivityInfo
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.logicfolio.app.audio.PuzzleSoundEngine
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.theme.LogicFolioTheme
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.app.ui.GalleryScreen
import com.logicfolio.app.ui.MorphPanel
import com.logicfolio.app.ui.PlayBottomBar
import com.logicfolio.app.ui.PlayTopBar
import com.logicfolio.app.ui.PresetPickerSheet
import com.logicfolio.app.ui.TerminalBanner
import com.logicfolio.app.ui.TutorialScreen
import com.logicfolio.app.ui.buildPlayMenuSections
import com.logicfolio.showcase.ShowcaseRegistry
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.Preset
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Exhaustive button & navigation audit across Gallery, Settings, Play chrome,
 * Preset Picker, Terminal Banner, and Socratic Tutorial screens.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class NavigationAndControlsTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun appearanceChangesDoNotRecreateTheActivityInTheMiddleOfATurn() {
        val context = rule.activity
        val component = ComponentName(context, MainActivity::class.java)
        val changes = context.packageManager.getActivityInfo(component, 0).configChanges
        val required = ActivityInfo.CONFIG_UI_MODE or ActivityInfo.CONFIG_FONT_SCALE or ActivityInfo.CONFIG_ORIENTATION
        assertEquals(required, changes and required)
    }

    @Test
    fun galleryCategoriesDailyCardsAndSettingsControlsAllWork() {
        val storage = FolioStorage(rule.activity)
        storage.updateSettings { it.copy(themeMode = ThemeMode.LIGHT, hapticsEnabled = true, soundEnabled = true) }
        storage.recordSolved("mines", 78, null)
        storage.markTutorialCompleted("mines")

        val openedGames = mutableListOf<Pair<String, Boolean>>()
        val openedTutorials = mutableListOf<String>()

        rule.setContent {
            LogicFolioTheme(themeMode = storage.settings.themeMode, dynamicColor = false, reducedMotion = true) {
                GalleryScreen(
                    storage = storage,
                    onOpenGame = { g, daily -> openedGames += g.backendName to daily },
                    onOpenTutorial = { g -> openedTutorials += g.backendName },
                )
            }
        }

        // 1. Category filter: Numbers shows Solo and hides Mines; All restores both
        rule.onNodeWithText("Numbers").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Solo").assertIsDisplayed()
        assertEquals(0, rule.onAllNodesWithText("Mines").fetchSemanticsNodes().size)

        rule.onNodeWithText("All").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Mines").assertIsDisplayed()

        // 2. Played card (Mines, has record "1:18") launches Play directly
        rule.onNodeWithText("1:18").performClick()
        rule.waitForIdle()
        assertEquals(listOf("mines" to false), openedGames)
        assertEquals(0, openedTutorials.size)

        // 3. TalkBack can open the tutorial independently of the card's main action.
        val learn = rule.onNodeWithContentDescription("Play · Loopy").fetchSemanticsNode()
            .config[SemanticsActions.CustomActions].single()
        rule.runOnIdle { assertTrue(learn.action()) }
        rule.waitForIdle()
        assertEquals(1, openedTutorials.size)
        assertEquals(1, openedGames.size)

        rule.onNodeWithText("Loopy").performClick()
        rule.waitForIdle()
        assertEquals("loopy" to false, openedGames.last())
        assertEquals(1, openedTutorials.size)

        // 4. Daily Challenge Play button launches with daily=true
        rule.onNodeWithText("Play").performClick()
        rule.waitForIdle()
        assertTrue(openedGames.last().second)

        // 5. Settings button opens sheet -> ThemeDetentSlider changes theme cleanly
        rule.onNodeWithContentDescription("Settings").performClick()
        rule.mainClock.advanceTimeBy(350L)
        rule.waitForIdle()
        rule.onNodeWithText("Dark").performClick()
        rule.waitForIdle()
        assertEquals(ThemeMode.DARK, storage.settings.themeMode)
        rule.onNodeWithText("Auto").performClick()
        rule.waitForIdle()
        assertEquals(ThemeMode.SYSTEM, storage.settings.themeMode)

        // 6. Language selector switches localeTag cleanly and resets back to System
        rule.onNodeWithText("Français").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals("fr", storage.settings.localeTag)
        rule.onNodeWithText("System").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals("", storage.settings.localeTag)
    }

    @Test
    fun playTopBarMenuBottomBarAndTerminalBannerAllWireCorrectly() {
        var menuOpen by mutableStateOf(false)
        var menuAnchor by mutableStateOf(Rect.Zero)
        var terminal by mutableStateOf(false)
        var won by mutableStateOf(true)
        var secondaryMode by mutableStateOf(false)
        val events = mutableListOf<String>()

        rule.setContent {
            LogicFolioTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                Box(Modifier.fillMaxSize()) {
                    Column {
                        PlayTopBar(
                            title = "Mines",
                            presetLabel = "9x9 · 10 mines",
                            elapsedSeconds = 65,
                            onBack = { events += "back" },
                            onPresetClick = { events += "preset_chip" },
                            onOpenTutorial = { events += "tutorial" },
                            onToggleMenu = { menuOpen = !menuOpen },
                            onMenuAnchorChanged = { menuAnchor = it },
                        )
                        TerminalBanner(
                            won = won,
                            elapsedSeconds = 65,
                            onNewGame = { events += "banner_new" },
                            onUndo = { events += "banner_undo" },
                        )
                        PlayBottomBar(
                            canUndo = true,
                            canRedo = false,
                            secondaryMode = secondaryMode,
                            primaryLabel = "Reveal",
                            secondaryLabel = "Flag",
                            onUndo = { events += "undo" },
                            onRedo = { events += "redo" },
                            onToggleMode = { secondaryMode = it; events += "mode_$it" },
                            onHint = { events += "hint" },
                            isTerminalState = terminal,
                        )
                    }
                    MorphPanel(
                        visible = menuOpen,
                        anchor = menuAnchor,
                        sections = buildPlayMenuSections(
                            canConfigure = true,
                            canRestart = true,
                            canSolve = true,
                            onNewGame = { events += "menu_new" },
                            onRestart = { events += "menu_restart" },
                            onOpenPresets = { events += "menu_presets" },
                            onOpenCustom = { events += "menu_custom" },
                            onOpenShare = { events += "menu_share" },
                            onOpenTutorial = { events += "tutorial" },
                            onOpenSolve = { events += "menu_solve" },
                        ),
                        onDismiss = { menuOpen = false },
                    )
                }
            }
        }

        // Top bar buttons & formatted preset chip
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("9×9 · 10 mines ▾").performClick()
        rule.onNodeWithContentDescription("Interactive tutorial").performClick()

        // Overflow menu items
        val menuLabels = listOf(
            "New puzzle", "Restart board", "Presets & size",
            "Custom rules…", "Share or import…", "Show solution",
        )
        for (label in menuLabels) {
            rule.onNodeWithContentDescription("Puzzle menu").performClick()
            rule.waitForIdle()
            val count = events.size
            rule.onNodeWithText(label).performClick()
            if (label in listOf("New puzzle", "Restart board", "Show solution")) {
                rule.onNodeWithTag("morphPanel").assertIsDisplayed()
                rule.onNodeWithText("Cancel").performScrollTo().performClick()
                rule.waitForIdle()
                assertEquals(count, events.size)
                rule.onNodeWithText(label).performScrollTo().performClick()
                rule.onNodeWithTag("confirmCommand").performScrollTo().performClick()
            }
            rule.waitForIdle()
            assertEquals(count + 1, events.size)
        }

        // Active bottom bar
        rule.onNodeWithContentDescription("Undo").performClick()
        rule.onNodeWithContentDescription("Redo").performClick() // disabled -> no-op
        rule.onNodeWithText("Flag").performClick()
        rule.onNodeWithContentDescription("Hint").performClick()
        assertTrue(secondaryMode)

        // Victory & Defeat banner CTAs
        rule.onNodeWithText("New Puzzle").performClick()
        won = false
        rule.waitForIdle()
        rule.onNodeWithText("Undo").performClick()

        // Terminal state locks ModePill and Hint
        terminal = true
        rule.waitForIdle()
        val countBefore = events.size
        rule.onNodeWithText("Reveal").performClick()
        rule.onNodeWithContentDescription("Hint").performClick()
        assertEquals(countBefore, events.size, "ModePill and Hint must be inert after terminal state")

        assertEquals(
            listOf(
                "back", "preset_chip", "tutorial",
                "menu_new", "menu_restart", "menu_presets",
                "menu_custom", "menu_share", "menu_solve",
                "undo", "mode_true", "hint",
                "banner_new", "banner_undo",
            ),
            events,
        )
    }

    @Test
    fun presetPickerAndTutorialFlowControlsWork() {
        val presets = listOf(
            Preset("6x6 Easy", "6x6n5"),
            Preset("9x9 Medium", "9x9n10"),
        )
        var picked: String? = null
        var dismissed = false
        rule.setContent {
            LogicFolioTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                PresetPickerSheet(
                    presets = presets,
                    activeParams = "6x6n5",
                    onSelect = { picked = it.params },
                    onDismiss = { dismissed = true },
                )
            }
        }
        rule.mainClock.advanceTimeBy(350L)
        rule.waitForIdle()
        rule.onNodeWithText("9x9 Medium").performClick()
        rule.waitForIdle()
        assertEquals("9x9n10", picked)
        assertTrue(dismissed)
    }

    @Test
    fun tutorialExplainTransitionsCleanlyToAskAndSkipWorks() {
        val storage = FolioStorage(rule.activity)
        val haptics = PuzzleHapticsEngine(rule.activity)
        val sound = PuzzleSoundEngine(rule.activity)
        val mines = ShowcaseRegistry.all.first { it.backendName == "mines" }
        var backed = false
        var skipped = false

        rule.setContent {
            LogicFolioTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                TutorialScreen(
                    showcase = mines,
                    isDark = false,
                    storage = storage,
                    haptics = haptics,
                    sound = sound,
                    onBack = { backed = true },
                    onStartPlaying = { skipped = true },
                )
            }
        }

        // During EXPLAIN, Got it -> transitions to ASK
        rule.onNodeWithText("Got it →").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Question").assertIsDisplayed()

        // Back & Skip both work
        assertFalse(backed)
        rule.onNodeWithContentDescription("Back").performClick()
        assertTrue(backed)

        rule.onNodeWithText("Skip").performClick()
        assertTrue(skipped)
        sound.release()
    }
}
