package com.logicfolio.app.motion

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlin.math.sqrt

// Small deadzone on the unit sphere suppresses stationary jitter while keeping slow tilts smooth.
private const val MIN_LIGHT_SHIFT = 0.004f
private const val SENSOR_DEADZONE = 0.018f
private const val IDLE_MS = 5_000L

/**
 * Shared live 3D light direction driven by the device gyroscope (`TYPE_GAME_ROTATION_VECTOR`
 * with `TYPE_GRAVITY` fallback). Consumed by AGSL bevel shaders so specular highlights travel
 * coherently across the entire screen as the user tilts their phone.
 */
@Stable
class LightRigState {
    var x by mutableFloatStateOf(-0.28f)
        internal set
    var y by mutableFloatStateOf(-0.46f)
        internal set
    var z by mutableFloatStateOf(0.84f)
        internal set
    internal var onInteraction: (() -> Unit)? = null
    internal var onUnused: (() -> Unit)? = null
    private var litControls = 0

    internal fun attach() { litControls++ }

    internal fun detach() {
        if (--litControls == 0) onUnused?.invoke()
    }

    private var tiltX = 0f
    private var tiltY = 0f

    internal fun updateTarget(nx: Float, ny: Float) {
        val alpha = 0.14f
        tiltX += (nx.coerceIn(-1f, 1f) - tiltX) * alpha
        tiltY += (ny.coerceIn(-1f, 1f) - tiltY) * alpha
        val lx = (-0.26f + tiltX * 0.55f).coerceIn(-0.82f, 0.82f)
        val ly = (-0.44f + tiltY * 0.45f).coerceIn(-0.82f, 0.45f)
        val lz = 0.86f
        val inv = 1f / sqrt(lx * lx + ly * ly + lz * lz).coerceAtLeast(1e-4f)
        // Keep filtering small movements, but only redraw after a visible change
        // from the last published direction (about 0.3 degrees on the unit sphere).
        val dx = lx * inv - x
        val dy = ly * inv - y
        val dz = lz * inv - z
        if (dx * dx + dy * dy + dz * dz < MIN_LIGHT_SHIFT * MIN_LIGHT_SHIFT) return
        x = lx * inv
        y = ly * inv
        z = lz * inv
    }
}

val LocalLightRig = staticCompositionLocalOf { LightRigState() }

/** Observe touches before nested controls consume them, without taking ownership of a gesture. */
@Composable
internal fun Modifier.wakeLightRig(): Modifier {
    val rig = LocalLightRig.current
    DisposableEffect(rig) {
        rig.attach()
        onDispose { rig.detach() }
    }
    return pointerInput(rig) {
        awaitPointerEventScope {
            while (true) {
                val changes = awaitPointerEvent(PointerEventPass.Initial).changes
                if (changes.isNotEmpty() && changes[0].pressed) rig.onInteraction?.invoke()
            }
        }
    }
}

@Composable
internal fun rememberGyroLightRig(reducedMotion: State<Boolean>, powerSaving: State<Boolean>): LightRigState {
    val context = LocalContext.current
    val disabled = reducedMotion.value || powerSaving.value
    val rig = remember(disabled) { LightRigState() }
    if (disabled) return rig

    LifecycleStartEffect(context, reducedMotion, powerSaving) {
        // The system preferences can change while the activity is stopped.
        if (reducedMotion.value || powerSaving.value) return@LifecycleStartEffect onStopOrDispose {}
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            ?: return@LifecycleStartEffect onStopOrDispose {}
        val sensor = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sm.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: return@LifecycleStartEffect onStopOrDispose {}

        val source = LightSource(sm, sensor, rig)
        // A visible screen alone is not a request for sensor samples.
        rig.onUnused = source::stop
        rig.onInteraction = source::touch
        onStopOrDispose {
            rig.onInteraction = null
            rig.onUnused = null
            source.stop()
        }
    }
    return rig
}

/** One deadline, even when the sensor sends no samples. All callbacks run on the main looper. */
private class LightSource(
    private val manager: SensorManager,
    private val sensor: Sensor,
    private val rig: LightRigState,
) : SensorEventListener, Runnable {
    private val handler = Handler(Looper.getMainLooper())
    private val wake = Runnable { start() }
    private val matrix = FloatArray(9)
    private var listening = false
    private var queued = false
    private var lastActive = 0L
    private var baseX = Float.NaN
    private var baseY = 0f
    private var lastX = 0f
    private var lastY = 0f

    fun touch() {
        lastActive = SystemClock.uptimeMillis()
        if (!listening && !queued) {
            // Keep sensor registration off the initial input dispatch.
            queued = handler.post(wake)
        }
    }

    fun start() {
        queued = false
        if (listening) return
        baseX = Float.NaN
        lastActive = SystemClock.uptimeMillis()
        listening = manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
        if (listening) handler.postDelayed(this, IDLE_MS)
    }

    fun stop() {
        handler.removeCallbacks(wake)
        handler.removeCallbacks(this)
        queued = false
        if (listening) manager.unregisterListener(this)
        listening = false
    }

    override fun run() {
        val remaining = lastActive + IDLE_MS - SystemClock.uptimeMillis()
        if (remaining > 0) handler.postDelayed(this, remaining) else stop()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!listening) return
        // Project gravity onto the screen axes. This also avoids the roll angle's +/- pi seam.
        val x: Float
        val y: Float
        if (event.sensor.type == Sensor.TYPE_GAME_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(matrix, event.values)
            x = -matrix[6]
            y = -matrix[7]
        } else {
            x = -event.values[0] / SensorManager.GRAVITY_EARTH
            y = -event.values[1] / SensorManager.GRAVITY_EARTH
        }
        if (baseX.isNaN()) {
            baseX = x
            baseY = y
            lastX = x
            lastY = y
        }

        // Compare to the last significant sample rather than to the drifting light baseline.
        // Small deliberate movements accumulate. Holding a fixed tilt cannot keep the sensor awake.
        val dx = x - lastX
        val dy = y - lastY
        if (dx * dx + dy * dy > SENSOR_DEADZONE * SENSOR_DEADZONE) {
            lastX = x
            lastY = y
            lastActive = SystemClock.uptimeMillis()
        }
        val tiltX = x - baseX
        val tiltY = y - baseY
        baseX += tiltX * 0.012f
        baseY += tiltY * 0.012f
        if (tiltX * tiltX + tiltY * tiltY < SENSOR_DEADZONE * SENSOR_DEADZONE) {
            rig.updateTarget(0f, 0f)
        } else {
            rig.updateTarget(tiltX * 1.8f, tiltY * 1.8f)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
