package com.logicfolio.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.ExperimentalComposeRuntimeApi
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.theme.LogicFolioTheme
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.app.ui.FolioSheet
import com.logicfolio.app.ui.FolioSheetHost
import com.logicfolio.app.ui.GalleryScreen
import com.logicfolio.app.ui.LocalFolioSheetReady
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h806dp-port-mdpi")
class SheetIdleTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun landingPublishesReadinessWithoutRecomposingTheBody() {
        var compositions = 0
        lateinit var ready: State<Boolean>
        rule.setContent {
            LogicFolioTheme(ThemeMode.DARK, dynamicColor = false, reducedMotion = false) {
                FolioSheetHost {
                    FolioSheet(onDismiss = {}) {
                        ready = LocalFolioSheetReady.current
                        SideEffect { compositions++ }
                        Box(Modifier.size(200.dp))
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.runOnIdle {
            assertTrue(ready.value)
            assertEquals(1, compositions)
        }
    }

    @OptIn(ExperimentalComposeRuntimeApi::class)
    @Test
    fun galleryAndSettingsStopSchedulingCompositionChangesAtRest() {
        val storage = FolioStorage(rule.activity)
        rule.setContent {
            LogicFolioTheme(ThemeMode.LIGHT, dynamicColor = false, reducedMotion = false) {
                FolioSheetHost {
                    GalleryScreen(storage, onOpenGame = { _, _ -> }, onOpenTutorial = {})
                }
            }
        }
        fun checkIdle() {
            rule.waitForIdle()
            rule.mainClock.advanceTimeBy(1200)
            val active = rule.runOnIdle { Recomposer.runningRecomposers.value.associateWith { it.changeCount } }
            assertTrue(active.isNotEmpty())
            rule.mainClock.advanceTimeBy(10_000)
            rule.runOnIdle { active.forEach { (recomposer, count) -> assertEquals(count, recomposer.changeCount) } }
        }
        checkIdle()
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.cd_settings)).performClick()
        rule.onNodeWithTag("folioSheet").assertExists()
        checkIdle()
    }
}
