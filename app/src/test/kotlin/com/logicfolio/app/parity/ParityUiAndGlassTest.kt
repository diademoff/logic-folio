package com.logicfolio.app.parity

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ExperimentalComposeRuntimeApi
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.logicfolio.app.R
import com.logicfolio.app.audio.PuzzleSoundEngine
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.theme.FolioGlassTokens
import com.logicfolio.app.theme.GlassRole
import com.logicfolio.app.theme.LogicFolioTheme
import com.logicfolio.app.theme.SlateDarkScheme
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.app.ui.GalleryScreen
import com.logicfolio.app.ui.GlassTierOverride
import com.logicfolio.app.ui.LocalGlassTierOverride
import com.logicfolio.app.ui.OdometerText
import com.logicfolio.app.ui.PlayBottomBar
import com.logicfolio.app.ui.PlayScreen
import com.logicfolio.app.ui.PlayTopBar
import com.logicfolio.app.ui.ShareImportContent
import com.logicfolio.app.ui.ThemeDetentSlider
import com.logicfolio.app.ui.isCrossWindowBlurAvailable
import com.logicfolio.showcase.ShowcaseRegistry
import name.boyle.chris.sgtpuzzles.engine.Midend
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalComposeRuntimeApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ParityUiAndGlassTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun galleryGlassHeaderClearsDailyCardMeets48DpAndHasZeroIdleChurn() {
        val storage = FolioStorage(RuntimeEnvironment.getApplication())
        rule.setContent {
            LogicFolioTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                GalleryScreen(storage = storage, onOpenGame = { _, _ -> }, onOpenTutorial = {})
            }
        }
        rule.waitForIdle()
        val subtitleBounds = rule.onNodeWithText(
            rule.activity.getString(R.string.gallery_subtitle),
        ).getUnclippedBoundsInRoot()
        val settingsBounds = rule.onNodeWithContentDescription(
            rule.activity.getString(R.string.cd_settings),
        ).getUnclippedBoundsInRoot()
        val dailyBounds = rule.onNodeWithText(
            rule.activity.getString(R.string.daily_title),
            substring = true,
        ).getUnclippedBoundsInRoot()

        assertTrue(settingsBounds.width >= 48.dp && settingsBounds.height >= 48.dp, "Settings target < 48dp: $settingsBounds")
        val headerLowest = maxOf(subtitleBounds.bottom, settingsBounds.bottom)
        assertTrue(
            dailyBounds.top >= headerLowest + 8.dp,
            "Daily card top (${dailyBounds.top}) must sit >= 8 dp below header ($headerLowest)",
        )
        // A6: zero idle frame churn when gallery with frosted glass is at rest
        assertFalse(
            Recomposer.runningRecomposers.value.any { it.hasPendingWork },
            "Gallery with frosted glass must have zero pending work at rest",
        )
    }

    @Test
    @Config(sdk = [26])
    fun gallerySoftwareCanvasFallbackRendersCleanlyOnApi26() {
        Shadows.shadowOf(RuntimeEnvironment.getApplication())
            .grantPermissions("com.logicfolio.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
        val storage = FolioStorage(RuntimeEnvironment.getApplication())
        rule.setContent {
            // Test real AUTO resolution on API 26 (not forced T_C).
            CompositionLocalProvider(LocalGlassTierOverride provides GlassTierOverride.AUTO) {
                LogicFolioTheme(themeMode = ThemeMode.DARK, dynamicColor = false, reducedMotion = true) {
                    GalleryScreen(storage = storage, onOpenGame = { _, _ -> }, onOpenTutorial = {})
                }
            }
        }
        rule.waitForIdle()
        val decor = rule.activity.window.decorView
        val w = decor.width.coerceAtLeast(360)
        val h = decor.height.coerceAtLeast(640)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { decor.draw(Canvas(bmp)) }
        val samplePixel = bmp.getPixel(w / 2, 10.coerceAtMost(h - 1))
        val lum = Color(samplePixel).luminance()
        val expectedLum = FolioGlassTokens.compositeChrome(GlassRole.HEADER, SlateDarkScheme.background, 1f).luminance()
        assertTrue(
            abs(lum - expectedLum) <= 0.03f,
            "API 26 AUTO dark header lum=$lum drifted > 0.03 from compositeChrome ($expectedLum)",
        )
        bmp.recycle()
    }

    @Test
    fun themeDetentSliderMeets48DpTouchHeightAcrossAllSegments() {
        val labels = listOf("Light", "System", "Dark")
        rule.setContent {
            LogicFolioTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                ThemeDetentSlider(
                    mode = ThemeMode.SYSTEM,
                    labels = labels,
                    onSelect = {},
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        rule.waitForIdle()
        for (label in labels) {
            val bounds = rule.onNodeWithText(label).getUnclippedBoundsInRoot()
            assertTrue(bounds.height >= 48.dp, "ThemeDetentSlider segment height < 48dp: $bounds")
        }
    }

    @Test
    fun darkModalGlassSurfacePreservesHighContrastOnSurfaceContentColor() {
        rule.setContent {
            LogicFolioTheme(themeMode = ThemeMode.DARK, dynamicColor = false, reducedMotion = true) {
                ShareImportContent(
                    currentGameId = "4x4:0,0,me36a",
                    exportSave = { null },
                    onImport = { null },
                    onDismiss = {},
                )
            }
        }
        rule.waitForIdle()
        val titleText = rule.activity.getString(R.string.dialog_share_title)
        val titleBounds = rule.onNodeWithText(titleText).getUnclippedBoundsInRoot()
        val decor = rule.activity.window.decorView
        val w = decor.width.coerceAtLeast(360)
        val h = decor.height.coerceAtLeast(640)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { decor.draw(Canvas(bmp)) }
        val density = rule.activity.resources.displayMetrics.density
        val left = (titleBounds.left.value * density).toInt().coerceIn(0, w - 1)
        val right = (titleBounds.right.value * density).toInt().coerceIn(left + 1, w)
        val top = (titleBounds.top.value * density).toInt().coerceIn(0, h - 1)
        val bottom = (titleBounds.bottom.value * density).toInt().coerceIn(top + 1, h)
        var maxLum = 0f
        var minLum = 1f
        for (y in top until bottom) {
            for (x in left until right) {
                val lum = Color(bmp.getPixel(x, y)).luminance()
                if (lum > maxLum) maxLum = lum
                if (lum < minLum) minLum = lum
            }
        }
        bmp.recycle()
        val contrastRatio = (maxLum + 0.05f) / (minLum + 0.05f)
        assertTrue(
            contrastRatio >= 4.5f,
            "Dark modal glass heading WCAG contrast ($contrastRatio, maxLum=$maxLum, minLum=$minLum) < 4.5:1",
        )
        // Cross-window blur must report false when WindowManager reports disabled or tier is T_C/NO_BLUR.
        assertFalse(isCrossWindowBlurAvailable(rule.activity, isHardwareAccelerated = true, tierOverride = GlassTierOverride.T_C))
        assertFalse(isCrossWindowBlurAvailable(rule.activity, isHardwareAccelerated = true, tierOverride = GlassTierOverride.NO_BLUR))
        assertFalse(isCrossWindowBlurAvailable(rule.activity, isHardwareAccelerated = false, tierOverride = GlassTierOverride.AUTO))
    }

    @Test
    fun odometerTextKeepsMultiDigitNumbersLeftToRightInsideRtlLayout() {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                LogicFolioTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                    OdometerText(
                        text = "★ 123",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        rule.waitForIdle()
        val b1 = rule.onNodeWithText("1", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val b2 = rule.onNodeWithText("2", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val b3 = rule.onNodeWithText("3", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(b1.left < b2.left && b2.left < b3.left, "Digits reversed in RTL: $b1, $b2, $b3")
    }

    @Test
    fun playChromeTargetsMeet48DpAndTimerTickDoesNotShiftBoundsOrRecomposeParent() {
        var elapsed by mutableIntStateOf(59)
        var secondary by mutableStateOf(false)
        var hostRecompositions = 0

        rule.setContent {
            LogicFolioTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                Column {
                    SideEffect { hostRecompositions++ }
                    PlayTopBar(
                        title = "Mines",
                        presetLabel = "9x9, 10 mines",
                        menuExpanded = false,
                        canConfigure = true,
                        canSolve = true,
                        canRestart = true,
                        onBack = {},
                        onPresetClick = {},
                        onOpenTutorial = {},
                        onToggleMenu = {},
                        onDismissMenu = {},
                        onNewGame = {},
                        onRestart = {},
                        onOpenPresets = {},
                        onOpenCustom = {},
                        onOpenShare = {},
                        onOpenSolve = {},
                        elapsedSecondsProvider = { elapsed },
                    )
                    PlayBottomBar(
                        canUndo = true,
                        canRedo = false,
                        secondaryMode = secondary,
                        primaryLabel = "Reveal",
                        secondaryLabel = "Flag",
                        onUndo = {},
                        onRedo = {},
                        onToggleMode = { secondary = it },
                        onHint = {},
                    )
                }
            }
        }
        rule.waitForIdle()
        val backBounds = rule.onNodeWithContentDescription(rule.activity.getString(R.string.cd_back)).getUnclippedBoundsInRoot()
        val undoBounds = rule.onNodeWithContentDescription(rule.activity.getString(R.string.cd_undo)).getUnclippedBoundsInRoot()
        val hintBounds = rule.onNodeWithContentDescription(rule.activity.getString(R.string.cd_hint)).getUnclippedBoundsInRoot()
        for (b in listOf(backBounds, undoBounds, hintBounds)) {
            assertTrue(b.width >= 48.dp && b.height >= 48.dp, "Control touch target < 48dp: $b")
        }

        val baselineComps = hostRecompositions
        rule.runOnUiThread { elapsed = 60 }
        rule.waitForIdle()
        rule.runOnUiThread { elapsed = 61 }
        rule.waitForIdle()
        assertEquals(baselineComps, hostRecompositions, "1 Hz timer tick must not recompose host Column")

        val afterBack = rule.onNodeWithContentDescription(rule.activity.getString(R.string.cd_back)).getUnclippedBoundsInRoot()
        val afterUndo = rule.onNodeWithContentDescription(rule.activity.getString(R.string.cd_undo)).getUnclippedBoundsInRoot()
        assertTrue(abs(afterBack.top.value - backBounds.top.value) <= 0.5f)
        assertTrue(abs(afterUndo.top.value - undoBounds.top.value) <= 0.5f)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h844dp-port-mdpi")
    fun playScreenBoardBoundsStayInvariantAcrossHintModeToggleAndTerminalBanner() {
        val mines = checkNotNull(ShowcaseRegistry.byBackend("mines"))
        val session = Midend.fromGameId(mines.game, mines.tutorial.frozenGameId)
        val storage = FolioStorage(rule.activity)
        storage.flushGameNow(mines.backendName, session.serialise().serialise())
        session.freeDrawState()
        val manager = Shadows.shadowOf(checkNotNull(rule.activity.getSystemService(AccessibilityManager::class.java)))
        val haptics = PuzzleHapticsEngine(rule.activity)
        val sound = PuzzleSoundEngine(rule.activity)
        val boardMatcher = SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionInfo)
        try {
            rule.runOnUiThread { manager.setTouchExplorationEnabled(true) }
            rule.setContent {
                LogicFolioTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                    PlayScreen(mines, null, false, storage, haptics, sound, onBack = {}, onOpenTutorial = {})
                }
            }
            rule.waitUntil(timeoutMillis = 5_000) { rule.onAllNodes(boardMatcher).fetchSemanticsNodes().isNotEmpty() }
            rule.waitForIdle()
            val baseBounds = rule.onNode(boardMatcher).fetchSemanticsNode().boundsInRoot

            // Toggle secondary mode -> zero shift.
            rule.onNodeWithText(rule.activity.getString(R.string.action_flag)).performClick()
            rule.waitForIdle()
            val afterMode = rule.onNode(boardMatcher).fetchSemanticsNode().boundsInRoot
            assertTrue(abs(afterMode.top - baseBounds.top) <= 0.5f, "Mode toggle shifted board top: $baseBounds -> $afterMode")
            assertTrue(abs(afterMode.height - baseBounds.height) <= 0.5f, "Mode toggle shifted board height")

            // Request hint -> banner text updates inside fixed-height slot -> zero shift.
            rule.onNodeWithContentDescription(rule.activity.getString(R.string.cd_hint)).performClick()
            rule.waitForIdle()
            val afterHint = rule.onNode(boardMatcher).fetchSemanticsNode().boundsInRoot
            assertTrue(abs(afterHint.top - baseBounds.top) <= 0.5f, "Hint shifted board top: $baseBounds -> $afterHint")
            assertTrue(abs(afterHint.height - baseBounds.height) <= 0.5f, "Hint shifted board height")
        } finally {
            rule.runOnUiThread { manager.setTouchExplorationEnabled(false) }
            sound.release()
        }
    }
}
