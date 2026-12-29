package com.logicfolio.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.logicfolio.app.audio.PuzzleSoundEngine
import com.logicfolio.app.board.RetainedDrawSink
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.session.renderFallbackBitmap
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.theme.LogicFolioTheme
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.app.ui.GalleryScreen
import com.logicfolio.app.ui.TutorialScreen
import com.logicfolio.showcase.ShowcaseRegistry
import java.io.File
import java.io.FileOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.Midend
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Full 40-game rendering smoke test + representative Visual QA screenshots for Waves 2–5
 * (multi-color Flood, Light Up, Undead word-label KeyStripRow, and Spatial Gallery category).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class FullCollectionVisualQaTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun qaOutputDir(): File {
        val dir = File(System.getProperty("logicfolio.qa.dir") ?: "build/visual-qa")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun saveScreenshot(name: String) {
        rule.waitForIdle()
        val bmp = runCatching {
            rule.onRoot().captureToImage().asAndroidBitmap()
        }.getOrElse {
            val view: View = rule.activity.window.decorView.rootView
            Bitmap.createBitmap(
                view.width.coerceAtLeast(1),
                view.height.coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
            ).also { view.draw(Canvas(it)) }
        }
        val out = File(qaOutputDir(), "$name.png")
        FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(out.exists() && out.length() > 1024L, "Screenshot $name.png should be non-empty")
    }

    @Test
    fun all40GamesRedrawCleanlyInLightAndDarkOnRetainedDrawSink() {
        assertEquals(40, ShowcaseRegistry.all.size)
        for (item in ShowcaseRegistry.all) {
            val midend = Midend.fromGameId(item.game, item.tutorial.frozenGameId)
            val size = midend.size
            for (isDark in listOf(false, true)) {
                val label = "${item.backendName} dark=$isDark"
                val sink = RetainedDrawSink(item.paletteMapper.resolve(item.game, isDark))
                try {
                    sink.updateTileScale(midend.tileSize)
                    sink.ensureSurface(size.width, size.height)
                    renderFallbackBitmap(item.game, midend, sink, midend.tileSize, size)
                    val bitmap = checkNotNull(sink.imageBitmap) { label }.asAndroidBitmap()
                    assertEquals(size.width, bitmap.width, label)
                    assertEquals(size.height, bitmap.height, label)
                    assertBoardDetail(bitmap, label)
                } finally {
                    midend.freeDrawState()
                    sink.release()
                }
            }
        }
    }

    private fun assertBoardDetail(bitmap: Bitmap, label: String) {
        // Exclude the outer frame. A flat fill or a few stray pixels cannot form a grid line.
        val left = bitmap.width / 8
        val top = bitmap.height / 8
        val width = bitmap.width - 2 * left
        val height = bitmap.height - 2 * top
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, left, top, width, height)
        var edges = 0
        for (i in pixels.indices) {
            if (i % width != 0 && pixels[i] != pixels[i - 1]) edges++
            if (i >= width && pixels[i] != pixels[i - width]) edges++
        }
        assertTrue(edges >= minOf(width, height), "$label has only $edges interior pixel transitions")
    }

    @Test
    fun gallerySpatialCategoryFilterAndEmblemsScreenshot() {
        val storage = FolioStorage(rule.activity)
        storage.updateSettings { it.copy(themeMode = ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) }
        var dark by mutableStateOf(false)
        rule.setContent {
            LogicFolioTheme(
                themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT,
                dynamicColor = false,
                reducedMotion = true,
            ) {
                GalleryScreen(storage = storage, onOpenGame = { _, _ -> }, onOpenTutorial = {})
            }
        }
        rule.onNodeWithText("Spatial").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Cube").assertIsDisplayed()
        rule.onNodeWithText("Fifteen").assertIsDisplayed()
        saveScreenshot("gallery_spatial_light")

        dark = true
        rule.mainClock.advanceTimeBy(450L)
        rule.waitForIdle()
        saveScreenshot("gallery_spatial_dark")
    }

    @Test
    fun wave2To5RepresentativeBoardAndKeyStripScreenshots() {
        val storage = FolioStorage(rule.activity)
        val haptics = PuzzleHapticsEngine(rule.activity)
        val sound = PuzzleSoundEngine(rule.activity)
        var backend by mutableStateOf("flood")
        var dark by mutableStateOf(false)

        rule.setContent {
            val item = ShowcaseRegistry.byBackend(backend)!!
            LogicFolioTheme(
                themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT,
                dynamicColor = false,
                reducedMotion = true,
            ) {
                TutorialScreen(
                    showcase = item,
                    isDark = dark,
                    storage = storage,
                    haptics = haptics,
                    sound = sound,
                    onBack = {},
                    onStartPlaying = {},
                )
            }
        }

        // 1) Flood (multi-color harmonious palette in Light & Dark)
        rule.onNodeWithText("Got it →").performClick()
        rule.waitForIdle()
        saveScreenshot("wave4_flood_light")
        dark = true
        rule.mainClock.advanceTimeBy(450L)
        rule.waitForIdle()
        saveScreenshot("wave4_flood_dark")

        // 2) Undead (word-label KeyStripRow: Ghost/Vampire/Zombie/Clear/Mark — check zero clipping!)
        dark = false
        backend = "undead"
        rule.mainClock.advanceTimeBy(450L)
        rule.waitForIdle()
        rule.onNodeWithText("Got it →").performClick()
        rule.waitForIdle()
        saveScreenshot("wave2_undead_keystrip_light")

        // 3) Light Up (Dark mode warm ochre bulb illumination check)
        dark = true
        backend = "lightup"
        rule.mainClock.advanceTimeBy(450L)
        rule.waitForIdle()
        rule.onNodeWithText("Got it →").performClick()
        rule.waitForIdle()
        saveScreenshot("wave2_lightup_dark")

        sound.release()
    }

    @Test
    fun arabicRtlAndChineseLiveLocaleSwitchingScreenshots() {
        val storage = FolioStorage(rule.activity)
        storage.updateSettings { it.copy(themeMode = ThemeMode.LIGHT, localeTag = "ar", reducedMotion = true) }
        storage.recordSolved("mines", 78, null)
        storage.markTutorialCompleted("mines")

        rule.setContent {
            val s = storage.settings
            LocalizedContextProvider(localeTag = s.localeTag) {
                LogicFolioTheme(themeMode = s.themeMode, dynamicColor = false, reducedMotion = true) {
                    GalleryScreen(storage = storage, onOpenGame = { _, _ -> }, onOpenTutorial = {})
                }
            }
        }

        rule.onNodeWithText("الألغام").assertIsDisplayed()
        saveScreenshot("gallery_ar_rtl_light")

        storage.updateSettings { it.copy(themeMode = ThemeMode.DARK, localeTag = "zh-Hans") }
        rule.mainClock.advanceTimeBy(450L)
        rule.waitForIdle()
        rule.onNodeWithText("扫雷").assertIsDisplayed()
        saveScreenshot("gallery_zh_hans_dark")

        storage.updateSettings { it.copy(themeMode = ThemeMode.LIGHT, localeTag = "fr") }
        rule.mainClock.advanceTimeBy(450L)
        rule.waitForIdle()
        rule.onNodeWithText("Défi du jour", substring = true).assertIsDisplayed()

        storage.updateSettings { it.copy(themeMode = ThemeMode.LIGHT, localeTag = "pt-BR") }
        rule.mainClock.advanceTimeBy(450L)
        rule.waitForIdle()
        rule.onNodeWithText("Desafio Diário", substring = true).assertIsDisplayed()
    }
}
