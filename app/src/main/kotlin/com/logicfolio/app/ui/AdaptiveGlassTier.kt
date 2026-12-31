package com.logicfolio.app.ui

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.LifecycleResumeEffect

/**
 * Observe actual window frames. No animation clock or synthetic draws are needed at rest.
 * Keep the result across configuration changes and honor explicit diagnostic overrides.
 */
@Composable
internal fun rememberAdaptiveGlassTier(window: Window, override: GlassTierOverride): GlassTierOverride {
    if (override != GlassTierOverride.AUTO || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return override
    val view = LocalView.current
    var useLightTier by rememberSaveable { mutableStateOf<Boolean?>(null) }
    if (useLightTier == null) {
        LifecycleResumeEffect(window, view) {
            if (!view.isHardwareAccelerated) return@LifecycleResumeEffect onPauseOrDispose {}
            val sample = FrameSample(view.display?.refreshRate ?: 60f)
            val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
                if (useLightTier == null) {
                    val result = sample.record(
                        metrics.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP),
                        metrics.getMetric(FrameMetrics.TOTAL_DURATION),
                    )
                    if (result != null) useLightTier = result
                }
            }
            window.addOnFrameMetricsAvailableListener(listener, Handler(Looper.getMainLooper()))
            onPauseOrDispose { window.removeOnFrameMetricsAvailableListener(listener) }
        }
    }
    return if (useLightTier == true) GlassTierOverride.T_C else override
}

internal class FrameSample(refreshRate: Float) {
    private val budget = 1_000_000_000.0 / (refreshRate.takeIf { it > 0f } ?: 60f)
    private var start = -1L
    private var previous = 0L
    private var previousDuration = 0L
    private var total = 0L
    private var slow = 0
    private var count = 0

    /** Returns null until twenty active intervals have been observed after warmup. */
    fun record(vsync: Long, duration: Long): Boolean? {
        if (vsync < 0L) return null
        if (start < 0L) start = vsync
        val interval = vsync - previous
        val idle = interval > previousDuration + budget * 2.5
        previous = vsync
        previousDuration = duration.coerceAtLeast(0L)
        if (interval <= 0L || idle || vsync - interval - start < 400_000_000L) return null
        total += interval
        if (interval > budget * 1.5) slow++
        if (++count < 20) return null
        return slow * 5 > count || total > budget * 1.3 * count
    }
}
