package com.logicfolio.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.theme.LogicFolioTheme
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.app.ui.GalleryScreen
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class GalleryAccessibilityTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<String>()

    @Before
    fun showGallery() {
        val storage = FolioStorage(rule.activity)
        rule.setContent {
            LogicFolioTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                GalleryScreen(
                    storage = storage,
                    onOpenGame = { game, daily -> events += "play-${game.backendName}-$daily" },
                    onOpenTutorial = { game -> events += "tutorial-${game.backendName}" },
                )
            }
        }
    }

    @Test
    fun theDailyCardAndItsPlayLabelExposeOneAction() {
        val title = rule.onNodeWithText("Daily Challenge", substring = true)
        val play = rule.onNodeWithText("Play")
        assertEquals(title.fetchSemanticsNode().id, play.fetchSemanticsNode().id)
        play.performClick()
        assertEquals(1, events.size)
        assertEquals("true", events.single().substringAfterLast('-'))
    }

    @Test
    fun categorySelectionMovesWithTheFilter() {
        val all = rule.onNodeWithText("All")
        val numbers = rule.onNodeWithText("Numbers")
        all.assertIsSelected()
        numbers.assertIsNotSelected().performClick()
        numbers.assertIsSelected()
        all.assertIsNotSelected()
    }

    @Test
    fun eachGameHasOnePlayTargetAndAccessibleSecondaryActions() {
        for (name in listOf("Mines", "Loopy")) {
            rule.onNodeWithContentDescription("Interactive tutorial · $name").assertDoesNotExist()
            val card = rule.onNodeWithContentDescription("Play · $name")
            val config = card.fetchSemanticsNode().config
            assertTrue(config.contains(SemanticsActions.OnLongClick))
            rule.openGalleryLesson(name)
            card.performClick()
        }
        assertEquals(listOf("tutorial-mines", "play-mines-false", "tutorial-loopy", "play-loopy-false"), events)
    }
}

internal fun ComposeTestRule.openGalleryLesson(name: String) {
    val card = onNodeWithContentDescription("Play · $name").fetchSemanticsNode()
    val tutorial = card.config[SemanticsActions.CustomActions].single()
    assertEquals("Interactive tutorial · $name", tutorial.label)
    runOnIdle { assertTrue(tutorial.action()) }
}
