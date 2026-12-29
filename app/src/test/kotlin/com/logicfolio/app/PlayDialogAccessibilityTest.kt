package com.logicfolio.app

import android.content.ClipboardManager
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.logicfolio.app.theme.LogicFolioTheme
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.app.ui.CustomConfigDialog
import com.logicfolio.app.ui.PresetPickerSheet
import com.logicfolio.app.ui.ShareImportContent
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import name.boyle.chris.sgtpuzzles.engine.ConfigItem
import name.boyle.chris.sgtpuzzles.engine.Preset
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class PlayDialogAccessibilityTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun openShare(
        gameId: String = "4x4:0,0,me36a",
        fontScale: Float = 1f,
        onImport: suspend (String) -> String? = { null },
        onDismiss: () -> Unit = {},
    ) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                LogicFolioTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, reducedMotion = true) {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        ShareImportContent(gameId, { null }, onImport, onDismiss)
                    }
                }
            }
        }
        advanceDialog()
    }

    private fun advanceDialog() {
        rule.mainClock.advanceTimeBy(250L)
    }

    private fun enterText(text: String) {
        rule.onNode(hasSetTextAction()).performTextInput(text)
        advanceDialog()
    }

    @Test
    fun tappingTheCheckboxLabelAppliesTheNewValue() {
        val option = ConfigItem.Bool("Wrap edges", true)
        var saved: List<ConfigItem>? = null
        rule.setContent {
            CustomConfigDialog(
                initialItems = listOf(option),
                onApply = { saved = it; null },
                onDismiss = {},
            )
        }
        val toggle = rule.onNodeWithText(option.name)
        toggle.assertIsOn().performClick()
        toggle.assertIsOff()
        rule.onNodeWithText("Apply").performClick()
        assertEquals(listOf<ConfigItem>(option.copy(value = false)), saved)
    }

    @Test
    fun presetButtonsExposeTheCurrentSelection() {
        val small = Preset("Small", "6x6")
        val large = Preset("Large", "9x9")
        rule.setContent { PresetPickerSheet(listOf(small, large), large.title, {}, {}) }
        rule.onNode(hasText(small.title) and hasClickAction()).assertIsNotSelected()
        rule.onNode(hasText(large.title) and hasClickAction()).assertIsSelected()
    }

    @Test
    fun longIdLeavesTheImportFieldReachableAtLargeFontScale() {
        val longId = "16x16:" + "1234567890".repeat(150)
        openShare(longId, fontScale = 2f)
        rule.onNode(hasSetTextAction()).performScrollTo()
        advanceDialog()
        rule.onNode(hasSetTextAction()).assertIsDisplayed()
    }

    @Test
    fun importFieldUsesTheFullWidthInsideTheDialogPadding() {
        openShare()
        val bounds = rule.onRoot().getUnclippedBoundsInRoot()
        val hostWidth = bounds.right - bounds.left - 48.dp
        rule.onNode(hasSetTextAction()).assertIsDisplayed().assertWidthIsEqualTo(hostWidth - 48.dp)
    }

    @Test
    fun previewKeepsTheOriginalClipboardAndImportPayloads() {
        val longId = "16x16:" + "1234567890".repeat(150)
        val save = "SAVEFILE" + "0".repeat(2048)
        var received: String? = null
        openShare(longId, onImport = { received = it; null })
        rule.mainClock.autoAdvance = true
        rule.onNodeWithText("Copy Game ID").performClick()
        advanceDialog()
        val clipboard = checkNotNull(rule.activity.getSystemService(ClipboardManager::class.java))
        assertEquals(longId, clipboard.primaryClip?.getItemAt(0)?.text?.toString())
        enterText(save)
        rule.onNode(hasSetTextAction()).assertDoesNotExist()
        rule.onNodeWithText("Clear").performScrollTo().assertIsDisplayed().performClick()
        advanceDialog()
        rule.onNodeWithText("Clear").assertDoesNotExist()
        rule.onNodeWithText("Load").assertIsNotEnabled()
        enterText(save)
        rule.onNodeWithText("Load").performClick()
        advanceDialog()
        assertEquals(save, received)
    }

    @Test
    fun anOversizeGameIdDoesNotReplaceTheClipboard() {
        val clipboard = checkNotNull(rule.activity.getSystemService(ClipboardManager::class.java))
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("test", "previous"))
        openShare("50x50:" + "0".repeat(1_563_126))
        rule.mainClock.autoAdvance = true
        rule.onNodeWithText("Copy Game ID").performClick()
        rule.waitForIdle()
        assertEquals("previous", clipboard.primaryClip?.getItemAt(0)?.text?.toString()?.take(8))
        rule.onNodeWithText(rule.activity.getString(R.string.dialog_copy_failed)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun anEditorLosingFocusCannotReplaceThePastedSave() {
        val save = "SAVEFILE" + "0".repeat(2048)
        var received: String? = null
        openShare(onImport = { received = it; null })
        val editor = rule.onNode(hasSetTextAction()).fetchSemanticsNode()
        val update = checkNotNull(editor.config[SemanticsActions.SetText].action)
        rule.runOnIdle {
            update(AnnotatedString(save))
            // The input connection can send the previous editor value as it closes.
            update(AnnotatedString(""))
        }
        advanceDialog()
        rule.onNodeWithText("Load").assertIsEnabled().performClick()
        advanceDialog()
        assertEquals(save, received)
    }

    @Test
    fun duplicateSubmitBeforeRecompositionStartsJustOneImport() {
        val inputs = mutableListOf<String>()
        var dismissals = 0
        openShare(onImport = { inputs += it; null }, onDismiss = { dismissals++ })
        enterText("4x4:0,0,me36a")
        val load = rule.onNodeWithText("Load").fetchSemanticsNode()
        val submit = checkNotNull(load.config[SemanticsActions.OnClick].action)
        rule.runOnIdle {
            submit()
            submit()
        }
        advanceDialog()
        assertEquals(listOf("4x4:0,0,me36a"), inputs)
        assertEquals(1, dismissals)
    }

    @Test
    fun closeCancelsAnInProgressImport() {
        val result = CompletableDeferred<String?>()
        var cancelled = false
        var dismissals = 0
        openShare(
            onImport = {
                try {
                    result.await()
                } finally {
                    cancelled = !result.isCompleted
                }
            },
            onDismiss = { dismissals++ },
        )
        enterText("4x4:0,0,me36a")
        rule.onNodeWithText("Load").performClick()
        advanceDialog()
        rule.onNodeWithText("Load").assertIsNotEnabled()
        rule.onNodeWithText("Close").performClick()
        advanceDialog()
        assertTrue(cancelled)
        result.complete(null)
        advanceDialog()
        assertEquals(1, dismissals)
    }

    @Test
    fun backCancelsBeforeAnImportResultCanApply() {
        val parsed = CompletableDeferred<Unit>()
        var started = false
        var applied = false
        var dismissed = 0
        var fallback = false
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.addCallback { fallback = true } }
        openShare(
            onImport = {
                started = true
                parsed.await()
                applied = true
                null
            },
            onDismiss = { dismissed++ },
        )
        enterText("4x4:0,0,me36a")
        rule.onNodeWithText("Load").performClick()
        advanceDialog()
        assertTrue(started)
        rule.runOnIdle {
            rule.activity.onBackPressedDispatcher.onBackPressed()
            parsed.complete(Unit)
        }
        advanceDialog()
        assertEquals(false, fallback)
        assertEquals(1, dismissed)
        assertEquals(false, applied)
    }

    @Test
    fun rejectedImportCanBeRetried() {
        var attempts = 0
        var dismissals = 0
        openShare(onImport = { if (++attempts == 1) "Invalid input" else null }, onDismiss = { dismissals++ })
        enterText("4x4:0,0,me36a")
        rule.onNodeWithText("Load").performClick()
        advanceDialog()
        rule.onNodeWithText("Invalid input").assertExists()
        assertEquals(0, dismissals)
        rule.onNodeWithText("Load").assertIsEnabled().performClick()
        advanceDialog()
        assertEquals(2, attempts)
        assertEquals(1, dismissals)
    }
}
