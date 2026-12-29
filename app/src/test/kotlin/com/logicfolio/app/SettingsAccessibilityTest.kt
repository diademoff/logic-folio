package com.logicfolio.app

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.storage.UserSettings
import com.logicfolio.app.theme.FolioFeedback
import com.logicfolio.app.theme.LogicFolioTheme
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.app.ui.FolioGlyph
import com.logicfolio.app.ui.QuietGlyphButton
import com.logicfolio.app.ui.SettingsBottomSheet
import com.logicfolio.app.ui.TactileKey3D
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class SettingsAccessibilityTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun openSettings() {
        var settings by mutableStateOf(UserSettings())
        rule.setContent {
            LogicFolioTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                SettingsBottomSheet(settings, onUpdate = { settings = it(settings) }, onDismiss = {})
            }
        }
    }

    @Test
    fun labelsExposeAndToggleTheirOwnSwitchState() {
        openSettings()
        val haptics = rule.onNodeWithText("Tactile Haptics")
        haptics.assertIsOn().performClick()
        haptics.assertIsOff()
        rule.onNodeWithText("Tactile Sound").assertIsOn()
        rule.onNodeWithText("Reduced Motion").assertIsOff()
    }

    @Test
    fun onlyTheCurrentLanguageIsSelected() {
        openSettings()
        val system = rule.onNodeWithText("System")
        val english = rule.onNodeWithText("English")
        system.assertIsSelected()
        english.assertIsNotSelected().performClick()
        english.assertIsSelected()
        system.assertIsNotSelected()
    }

    @Test
    fun existingControlsRespectChangesToHaptics() {
        val haptics = PuzzleHapticsEngine(rule.activity)
        var enabled by mutableStateOf(true)
        var ticks = 0
        val feedbackView = object : View(rule.activity) {
            override fun performHapticFeedback(feedbackConstant: Int): Boolean {
                ticks++
                return true
            }
        }
        rule.setContent {
            LogicFolioTheme(
                themeMode = ThemeMode.LIGHT,
                dynamicColor = false,
                reducedMotion = true,
                feedback = FolioFeedback(haptics, null, enabled, false),
            ) {
                CompositionLocalProvider(LocalView provides feedbackView) {
                    Column {
                        QuietGlyphButton(FolioGlyph.SETTINGS, "Settings", onClick = {})
                        TactileKey3D(onClick = {}) { Text("Play") }
                    }
                }
            }
        }
        fun pressBoth() {
            rule.onNodeWithContentDescription("Settings").performTouchInput { click() }
            rule.onNodeWithText("Play").performTouchInput { click() }
            rule.waitForIdle()
        }
        pressBoth()
        assertEquals(2, ticks)
        rule.runOnIdle { enabled = false }
        pressBoth()
        assertEquals(2, ticks)
        rule.runOnIdle { enabled = true }
        pressBoth()
        assertEquals(4, ticks)
    }
}
