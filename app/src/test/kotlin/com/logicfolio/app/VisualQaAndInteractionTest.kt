package com.logicfolio.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import com.logicfolio.app.audio.PuzzleSoundEngine
import com.logicfolio.app.board.BoardCameraState
import com.logicfolio.app.board.PuzzleBoardCanvas
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.theme.LogicFolioTheme
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.app.ui.GalleryScreen
import com.logicfolio.app.ui.PlayBottomBar
import com.logicfolio.app.ui.PlayTopBar
import com.logicfolio.app.ui.TactileKey3D
import com.logicfolio.app.ui.TerminalBanner
import com.logicfolio.app.ui.TutorialScreen
import com.logicfolio.showcase.ShowcaseRegistry
import java.io.File
import java.io.FileOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.BoardGeometry
import name.boyle.chris.sgtpuzzles.engine.MinesSnapshot
import name.boyle.chris.sgtpuzzles.engine.TentsSnapshot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class VisualQaAndInteractionTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun qaOutputDir(): File {
        val dir = File(System.getProperty("logicfolio.qa.dir") ?: "build/visual-qa")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun captureRootBitmap(): Bitmap {
        return runCatching {
            rule.onRoot().captureToImage().asAndroidBitmap()
        }.getOrElse {
            val view: View = rule.activity.window.decorView.rootView
            val bmp = Bitmap.createBitmap(
                view.width.coerceAtLeast(1),
                view.height.coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
            )
            view.draw(Canvas(bmp))
            bmp
        }
    }

    private fun saveScreenshot(name: String): Bitmap {
        rule.waitForIdle()
        val bmp = captureRootBitmap()
        val out = File(qaOutputDir(), "$name.png")
        FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(out.exists() && out.length() > 1024L, "Screenshot $name.png should be non-empty")
        return bmp
    }

    private fun sampleEdgeLuminance(bmp: Bitmap): Double {
        val w = bmp.width
        val h = bmp.height
        val points = listOf(8 to 8, w - 9 to 8, 8 to h - 9, w - 9 to h - 9, w / 2 to 12, 8 to h / 2, w - 9 to h / 2)
        var sum = 0.0
        for ((x, y) in points) {
            val px = bmp.getPixel(x.coerceIn(0, w - 1), y.coerceIn(0, h - 1))
            val r = ((px ushr 16) and 0xFF) / 255.0
            val g = ((px ushr 8) and 0xFF) / 255.0
            val b = (px and 0xFF) / 255.0
            sum += 0.2126 * r + 0.7152 * g + 0.0722 * b
        }
        return sum / points.size
    }

    @Test
    fun tactileKeyExposesTalkBackAndDisabledSemantics() {
        var clicks = 0
        rule.setContent {
            LogicFolioTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                Column(modifier = Modifier.background(MaterialTheme.colorScheme.background).padding(16.dp)) {
                    TactileKey3D(onClick = { clicks++ }) { Text("EnabledKey") }
                    TactileKey3D(onClick = { clicks += 10 }, enabled = false) { Text("DisabledKey") }
                }
            }
        }
        rule.onNodeWithText("EnabledKey")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick))
            .performClick()
        assertEquals(1, clicks)

        rule.onNodeWithText("DisabledKey")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Disabled))
            .performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun galleryLightDarkAndSettingsThemeSwitchScreenshots() {
        val storage = FolioStorage(rule.activity)
        storage.updateSettings { it.copy(themeMode = ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) }
        storage.recordSolved("mines", 78, null)
        storage.markTutorialCompleted("mines")
        storage.markTutorialCompleted("loopy")
        val openedGames = mutableListOf<String>()
        val openedTutorials = mutableListOf<String>()

        rule.setContent {
            val s = storage.settings
            LogicFolioTheme(themeMode = s.themeMode, dynamicColor = false, reducedMotion = true) {
                GalleryScreen(
                    storage = storage,
                    onOpenGame = { g, _ -> openedGames += g.backendName },
                    onOpenTutorial = { g -> openedTutorials += g.backendName },
                )
            }
        }

        // 1. Light gallery screenshot with realistic live statuses ("1:18", "✓ Learn", "New")
        val lightBmp = saveScreenshot("gallery_light")
        assertTrue(sampleEdgeLuminance(lightBmp) > 0.78, "Light gallery background must be warm paper")

        // 2. Non-nested click check: tapping tutorial icon opens tutorial without opening game
        rule.onNodeWithContentDescription("Interactive tutorial · Bridges").performClick()
        rule.waitForIdle()
        assertEquals(1, openedTutorials.size)
        assertEquals(0, openedGames.size)

        // 3. Switch theme live via Settings sheet ThemeDetentSlider ("Dark")
        rule.onNodeWithContentDescription("Settings").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Dark").performClick()
        rule.mainClock.advanceTimeBy(450L)
        rule.waitForIdle()
        assertEquals(ThemeMode.DARK, storage.settings.themeMode)

        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.Dismiss)
        rule.waitForIdle()
        rule.onNodeWithText("Dark").assertDoesNotExist()
        rule.onNodeWithText("Mines").assertIsDisplayed()
        val switched = saveScreenshot("gallery_live_dark")
        assertTrue(sampleEdgeLuminance(switched) < 0.18, "Switching themes must darken the open gallery")
    }

    @Test
    fun galleryDarkScreenshot() {
        val storage = FolioStorage(rule.activity)
        storage.recordSolved("mines", 78, null)
        storage.markTutorialCompleted("mines")
        storage.markTutorialCompleted("loopy")
        rule.setContent {
            LogicFolioTheme(themeMode = ThemeMode.DARK, dynamicColor = false, reducedMotion = true) {
                GalleryScreen(storage = storage, onOpenGame = { _, _ -> }, onOpenTutorial = {})
            }
        }
        val darkBmp = saveScreenshot("gallery_dark")
        assertTrue(sampleEdgeLuminance(darkBmp) < 0.18, "Warm-graphite dark gallery must be deep charcoal")
    }

    @Test
    fun minesSolvedLightAndInProgressDarkScreenshots() {
        val mines = ShowcaseRegistry.all.first { it.backendName == "mines" }
        // Mathematically exact 6x6 SOLVED Mines board (5 mines at (0,2),(2,4),(3,0),(4,2),(5,5))
        val solvedSnap = MinesSnapshot(
            width = 6,
            height = 6,
            cells = intArrayOf(
                0, 1, -1, 1, 0, 0,
                0, 1, 1, 2, 1, 1,
                1, 1, 0, 1, -1, 1,
                -1, 2, 1, 2, 1, 1,
                1, 2, -1, 1, 1, 1,
                0, 1, 1, 1, 1, -1,
            ),
            wrongNumber = BooleanArray(36),
            satisfied = BooleanArray(36) { false },
            mineCount = 5,
            dead = false,
            completed = true,
            progress = 1f,
        )
        // Mathematically exact 6x6 IN-PROGRESS Mines board with consistent satisfied dimming
        val activeSnap = MinesSnapshot(
            width = 6,
            height = 6,
            cells = intArrayOf(
                -2, -1, 1, 0, 0, 0,
                -2, 2, 1, 0, 1, 1,
                -2, 2, 1, 1, 2, -2,
                -2, -2, 2, -1, 3, -2,
                -2, -2, -2, 2, 2, -2,
                -2, -2, -2, -2, -2, -2,
            ),
            wrongNumber = BooleanArray(36),
            satisfied = BooleanArray(36) { it == 2 || it == 8 || it == 15 },
            mineCount = 6,
            dead = false,
            completed = false,
            progress = 0.54f,
        )
        val geom = BoardGeometry(width = 496, height = 496, tileSize = 80, originX = 8, originY = 8)

        var dark by mutableStateOf(false)
        rule.setContent {
            val isSolved = !dark
            val snap = if (isSolved) solvedSnap else activeSnap
            LogicFolioTheme(
                themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT,
                dynamicColor = false,
                reducedMotion = true,
            ) {
                val pal = mines.paletteMapper.resolve(mines.game, dark)
                Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    PlayTopBar(
                        title = "Mines",
                        presetLabel = if (isSolved) "6x6 · 5 mines" else "6x6 · 6 mines",
                        elapsedSeconds = if (isSolved) 84 else 47,
                        menuExpanded = false,
                        canConfigure = true,
                        canRestart = isSolved,
                        canSolve = true,
                        onBack = {}, onPresetClick = {}, onOpenTutorial = {},
                        onToggleMenu = {}, onDismissMenu = {}, onNewGame = {},
                        onRestart = {}, onOpenPresets = {}, onOpenCustom = {},
                        onOpenShare = {}, onOpenSolve = {},
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        PuzzleBoardCanvas(
                            snapshot = snap,
                            backingBitmap = null,
                            frameVersion = { if (dark) 2 else 1 },
                            boardGeometry = geom,
                            palette = pal,
                            inputMode = mines.inputMode,
                            isTerminalState = isSolved,
                            spokenBoard = null,
                            unitEffects = emptyList(),
                            spotlightUnits = emptyList(),
                            hintHighlight = null,
                            camera = BoardCameraState(),
                            onTap = { _, _, _ -> },
                            onBeginStroke = { _, _, _, _ -> },
                            onDragStep = { _, _, _, _ -> },
                            onCommitStroke = { _, _ -> },
                            onCancelStroke = {},
                        )
                        if (!isSolved) {
                            com.logicfolio.app.ui.StatusIsland(
                                state = com.logicfolio.app.ui.IslandState.Counter(
                                    com.logicfolio.app.ui.FolioGlyph.FLAG,
                                    "2/6",
                                ),
                                modifier = Modifier
                                    .align(androidx.compose.ui.Alignment.TopCenter)
                                    .padding(top = 6.dp, start = 16.dp, end = 16.dp),
                            )
                        } else {
                            com.logicfolio.app.ui.HankoSealStamp(
                                category = mines.category,
                                primaryText = "✓",
                                secondaryText = "1:24",
                                compact = false,
                                animateEntry = false,
                                modifier = Modifier
                                    .align(androidx.compose.ui.Alignment.TopEnd)
                                    .padding(18.dp),
                            )
                        }
                    }
                    if (isSolved) {
                        TerminalBanner(
                            won = true,
                            elapsedSeconds = 84,
                            category = mines.category,
                            onNewGame = {},
                            onUndo = {},
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    } else {
                        PlayBottomBar(
                            canUndo = true,
                            canRedo = false,
                            secondaryMode = false,
                            primaryLabel = "Reveal",
                            secondaryLabel = "Flag",
                            onUndo = {}, onRedo = {}, onToggleMode = {}, onHint = {},
                            isTerminalState = false,
                        )
                    }
                }
            }
        }

        assertTrue(sampleEdgeLuminance(saveScreenshot("play_mines_solved_light")) > 0.78)

        dark = true
        rule.mainClock.advanceTimeBy(450L)
        rule.waitForIdle()
        assertTrue(sampleEdgeLuminance(saveScreenshot("play_mines_active_dark")) < 0.18)
    }

    @Test
    fun tentsLightAndDarkScreenshots() {
        val tents = ShowcaseRegistry.all.first { it.backendName == "tents" }
        // Mathematically consistent 5x5 Tents board (5 trees, sum of clues = 5; row 3 has conflict)
        val tentsSnap = TentsSnapshot(
            width = 5,
            height = 5,
            cells = intArrayOf(
                1, 2, 3, 0, 1,
                3, 3, 0, 0, 0,
                2, 1, 3, 3, 0,
                3, 3, 1, 2, 2,
                0, 2, 1, 3, 0,
            ),
            rowClues = intArrayOf(1, 1, 1, 1, 1),
            colClues = intArrayOf(1, 2, 0, 1, 1),
            rowDone = booleanArrayOf(true, false, true, false, true),
            colDone = booleanArrayOf(true, true, true, true, true),
            rowError = booleanArrayOf(false, false, false, true, false),
            colError = booleanArrayOf(false, false, false, false, false),
            cellErrors = BooleanArray(25) { it == 18 || it == 19 },
            completed = false,
            progress = 0.68f,
        )
        val geom = BoardGeometry(width = 520, height = 520, tileSize = 80, originX = 40, originY = 40)

        var dark by mutableStateOf(false)
        rule.setContent {
            LogicFolioTheme(
                themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT,
                dynamicColor = false,
                reducedMotion = true,
            ) {
                val pal = tents.paletteMapper.resolve(tents.game, dark)
                Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    PlayTopBar(
                        title = "Tents",
                        presetLabel = "5x5 Easy",
                        elapsedSeconds = 42,
                        menuExpanded = false,
                        canConfigure = true,
                        canRestart = true,
                        canSolve = true,
                        onBack = {}, onPresetClick = {}, onOpenTutorial = {},
                        onToggleMenu = {}, onDismissMenu = {}, onNewGame = {},
                        onRestart = {}, onOpenPresets = {}, onOpenCustom = {},
                        onOpenShare = {}, onOpenSolve = {},
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        PuzzleBoardCanvas(
                            snapshot = tentsSnap,
                            backingBitmap = null,
                            frameVersion = { if (dark) 2 else 1 },
                            boardGeometry = geom,
                            palette = pal,
                            inputMode = tents.inputMode,
                            isTerminalState = false,
                            spokenBoard = null,
                            unitEffects = emptyList(),
                            spotlightUnits = emptyList(),
                            hintHighlight = null,
                            camera = BoardCameraState(),
                            onTap = { _, _, _ -> },
                            onBeginStroke = { _, _, _, _ -> },
                            onDragStep = { _, _, _, _ -> },
                            onCommitStroke = { _, _ -> },
                            onCancelStroke = {},
                        )
                    }
                    PlayBottomBar(
                        canUndo = true,
                        canRedo = true,
                        secondaryMode = true,
                        primaryLabel = "Tent",
                        secondaryLabel = "Grass",
                        onUndo = {}, onRedo = {}, onToggleMode = {}, onHint = {},
                    )
                }
            }
        }
        saveScreenshot("play_tents_light")
        dark = true
        rule.mainClock.advanceTimeBy(450L)
        rule.waitForIdle()
        saveScreenshot("play_tents_dark")
    }

    @Test
    fun tutorialExplainAndAskScreenshots() {
        val storage = FolioStorage(rule.activity)
        val haptics = PuzzleHapticsEngine(rule.activity)
        val sound = PuzzleSoundEngine(rule.activity)
        val mines = ShowcaseRegistry.all.first { it.backendName == "mines" }

        var dark by mutableStateOf(false)
        rule.setContent {
            LogicFolioTheme(
                themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT,
                dynamicColor = false,
                reducedMotion = true,
            ) {
                TutorialScreen(
                    showcase = mines,
                    isDark = dark,
                    storage = storage,
                    haptics = haptics,
                    sound = sound,
                    onBack = {},
                    onStartPlaying = {},
                )
            }
        }
        saveScreenshot("tutorial_mines_explain_light")

        // Advance to ASK phase to verify rounded non-overlapping spotlight rings
        rule.onNodeWithText("Got it →").performClick()
        rule.waitForIdle()
        saveScreenshot("tutorial_mines_ask_light")

        dark = true
        rule.mainClock.advanceTimeBy(450L)
        rule.waitForIdle()
        saveScreenshot("tutorial_mines_ask_dark")
        sound.release()
    }
}
