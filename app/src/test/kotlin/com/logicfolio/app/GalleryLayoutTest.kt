package com.logicfolio.app

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.theme.LogicFolioTheme
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.app.ui.GalleryScreen
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-port-mdpi")
class GalleryLayoutTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val opened = mutableListOf<String>()

    private fun show(locale: String = "en", scale: Float = 1f, withScore: Boolean = false) {
        val storage = FolioStorage(rule.activity)
        if (withScore) storage.recordSolved("solo", 75, null)
        rule.setContent {
            val config = Configuration(LocalConfiguration.current).apply { fontScale = scale }
            CompositionLocalProvider(
                LocalConfiguration provides config,
                LocalDensity provides Density(LocalDensity.current.density, scale),
            ) {
                LocalizedContextProvider(locale) {
                    LogicFolioTheme(ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                        GalleryScreen(
                            storage,
                            onOpenGame = { game, daily -> opened += if (daily) "daily" else game.backendName },
                            onOpenTutorial = { opened += "tutorial" },
                        )
                    }
                }
            }
        }
    }

    private fun card(game: String, verb: String = "Play"): Rect =
        rule.onNodeWithContentDescription("$verb · $game").assertIsDisplayed().fetchSemanticsNode().boundsInRoot

    private fun assertRow(width: Int, vararg titles: String) {
        val cards = titles.map { card(it) }
        assertEquals(16f, cards.first().left, 1f)
        assertEquals(width - 16f, cards.last().right, 1f)
        cards.zipWithNext { left, right ->
            assertEquals(12f, right.left - left.right, 1f)
            assertEquals(left.top, right.top, 1f)
            assertEquals(left.bottom, right.bottom, 1f)
            assertEquals(left.width, right.width, 1f)
        }
    }

    private fun assertVisibleTextFits() {
        val nodes = rule.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
            useUnmergedTree = true,
        ).fetchSemanticsNodes().filterNot { it.boundsInRoot.isEmpty }
        assertTrue(nodes.isNotEmpty())
        rule.runOnIdle {
            for (node in nodes) {
                val layouts = mutableListOf<TextLayoutResult>()
                checkNotNull(node.config[SemanticsActions.GetTextLayoutResult].action)(layouts)
                for (layout in layouts) {
                    val text = layout.layoutInput.text.text
                    assertFalse(layout.multiParagraph.didExceedMaxLines, text)
                    for (line in 0 until layout.lineCount) {
                        assertFalse(layout.isLineEllipsized(line), text)
                        val width = layout.getLineRight(line) - layout.getLineLeft(line)
                        assertTrue(width <= layout.size.width + 1f, "$text needs $width px in ${layout.size.width} px")
                        assertTrue(layout.getLineBottom(line) <= layout.size.height + 1f, text)
                    }
                }
            }
        }
    }

    @Test
    fun phoneKeepsTwoEqualColumnsWithFullHeightPlayTargets() {
        show()
        assertRow(390, "Mines", "Loopy")
        val first = card("Mines")
        assertEquals(12f, card("Bridges").top - first.bottom, 1f)
        rule.onRoot().performTouchInput { click(Offset(first.center.x, first.bottom - 6f)) }
        assertEquals(listOf("mines"), opened)
    }

    @Test
    fun dailyCardIncludesTheMarginBesideTheEmblem() {
        show()
        val title = rule.onNodeWithText("Daily Challenge", substring = true, useUnmergedTree = true)
        val y = title.fetchSemanticsNode().boundsInRoot.center.y
        rule.onRoot().performTouchInput { click(Offset(20f, y)) }
        assertEquals(listOf("daily"), opened)
    }

    @Test
    fun doubleSizeRussianSubtitleWrapsBesideTheScore() {
        show(locale = "ru", scale = 2f, withScore = true)
        rule.onNodeWithContentDescription("★ 1").assertIsDisplayed()
        assertVisibleTextFits()
    }

    @Test
    fun doubleSizeTypeUsesOneColumnAndKeepsTheDailyTaskAndDescriptionsReadable() {
        show(locale = "de", scale = 2f, withScore = true)
        rule.onNodeWithText("Tagesrätsel", substring = true).assertIsDisplayed()
        rule.onNodeWithContentDescription("★ 1").assertIsDisplayed()
        rule.onNodeWithText("Mines").assertIsDisplayed()
        assertVisibleTextFits()
        assertEquals(358f, card("Mines", "Spielen").width, 1f)
    }

    @Test
    @Config(qualifiers = "sw768dp-w1024dp-h768dp-land-mdpi")
    fun tabletKeepsFiveColumnsAlignedAcrossRows() {
        show()
        assertRow(1024, "Mines", "Loopy", "Bridges", "Net", "Solo")
        assertRow(1024, "Tents", "Slant", "Galaxies", "Light Up", "Pattern")
        assertVisibleTextFits()
    }

    @Test
    fun arabicCategoryLabelsFitTheirTextBounds() {
        show(locale = "ar")
        rule.onNodeWithText("حلقات وروابط").assertIsDisplayed()
        assertVisibleTextFits()
    }
}
