package com.logicfolio.app.motion

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlin.math.sqrt

// Small deadzone on the unit sphere suppresses stationary jitter while keeping slow tilts smooth.
private const val MIN_LIGHT_SHIFT = 0.004f
private const val SENSOR_DEADZONE_RAD = 0.018f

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

@Composable
fun rememberGyroLightRig(reducedMotion: State<Boolean>): LightRigState {
    val context = LocalContext.current
    val disabled = reducedMotion.value
    val rig = remember(disabled) { LightRigState() }
    if (disabled) return rig

    LifecycleStartEffect(context, reducedMotion) {
        // The theme refreshes this setting on start, before the next composition.
        if (reducedMotion.value) return@LifecycleStartEffect onStopOrDispose {}
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            ?: return@LifecycleStartEffect onStopOrDispose {}
        val rotSensor = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sm.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: return@LifecycleStartEffect onStopOrDispose {}

        val rotMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        var basePitch: Float? = null
        var baseRoll: Float? = null

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_GAME_ROTATION_VECTOR) {
                    SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                    SensorManager.getOrientation(rotMatrix, orientation)
                    val pitch = orientation[1]
                    val roll = orientation[2]
                    if (basePitch == null) {
                        basePitch = pitch
                        baseRoll = roll
                    }
                    val rawDp = pitch - (basePitch ?: pitch)
                    val rawDr = roll - (baseRoll ?: roll)
                    // Slowly drift baseline so holding phone at a new angle re-centers gently
                    basePitch = (basePitch ?: pitch) + rawDp * 0.008f
                    baseRoll = (baseRoll ?: roll) + rawDr * 0.008f
                    if (rawDp * rawDp + rawDr * rawDr < SENSOR_DEADZONE_RAD * SENSOR_DEADZONE_RAD) return
                    rig.updateTarget(rawDr * 1.8f, rawDp * 1.8f)
                } else {
                    val gx = (event.values[0] / 9.81f).coerceIn(-1f, 1f)
                    val gy = ((event.values[1] - 5.5f) / 9.81f).coerceIn(-1f, 1f)
                    if (gx * gx + gy * gy < SENSOR_DEADZONE_RAD * SENSOR_DEADZONE_RAD) return
                    rig.updateTarget(-gx, gy)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        sm.registerListener(listener, rotSensor, SensorManager.SENSOR_DELAY_GAME)
        onStopOrDispose { sm.unregisterListener(listener) }
    }
    return rig
}
