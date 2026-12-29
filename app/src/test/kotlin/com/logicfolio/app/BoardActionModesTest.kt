package com.logicfolio.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.logicfolio.app.audio.PuzzleSoundEngine
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.theme.LogicFolioTheme
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.app.ui.PlayScreen
import com.logicfolio.app.ui.TutorialScreen
import com.logicfolio.showcase.ShowcaseRegistry
import name.boyle.chris.sgtpuzzles.engine.Midend
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class BoardActionModesTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()
    private val sound by lazy { PuzzleSoundEngine(rule.activity) }
    private val mode = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    @After
    fun releaseSound() {
        sound.release()
    }

    @Test
    fun tutorialsOfferAModeSwitchOnlyForDistinctActions() {
        val storage = FolioStorage(rule.activity)
        val haptics = PuzzleHapticsEngine(rule.activity)
        var backend by mutableStateOf("pegs")
        rule.setContent {
            val game = checkNotNull(ShowcaseRegistry.byBackend(backend))
            LogicFolioTheme(ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                TutorialScreen(game, false, storage, haptics, sound, onBack = {}, onStartPlaying = {})
            }
        }
        val gotIt = rule.activity.getString(R.string.tut_btn_got_it)
        for (name in listOf("pegs", "flip", "cube", "inertia", "fifteen", "flood", "untangle", "filling")) {
            rule.runOnIdle { backend = name }
            rule.onNodeWithText(gotIt).performClick()
            rule.onAllNodes(mode).assertCountEquals(0)
        }
        rule.runOnIdle { backend = "mines" }
        rule.onNodeWithText(gotIt).performClick()
        rule.onAllNodes(mode).assertCountEquals(2)
        rule.onNodeWithText("Flag").performClick().assertIsSelected()
    }

    @Test
    fun pegsKeepsHistoryAndHintControlsWithoutAnInertMarkMode() {
        val game = checkNotNull(ShowcaseRegistry.byBackend("pegs"))
        val session = Midend.fromGameId(game.game, game.tutorial.frozenGameId)
        val storage = FolioStorage(rule.activity)
        storage.flushGameNow(game.backendName, session.serialise().serialise())
        val haptics = PuzzleHapticsEngine(rule.activity)
        rule.setContent {
            LogicFolioTheme(ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                PlayScreen(game, null, false, storage, haptics, sound, onBack = {}, onOpenTutorial = {})
            }
        }
        for (label in listOf(R.string.cd_undo, R.string.cd_redo, R.string.cd_hint)) {
            rule.onNodeWithContentDescription(rule.activity.getString(label)).assertIsDisplayed()
        }
        rule.onAllNodes(mode).assertCountEquals(0)
    }
}
