package com.logicfolio.app.ui

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.logicfolio.app.theme.FolioMotion
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class SheetLanding(val dismiss: Boolean, val velocity: Float, val stiffness: Float)

/** Positions and velocities are in sheet heights, including on a partially expanded keyboard. */
internal fun sheetLanding(offset: Float, velocity: Float): SheetLanding {
    val v = velocity.coerceIn(-4.5f, 4.5f)
    val dismiss = if (abs(v) > 1.4f) v > 0f else offset + v * 0.14f > 0.38f
    val remaining = (if (dismiss) 1f else 0f) - offset
    val toward = if (remaining > 0f || (remaining == 0f && dismiss)) v else -v
    val omega = (toward / abs(remaining).coerceAtLeast(0.01f)).coerceIn(15.5f, 42f)
    return SheetLanding(dismiss, v, omega * omega)
}

internal fun dragSheet(offset: Float, delta: Float, reach: Float): Float {
    // Undo resistance before integrating the next sample. Damping each delta loses slow pulls.
    val raw = if (offset >= 0f || reach <= 0f) offset
        else offset / (0.55f * (1f + offset / reach).coerceAtLeast(0.0001f))
    val next = raw + delta
    return if (next < 0f) FolioMotion.rubberBand(next, reach) else next.coerceAtMost(1f)
}

internal class FolioSheetMotion(
    private val frame: FolioSheetState.Frame,
    private val scope: CoroutineScope,
    private val reducedMotion: () -> Boolean,
) {
    private var job: Job? = null
    var exiting = false
        private set
    var running by mutableStateOf(false)
        private set
    var opened by mutableStateOf(false)
        private set

    fun stop() {
        if (!exiting) {
            job?.cancel()
            running = false
        }
    }

    fun open(landing: SheetLanding? = null) {
        if (!exiting) run(0f, landing) { opened = true }
    }

    fun exit(landing: SheetLanding?, onGone: () -> Unit) {
        if (exiting) return
        exiting = true
        frame.closing = true
        run(1f, landing, onGone)
    }

    private fun run(target: Float, landing: SheetLanding?, onEnd: () -> Unit) {
        job?.cancel()
        if (reducedMotion()) {
            frame.offset = target
            running = false
            onEnd()
            return
        }
        val spec: SpringSpec<Float> = when {
            landing != null -> spring(1f, landing.stiffness, 0.0005f)
            exiting -> FolioMotion.sheetClose
            else -> FolioMotion.sheetOpen
        }
        running = true
        job = scope.launch {
            animate(frame.offset, target, landing?.velocity ?: 0f, spec) { value, _ ->
                frame.offset = value
                if (!exiting && !opened && value <= 0.04f) opened = true
            }
            frame.offset = target
            running = false
            onEnd()
        }
    }
}
