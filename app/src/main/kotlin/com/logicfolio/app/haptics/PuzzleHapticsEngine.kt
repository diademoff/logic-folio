package com.logicfolio.app.haptics

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Stable

/**
 * App-scoped tactile haptics engine warmed once off the main thread.
 *
 * Uses zero-permission [View.performHapticFeedback] on API 26–32 and pre-composed
 * [VibrationEffect.Composition] with [VibrationAttributes.USAGE_TOUCH] on API 33+,
 * avoiding per-tap Binder IPC and allocations while respecting OS touch-haptic settings.
 */
@Stable
class PuzzleHapticsEngine(appContext: Context) {

    @Volatile internal var powerSaving = appContext.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true

    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            null
        }

    @Volatile
    private var cached: CachedEffects? = null

    fun warmUpOffMainThread() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && cached == null) {
            val v = vibrator ?: return
            if (v.hasVibrator()) {
                cached = buildEffectsApi33(v)
            }
        }
    }

    fun playMoveCommit(view: View, enabled: Boolean) {
        if (!enabled || powerSaving) return
        val c = cached
        val v = vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && v != null && c?.commit != null) {
            vibrateApi33(v, c.commit, c.attrs)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.GESTURE_END)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        }
    }

    fun playDragTick(view: View, enabled: Boolean) {
        if (!enabled || powerSaving) return
        val c = cached
        val v = vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && v != null && c?.tick != null) {
            vibrateApi33(v, c.tick, c.attrs)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    fun playSecondaryMark(view: View, enabled: Boolean) {
        if (!enabled || powerSaving) return
        val c = cached
        val v = vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && v != null && c?.secondary != null) {
            vibrateApi33(v, c.secondary, c.attrs)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.GESTURE_START)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    fun playError(view: View, enabled: Boolean) {
        if (!enabled || powerSaving) return
        val c = cached
        val v = vibrator
        // Calm, non-punishing tactile feedback on invalid input or mine hit.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && v != null && c?.error != null) {
            vibrateApi33(v, c.error, c.attrs)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    fun playMilestone(view: View, enabled: Boolean) {
        if (!enabled || powerSaving) return
        val c = cached
        val v = vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && v != null && c?.milestone != null) {
            vibrateApi33(v, c.milestone, c.attrs)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        }
    }

    fun playSolved(view: View, enabled: Boolean) {
        if (!enabled || powerSaving) return
        val c = cached
        val v = vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && v != null && c?.solved != null) {
            vibrateApi33(v, c.solved, c.attrs)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        }
    }

    private class CachedEffects(
        val attrs: Any,
        val commit: VibrationEffect?,
        val tick: VibrationEffect?,
        val secondary: VibrationEffect?,
        val error: VibrationEffect?,
        val milestone: VibrationEffect?,
        val solved: VibrationEffect?,
    )

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun vibrateApi33(v: Vibrator, effect: VibrationEffect, attrs: Any) {
        v.vibrate(effect, attrs as VibrationAttributes)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun buildEffectsApi33(v: Vibrator): CachedEffects {
        val sup = v.arePrimitivesSupported(
            VibrationEffect.Composition.PRIMITIVE_CLICK,
            VibrationEffect.Composition.PRIMITIVE_TICK,
            VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
            VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
        )
        val hasClick = sup.getOrElse(0) { false }
        val hasTick = sup.getOrElse(1) { false }
        val hasLowTick = sup.getOrElse(2) { false }
        val hasRise = sup.getOrElse(3) { false }

        return CachedEffects(
            attrs = VibrationAttributes.Builder().setUsage(VibrationAttributes.USAGE_TOUCH).build(),
            commit = if (hasClick) VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.7f).compose() else null,
            tick = when {
                hasLowTick -> VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.35f).compose()
                hasTick -> VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.3f).compose()
                else -> null
            },
            secondary = if (hasTick) VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.5f).compose() else null,
            error = when {
                hasLowTick -> VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.20f).compose()
                hasTick -> VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.18f).compose()
                else -> null
            },
            milestone = when {
                hasTick && hasClick -> VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.45f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.55f, 44).compose()
                hasClick -> VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.55f).compose()
                else -> null
            },
            solved = if (hasRise && hasClick) VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.72f)
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.95f, 58)
                .compose() else null,
        )
    }
}
