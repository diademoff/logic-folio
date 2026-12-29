package com.logicfolio.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import com.logicfolio.app.board.boardActionLabelResource
import com.logicfolio.app.board.spokenLabel
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.theme.LogicFolioTheme
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.app.ui.GalleryScreen
import com.logicfolio.app.ui.KeyStripRow
import com.logicfolio.app.ui.keyLabelResource
import com.logicfolio.showcase.ShowcaseRegistry
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import name.boyle.chris.sgtpuzzles.engine.Midend
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-w390dp-h844dp-xxhdpi")
class TutorialLanguageTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun switchingToAndFromSystemKeepsSettingsAndTheGalleryFilter() {
        val storage = FolioStorage(rule.activity)
        storage.updateSettings { it.copy(localeTag = "", reducedMotion = true) }
        rule.setContent {
            LocalizedContextProvider(storage.settings.localeTag) {
                LogicFolioTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                    GalleryScreen(storage, onOpenGame = { _, _ -> }, onOpenTutorial = {})
                }
            }
        }
        rule.onNodeWithText("Numbers").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Settings").performClick()
        rule.onNodeWithText("Français").performScrollTo().performClick()
        rule.runOnIdle { assertEquals("fr", storage.settings.localeTag) }
        rule.onNodeWithText("Nombres").assertExists()
        rule.onNodeWithText("Français").assertExists()
        rule.onNodeWithText("Language").assertDoesNotExist()
        val french = rule.onNodeWithText("Langue").assertExists()
        if (!french.isDisplayed()) french.performScrollTo()
        french.assertIsDisplayed()
        rule.onNodeWithText("Système").performScrollTo().performClick()
        rule.runOnIdle { assertEquals("", storage.settings.localeTag) }
        val system = rule.onNodeWithText("Language").assertExists()
        if (!system.isDisplayed()) system.performScrollTo()
        system.assertIsDisplayed()
        rule.onNodeWithText("Solo").assertExists()
        rule.onNodeWithText("Mines").assertDoesNotExist()
    }

    @Test
    fun allWordKeysHaveLocalizedLabels() {
        for (item in ShowcaseRegistry.all) {
            val game = item.game
            for (fullCursor in listOf(false, true)) {
                for (key in game.requestKeys(game.defaultParams(), fullCursor).labels) {
                    if (key.name.length <= 1) continue
                    val id = if (key.needsArrows) boardActionLabelResource(key.name) else keyLabelResource(key.name)
                    assertNotNull(id, "${item.backendName}: ${key.name}")
                }
            }
        }
    }

    @Test
    fun allLessonBoardsHaveLocalizedActionsAndOnlyGridCellsGetCoordinates() {
        val resources = rule.activity.resources
        for (item in ShowcaseRegistry.all) {
            val session = Midend.fromGameId(item.game, item.tutorial.frozenGameId)
            val board = item.game.spokenBoard(session.state, session.ui, session.tileSize)
            for (unit in board.units) {
                if (unit.row <= 0 || unit.column <= 0) {
                    assertEquals(unit.text, unit.spokenLabel(resources), item.backendName)
                }
                for (action in unit.actions) {
                    val id = boardActionLabelResource(action.label, item.backendName)
                    assertNotNull(id, "${item.backendName}: ${action.label}")
                }
            }
        }
    }

    @Test
    fun switchingLanguagesKeepsThePromptAndKeyInSync() {
        val game = requireNotNull(ShowcaseRegistry.byBackend("undead")).game
        val keys = game.requestKeys(game.defaultParams(), false).labels.filterNot { it.needsArrows }
        var language by mutableStateOf("")
        var direction: LayoutDirection? = null
        var button = 0
        rule.setContent {
            LocalizedContextProvider(language) {
                LogicFolioTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                    val layout = LocalLayoutDirection.current
                    SideEffect { direction = layout }
                    Column {
                        Text(stringResource(R.string.tut_undead_s1_body))
                        KeyStripRow(keys) { button = it }
                    }
                }
            }
        }
        for ((tag, label) in listOf(
            "ru" to "Вампир", "de" to "Vampir", "es" to "Vampiro", "fr" to "Vampire",
            "ar" to "مصاص دماء", "zh-Hans" to "吸血鬼", "pt-BR" to "Vampiro", "en" to "Vampire", "" to "Vampire",
        )) {
            rule.runOnIdle {
                language = tag
                button = 0
            }
            rule.onNodeWithText(label).assertIsDisplayed().performClick()
            assertEquals(2, rule.onAllNodesWithText(label, substring = true).fetchSemanticsNodes().size, tag)
            rule.runOnIdle {
                assertEquals(if (tag == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr, direction, tag)
                assertEquals('V'.code, button, tag)
            }
        }
    }
}
