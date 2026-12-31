package com.logicfolio.app.motion

import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.theme.FolioFeedback
import com.logicfolio.app.theme.LogicFolioTheme
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.app.ui.FolioSheet
import com.logicfolio.app.ui.FolioSheetHost
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSensor

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LightRigLifecycleTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun noSensorSamplesStillTimesOutAndTouchWakesOnlyOutsideBatterySaver() {
        val context = rule.activity.applicationContext
        val power = shadowOf(checkNotNull(context.getSystemService(PowerManager::class.java)))
        val manager = shadowOf(checkNotNull(rule.activity.getSystemService(SensorManager::class.java)))
        val sensor = ShadowSensor.newInstance(Sensor.TYPE_GRAVITY)
        manager.addSensor(sensor)
        val haptics = PuzzleHapticsEngine(context)
        val feedback = FolioFeedback(haptics, null, true, false)
        val view = object : View(context) {
            var ticks = 0
            override fun performHapticFeedback(feedbackConstant: Int): Boolean {
                ticks++
                return true
            }
        }
        fun setSaving(enabled: Boolean) {
            power.setIsPowerSaveMode(enabled)
            context.sendBroadcast(Intent(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
            rule.waitForIdle()
        }
        fun assertListeners(expected: Int) = rule.runOnIdle {
            assertEquals(expected, manager.listeners.count { manager.hasListener(it, sensor) })
        }
        rule.setContent {
            LogicFolioTheme(ThemeMode.LIGHT, dynamicColor = false, reducedMotion = false, feedback = feedback) {
                Box(Modifier.fillMaxSize().wakeLightRig())
            }
        }
        assertListeners(0)
        rule.onRoot().performTouchInput { click() }
        assertListeners(1)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(5100))
        assertListeners(0)
        rule.onRoot().performTouchInput { click() }
        assertListeners(1)
        setSaving(true)
        assertListeners(0)
        rule.onRoot().performTouchInput { click() }
        assertListeners(0)
        assertEquals(false, feedback.hapticsEnabled)
        haptics.playMoveCommit(view, true)
        haptics.playDragTick(view, true)
        haptics.playSecondaryMark(view, true)
        haptics.playError(view, true)
        haptics.playMilestone(view, true)
        haptics.playSolved(view, true)
        assertEquals(0, view.ticks)
        setSaving(false)
        assertListeners(0)
        rule.onRoot().performTouchInput { click() }
        assertListeners(1)
        assertEquals(true, feedback.hapticsEnabled)
        haptics.playMoveCommit(view, true)
        assertEquals(1, view.ticks)
    }

    @Test
    fun listenOnlyWhileStartedAndMotionIsEnabled() {
        val manager = shadowOf(requireNotNull(rule.activity.getSystemService(SensorManager::class.java)))
        val sensor = ShadowSensor.newInstance(Sensor.TYPE_GAME_ROTATION_VECTOR)
        manager.addSensor(sensor)
        fun listenerCount() = manager.listeners.count { manager.hasListener(it, sensor) }

        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }
        var reducedMotion by mutableStateOf(true)
        rule.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        rule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                LogicFolioTheme(ThemeMode.LIGHT, dynamicColor = false, reducedMotion = reducedMotion) {
                    Box(Modifier.fillMaxSize().wakeLightRig())
                }
            }
        }
        rule.runOnIdle {
            assertEquals(0, listenerCount())
            reducedMotion = false
        }
        rule.runOnIdle { assertEquals(0, listenerCount()) }
        rule.onRoot().performTouchInput { click() }
        rule.runOnIdle {
            assertEquals(1, listenerCount())
            owner.lifecycle.currentState = Lifecycle.State.CREATED
            assertEquals(0, listenerCount())
            owner.lifecycle.currentState = Lifecycle.State.RESUMED
            assertEquals(0, listenerCount())
        }
        rule.onRoot().performTouchInput { click() }
        rule.runOnIdle {
            assertEquals(1, listenerCount())
            reducedMotion = true
        }
        rule.runOnIdle { assertEquals(0, listenerCount()) }
    }

    @Test
    fun removingTheTopSheetStopsItsSensorEvenWithLitKeysUnderneath() {
        val manager = shadowOf(requireNotNull(rule.activity.getSystemService(SensorManager::class.java)))
        val sensor = ShadowSensor.newInstance(Sensor.TYPE_GRAVITY)
        manager.addSensor(sensor)
        var show by mutableStateOf(false)
        rule.setContent {
            LogicFolioTheme(ThemeMode.LIGHT, dynamicColor = false, reducedMotion = false) {
                FolioSheetHost {
                    Box(Modifier.fillMaxSize().wakeLightRig())
                    if (show) FolioSheet(onDismiss = { show = false }) {
                        Box(Modifier.height(96.dp).fillMaxSize().testTag("litKey").wakeLightRig())
                    }
                }
            }
        }
        fun assertListeners(expected: Int) = rule.runOnIdle {
            assertEquals(expected, manager.listeners.count { manager.hasListener(it, sensor) })
        }
        rule.onRoot().performTouchInput { click() }
        assertListeners(1)
        rule.runOnIdle { show = true }
        assertListeners(0)
        rule.onNodeWithTag("litKey").performTouchInput { click() }
        assertListeners(1)
        rule.runOnIdle { show = false }
        assertListeners(0)
    }

    @Test
    fun systemMotionSettingControlsTheSensorWithoutRecreatingTheActivity() {
        val manager = shadowOf(requireNotNull(rule.activity.getSystemService(SensorManager::class.java)))
        val sensor = ShadowSensor.newInstance(Sensor.TYPE_GRAVITY)
        manager.addSensor(sensor)
        val resolver = rule.activity.contentResolver
        val key = Settings.Global.ANIMATOR_DURATION_SCALE
        val previous = Settings.Global.getString(resolver, key)
        try {
            Settings.Global.putFloat(resolver, key, 0f)
            rule.setContent {
                LogicFolioTheme(ThemeMode.LIGHT, dynamicColor = false, reducedMotion = false) {
                    Box(Modifier.fillMaxSize().wakeLightRig())
                }
            }
            fun assertListeners(expected: Int) = rule.runOnIdle {
                assertEquals(expected, manager.listeners.count { manager.hasListener(it, sensor) })
            }
            assertListeners(0)
            for (scale in listOf(1f, 0f, 1f)) {
                Settings.Global.putFloat(resolver, key, scale)
                resolver.notifyChange(Settings.Global.getUriFor(key), null)
                assertListeners(0)
                rule.onRoot().performTouchInput { click() }
                assertListeners(if (scale == 0f) 0 else 1)
            }
            val scenario = rule.activityRule.scenario
            scenario.moveToState(Lifecycle.State.CREATED)
            assertListeners(0)
            Settings.Global.putFloat(resolver, key, 0f)
            scenario.moveToState(Lifecycle.State.RESUMED)
            assertListeners(0)
        } finally {
            Settings.Global.putString(resolver, key, previous)
        }
    }

    @Test
    fun disablingMotionWhileStoppedDoesNotStartTheSensorEvenForOneFrame() {
        val manager = shadowOf(requireNotNull(rule.activity.getSystemService(SensorManager::class.java)))
        val sensor = ShadowSensor.newInstance(Sensor.TYPE_GAME_ROTATION_VECTOR)
        manager.addSensor(sensor)
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }
        val resolver = rule.activity.contentResolver
        val key = Settings.Global.ANIMATOR_DURATION_SCALE
        val previous = Settings.Global.getString(resolver, key)
        fun listenerCount() = manager.listeners.count { manager.hasListener(it, sensor) }

        try {
            Settings.Global.putFloat(resolver, key, 1f)
            rule.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
            rule.setContent {
                CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                    LogicFolioTheme(ThemeMode.LIGHT, dynamicColor = false, reducedMotion = false) {
                        Box(Modifier.fillMaxSize().wakeLightRig())
                    }
                }
            }
            rule.onRoot().performTouchInput { click() }
            rule.runOnIdle {
                assertEquals(1, listenerCount())
                owner.lifecycle.currentState = Lifecycle.State.CREATED
            }
            rule.runOnIdle {
                assertEquals(0, listenerCount())
                Settings.Global.putFloat(resolver, key, 0f)
                owner.lifecycle.currentState = Lifecycle.State.RESUMED
                // Check before recomposition can remove a stale registration.
                assertEquals(0, listenerCount())
            }
            rule.runOnIdle { assertEquals(0, listenerCount()) }
        } finally {
            Settings.Global.putString(resolver, key, previous)
        }
    }
}
