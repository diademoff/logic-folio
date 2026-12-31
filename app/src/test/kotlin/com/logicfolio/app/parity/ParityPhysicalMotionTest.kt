package com.logicfolio.app.parity

import androidx.activity.ComponentActivity
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ExperimentalComposeRuntimeApi
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import com.logicfolio.app.R
import com.logicfolio.app.audio.PuzzleSoundEngine
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.theme.LogicFolioTheme
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.app.ui.FolioGlyph
import com.logicfolio.app.ui.FolioSheet
import com.logicfolio.app.ui.FolioSheetHost
import com.logicfolio.app.ui.FolioSheetState
import com.logicfolio.app.ui.GalleryScreen
import com.logicfolio.app.ui.InkPillRow
import com.logicfolio.app.ui.IslandState
import com.logicfolio.app.ui.LocalRecomposeProbe
import com.logicfolio.app.ui.PlayScreen
import com.logicfolio.app.ui.PressScale
import com.logicfolio.app.ui.StatusIsland
import com.logicfolio.showcase.ShowcaseRegistry
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.rememberCoroutineScope
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

@OptIn(ExperimentalComposeRuntimeApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-port-mdpi")
class ParityPhysicalMotionTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var sound: PuzzleSoundEngine? = null

    @AfterTest
    fun tearDown() {
        sound?.release()
        sound = null
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun pressScaleIsGlobalIndicationAndHasZeroIdleChurn() {
        var activeIndication: Any? = null
        var rippleConfig: Any? = "unset"
        var drawCount = 0
        rule.setContent {
            LogicFolioTheme(themeMode = ThemeMode.DARK, dynamicColor = false, reducedMotion = false) {
                activeIndication = LocalIndication.current
                rippleConfig = LocalRippleConfiguration.current
                Box(
                    modifier = Modifier
                        .size(100.dp)
                        .background(Color.Black)
                        .testTag("psFrame"),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("ps")
                            .clickable {}
                            .drawBehind { drawCount++ }
                            .background(Color.Red),
                    )
                }
            }
        }
        rule.waitForIdle()
        assertSame(PressScale, activeIndication, "LogicFolioTheme must install PressScale as LocalIndication")
        assertEquals(null, rippleConfig, "LogicFolioTheme must disable M3 LocalRippleConfiguration")

        fun renderFrame(): Bitmap {
            val contentView = rule.activity.findViewById<View>(android.R.id.content)
            val bmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
            rule.runOnUiThread { contentView.draw(Canvas(bmp)) }
            return bmp
        }

        val restBmp = renderFrame()
        assertTrue(AndroidColor.red(restBmp.getPixel(0, 50)) > 230, "At rest, edge pixel must be red (unscaled)")
        val beforePressDraws = drawCount

        rule.mainClock.autoAdvance = false
        try {
            rule.onNodeWithTag("ps").performTouchInput { down(center) }
            rule.mainClock.advanceTimeBy(120L)
            val pressedBmp = renderFrame()
            val edgeRed = AndroidColor.red(pressedBmp.getPixel(0, 50))
            val centerPx = pressedBmp.getPixel(50, 50)
            assertTrue(
                edgeRed < 40,
                "While pressed, PressScale must physically compress surface away from edge (edgeRed=$edgeRed)",
            )
            assertTrue(
                AndroidColor.red(centerPx) > 230 && AndroidColor.green(centerPx) < 25,
                "PressScale must not overlay a grey Material ripple tint on the center pixel",
            )
            rule.onNodeWithTag("ps").performTouchInput { up() }
            rule.mainClock.advanceTimeBy(600L)
            val releasedBmp = renderFrame()
            assertTrue(
                AndroidColor.red(releasedBmp.getPixel(0, 50)) > 230,
                "After release, surface must spring back to full scale",
            )
            val settledDraws = drawCount
            assertTrue(
                settledDraws > beforePressDraws,
                "PressScale must actually execute draw passes during press/release (before=$beforePressDraws, after=$settledDraws)",
            )
            repeat(60) { rule.mainClock.advanceTimeByFrame() }
            assertEquals(settledDraws, drawCount, "PressScale must produce zero idle draw churn after release")
        } finally {
            rule.mainClock.autoAdvance = true
        }
        rule.waitForIdle()
        assertFalse(
            Recomposer.runningRecomposers.value.any { it.hasPendingWork },
            "PressScale must leave zero pending work at rest",
        )
    }

    @Test
    fun inkPillStretchesBetweenLeadAndTrailEdgesAndSettlesOnTargetChip() {
        var selected by mutableIntStateOf(0)
        val labels = listOf("All", "Deduction", "Loops", "Numbers", "Regions")
        rule.setContent {
            LogicFolioTheme(themeMode = ThemeMode.DARK, dynamicColor = false, reducedMotion = false) {
                InkPillRow(
                    labels = labels,
                    selectedIndex = selected,
                    onSelect = { selected = it },
                    pillColor = { Color(0xFFEA7E63) },
                    scrollable = false,
                    pillTestTag = "inkPill",
                    chipTagPrefix = "chip_",
                )
            }
        }
        rule.waitForIdle()
        val chipA = rule.onNodeWithTag("chip_0").getUnclippedBoundsInRoot()
        val chipD = rule.onNodeWithTag("chip_3").getUnclippedBoundsInRoot()
        val initialPill = rule.onNodeWithTag("inkPill").getUnclippedBoundsInRoot()
        assertEquals(chipA.left.value, initialPill.left.value, 2f)
        assertEquals(chipA.right.value, initialPill.right.value, 2f)

        rule.mainClock.autoAdvance = false
        try {
            rule.onNodeWithTag("chip_3").performClick()
            repeat(5) { rule.mainClock.advanceTimeByFrame() }
            val midPill = rule.onNodeWithTag("inkPill").getUnclippedBoundsInRoot()
            assertTrue(
                midPill.width.value > maxOf(chipA.width.value, chipD.width.value) + 1f,
                "InkPill must stretch mid-flight: mid=${midPill.left}..${midPill.right} (w=${midPill.width}), " +
                    "A=${chipA.left}..${chipA.right}, D=${chipD.left}..${chipD.right}",
            )
            assertTrue(midPill.left.value > chipA.left.value, "Trail edge must advance past A")
            assertTrue(midPill.right.value > midPill.left.value + chipD.width.value, "Lead edge must outpace trail")

            rule.mainClock.advanceTimeBy(1200L)
            val finalPill = rule.onNodeWithTag("inkPill").getUnclippedBoundsInRoot()
            assertEquals(chipD.left.value, finalPill.left.value, 2f)
            assertEquals(chipD.right.value, finalPill.right.value, 2f)
        } finally {
            rule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun inkPillAlignsToSelectedChipInRtlScrollableLayout() {
        val labels = listOf("الكل", "استنتاج", "حلقات وروابط", "أرقام", "مناطق")
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                LogicFolioTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, reducedMotion = false) {
                    InkPillRow(
                        labels = labels,
                        selectedIndex = 0,
                        onSelect = {},
                        pillColor = { Color(0xFFC4452B) },
                        scrollable = true,
                        pillTestTag = "inkPill",
                        chipTagPrefix = "chip_",
                    )
                }
            }
        }
        rule.waitForIdle()
        val chip0 = rule.onNodeWithTag("chip_0").getUnclippedBoundsInRoot()
        val pill = rule.onNodeWithTag("inkPill").getUnclippedBoundsInRoot()
        assertEquals(chip0.left.value, pill.left.value, 2f, "RTL InkPill left must match chip_0 left")
        assertEquals(chip0.right.value, pill.right.value, 2f, "RTL InkPill right must match chip_0 right")
        assertTrue(chip0.right.value <= 412f && chip0.left.value > 250f, "RTL chip_0 must stay visible on the right edge: $chip0")
    }

    @Test
    fun statusIslandKeepsSingleSlotOnCounterUpdatesAndMorphsOnHint() {
        var state by mutableStateOf<IslandState>(IslandState.Counter(FolioGlyph.FLAG, "0/10"))
        rule.setContent {
            LogicFolioTheme(themeMode = ThemeMode.DARK, dynamicColor = false, reducedMotion = false) {
                StatusIsland(state = state)
            }
        }
        rule.waitForIdle()
        val counterBounds = rule.onNodeWithTag("islandContent").getUnclippedBoundsInRoot()

        rule.mainClock.autoAdvance = false
        try {
            // Same class Counter -> Counter must NOT remorph (strictly 1 islandContent slot)
            state = IslandState.Counter(FolioGlyph.FLAG, "3/10")
            rule.mainClock.advanceTimeBy(48L)
            rule.onAllNodesWithTag("islandContent").assertCountEquals(1)
            rule.mainClock.advanceTimeBy(400L)

            // Different class Counter -> Hint must morph size cleanly
            state = IslandState.Hint("Look at the corner cell with 3 mines adjacent")
            rule.mainClock.advanceTimeBy(48L)
            rule.onAllNodesWithTag("islandContent").assertCountEquals(2)
            rule.mainClock.advanceTimeBy(700L)
            val hintBounds = rule.onNodeWithTag("islandContent").getUnclippedBoundsInRoot()
            assertTrue(
                hintBounds.width > counterBounds.width,
                "StatusIsland must expand from counter (${counterBounds.width}) to hint (${hintBounds.width})",
            )
            // Error state -> Counter state mid-shake must leave StatusIsland centered (shakeX reset cleanly)
            state = IslandState.Error("Move blocked")
            rule.mainClock.advanceTimeBy(48L)
            state = IslandState.Counter(FolioGlyph.FLAG, "4/10")
            rule.mainClock.advanceTimeBy(700L)
            val recoveredBounds = rule.onNodeWithTag("islandContent").getUnclippedBoundsInRoot()
            assertEquals(counterBounds.left.value, recoveredBounds.left.value, 2f, "StatusIsland shakeX must reset cleanly on mid-shake state change")
        } finally {
            rule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun playScreenIsSeamlessUsesMorphPanelWithoutPopupAndZeroRecompositionOnTimer() {
        val storage = FolioStorage(rule.activity)
        val mines = checkNotNull(ShowcaseRegistry.byBackend("mines"))
        val haptics = PuzzleHapticsEngine(rule.activity)
        val soundEngine = PuzzleSoundEngine(rule.activity).also { sound = it }
        val counts = mutableMapOf<String, Int>()
        val probe: (String) -> Unit = { key -> counts[key] = (counts[key] ?: 0) + 1 }

        rule.setContent {
            CompositionLocalProvider(LocalRecomposeProbe provides probe) {
                LogicFolioTheme(themeMode = ThemeMode.DARK, dynamicColor = false, reducedMotion = false) {
                    PlayScreen(
                        showcase = mines,
                        startDailyDate = null,
                        isDark = true,
                        storage = storage,
                        haptics = haptics,
                        sound = soundEngine,
                        onBack = {},
                        onOpenTutorial = {},
                    )
                }
            }
        }
        rule.waitForIdle()

        // S4: Seamless top bar directly meets board container (zero 36dp dead status strip)
        val topBarBounds = rule.onNodeWithTag("playTopBar").getUnclippedBoundsInRoot()
        val boardBounds = rule.onNodeWithTag("playBoardContainer").getUnclippedBoundsInRoot()
        assertEquals(
            topBarBounds.bottom.value,
            boardBounds.top.value,
            1.5f,
            "PlayTopBar bottom (${topBarBounds.bottom}) must directly meet board top (${boardBounds.top}) with zero dead strip",
        )

        // M1-M4: MorphPanel expands from overflow anchor inside tree (zero Popup windows)
        val overflowBounds = rule.onNodeWithTag("overflow").getUnclippedBoundsInRoot()
        rule.onNodeWithTag("overflow").performClick()
        rule.waitForIdle()
        rule.onAllNodes(isPopup()).assertCountEquals(0)
        val panelBounds = rule.onNodeWithTag("morphPanel").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals(overflowBounds.right.value, panelBounds.right.value, 4f)
        assertEquals(overflowBounds.top.value, panelBounds.top.value, 4f)
        rule.onNodeWithText(rule.activity.getString(R.string.menu_new_game)).assertHasClickAction()
        rule.onNodeWithTag("playBoardContainer").assertDoesNotExist()
        rule.onNodeWithTag("overflow").assertDoesNotExist()

        // Back dismiss removes MorphPanel completely from the tree
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        rule.onAllNodesWithTag("morphPanel", useUnmergedTree = true).assertCountEquals(0)

        // Start active Mines session with a real board tap, wait until first-tap board generation
        // completes (StatusIsland appears), advance both SystemClock & Compose coroutine clock by
        // 2.5s, and prove displayed timer ticks 0:00 -> 0:02 while PlayScreen root recomposes 0 times.
        rule.waitUntil(timeoutMillis = 5_000L) {
            rule.onAllNodesWithText("0:00").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("playBoardContainer").performClick()
        rule.waitUntil(timeoutMillis = 5_000L) {
            rule.onAllNodesWithTag("islandContent").fetchSemanticsNodes().isNotEmpty()
        }
        rule.waitForIdle()
        val playBeforeTimer = counts["play"] ?: 0
        ShadowSystemClock.advanceBy(Duration.ofMillis(2_500L))
        rule.mainClock.advanceTimeBy(2_500L)
        rule.waitForIdle()
        rule.onAllNodesWithText("0:00").assertCountEquals(0)
        val advancedTimerVisible = (2..9).any { sec ->
            rule.onAllNodesWithText("0:0$sec").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(advancedTimerVisible, "Displayed timer must advance past 0:00 after 2.5s tick")
        assertEquals(
            playBeforeTimer,
            counts["play"] ?: 0,
            "1 Hz timer ticks must update IsolatedTimerText without recomposing PlayScreen root",
        )
    }

    @Test
    fun galleryUsesLazyVerticalGridStableKeysZeroScrollRecomposeAndSnappingHeader() {
        val storage = FolioStorage(rule.activity)
        val gridState = LazyGridState()
        val counts = mutableMapOf<String, Int>()
        val probe: (String) -> Unit = { key -> counts[key] = (counts[key] ?: 0) + 1 }

        rule.setContent {
            CompositionLocalProvider(LocalRecomposeProbe provides probe) {
                LogicFolioTheme(themeMode = ThemeMode.DARK, dynamicColor = false, reducedMotion = false) {
                    GalleryScreen(
                        storage = storage,
                        onOpenGame = { _, _ -> },
                        onOpenTutorial = {},
                        gridState = gridState,
                    )
                }
            }
        }
        rule.waitForIdle()

        // G1: Stable string keys (never integer indices); category InkPill now lives in sticky header dock
        val keys = gridState.layoutInfo.visibleItemsInfo.map { it.key }
        assertTrue(keys.isNotEmpty())
        assertTrue(keys.all { it is String }, "All LazyVerticalGrid keys must be stable Strings: $keys")
        assertTrue("daily" in keys, "Expected daily full-span item: $keys")

        // G4: Expanded header (title + sticky InkPill dock) clears Daily card by >= 8dp
        val headerBounds = rule.onNodeWithTag("galleryHeader").getUnclippedBoundsInRoot()
        val dailyBounds = rule.onNodeWithText("Daily Challenge", substring = true).getUnclippedBoundsInRoot()
        assertTrue(
            dailyBounds.top - headerBounds.bottom >= 8.dp,
            "Expanded header (${headerBounds.bottom}) must clear Daily card (${dailyBounds.top}) by >= 8dp",
        )
        val pillBefore = rule.onNodeWithTag("inkPill").getUnclippedBoundsInRoot()

        // G2-G3: Scrolling moves the grid, dissolves title, glides InkPill upward, and never recomposes GalleryScreen
        val galleryBefore = counts["gallery"] ?: 0
        rule.onNodeWithText("Mines").performTouchInput { swipeUp(startY = bottom, endY = bottom - 260f) }
        rule.waitForIdle()
        assertTrue(
            gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 24,
            "Swipe must scroll LazyVerticalGrid past 24dp latch (index=${gridState.firstVisibleItemIndex}, offset=${gridState.firstVisibleItemScrollOffset})",
        )
        assertEquals(galleryBefore, counts["gallery"] ?: 0, "Scrolling LazyVerticalGrid must not recompose GalleryScreen")
        val pillAfter = rule.onNodeWithTag("inkPill").getUnclippedBoundsInRoot()
        assertTrue(
            pillAfter.top < pillBefore.top - 12.dp,
            "Sticky InkPill dock must glide upward as title dissolves (before=${pillBefore.top}, after=${pillAfter.top})",
        )
    }

    @Test
    fun folioSheetWarmStartsInTreeRecedesBackdropAndDismissesCleanlyOnBack() {
        var open by mutableStateOf(false)
        val sheetState = FolioSheetState()
        rule.setContent {
            LogicFolioTheme(themeMode = ThemeMode.DARK, dynamicColor = false, reducedMotion = false) {
                FolioSheetHost(state = sheetState) {
                    Box(Modifier.fillMaxSize().testTag("appRoot")) {
                        if (open) {
                            FolioSheet(onDismiss = { open = false }) { _ ->
                                Box(Modifier.size(200.dp).testTag("sheetBody"))
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        assertEquals(0f, sheetState.presence, 0.001f)

        open = true
        rule.waitForIdle()
        // Zero separate Android Popup/Dialog windows; sheet lives inside the app tree and hides backdrop from TalkBack
        rule.onAllNodes(isPopup()).assertCountEquals(0)
        rule.onAllNodesWithTag("appRoot").assertCountEquals(0)
        rule.onNodeWithTag("folioSheet").assertIsDisplayed()
        rule.onNodeWithTag("sheetBody").assertIsDisplayed()
        assertEquals(1f, sheetState.presence, 0.02f, "Warm-start FolioSheet must settle to presence=1")

        // Back press plays exit spring and removes sheet cleanly, restoring backdrop semantics
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertFalse(open, "Back press must invoke onDismiss after exit spring")
        assertEquals(0f, sheetState.presence, 0.01f, "Backdrop must restore fully to 0 after sheet exit")
        rule.onAllNodesWithTag("folioSheet", useUnmergedTree = true).assertCountEquals(0)
        rule.onNodeWithTag("appRoot").assertIsDisplayed()
    }
}
