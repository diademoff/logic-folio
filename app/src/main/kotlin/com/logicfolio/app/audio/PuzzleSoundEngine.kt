package com.logicfolio.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import androidx.compose.runtime.Stable
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Zero-asset procedural tactile audio synthesizer: crisp mechanical key-down/key-up clicks,
 * toggle switches, warm board clicks, pentatonic combo chimes, soft conflict thud, and victory chord.
 */
@Stable
class PuzzleSoundEngine(private val appContext: Context) {

    private val lock = Any()
    @Volatile private var pool: SoundPool? = null
    @Volatile private var released = false
    @Volatile private var ready = false
    private var warming = false
    private val sampleRate: Int = resolveNativeSampleRate(appContext)
    private var clickId = 0
    private var secondaryId = 0
    private var rotateId = 0
    private var errorId = 0
    private var winId = 0
    private var mechDownId = 0
    private var mechUpId = 0
    private var switchId = 0
    private val comboIds = IntArray(6)

    private var lastMoveMs = 0L
    private var comboStep = 0
    private var jitterTick = 0

    internal val activeSampleRate: Int get() = sampleRate
    internal val isReady: Boolean get() = ready && pool != null

    fun warmUpOffMainThread() {
        synchronized(lock) {
            if (released || warming || pool != null) return
            warming = true
        }
        var pending: SoundPool? = null
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val sp = SoundPool.Builder()
                .setMaxStreams(8)
                .setAudioAttributes(attrs)
                .build()
            pending = sp
            val expectedClips = 14
            val completed = AtomicInteger(0)
            val succeeded = AtomicInteger(0)
            sp.setOnLoadCompleteListener { _, _, status ->
                if (status == 0) succeeded.incrementAndGet()
                if (!released && completed.incrementAndGet() >= expectedClips && succeeded.get() > 0) {
                    ready = true
                }
            }

            val dir = File(appContext.cacheDir, "folio_sfx_v3_$sampleRate").apply { mkdirs() }
            clickId = loadSynth(sp, File(dir, "click.wav"), synthWoodClick(500f, 195f, 46))
            secondaryId = loadSynth(sp, File(dir, "sec.wav"), synthWoodClick(880f, 520f, 34))
            rotateId = loadSynth(sp, File(dir, "rot.wav"), synthSweep(340f, 540f, 54))
            errorId = loadSynth(sp, File(dir, "err.wav"), synthWoodClick(165f, 95f, 92))
            winId = loadSynth(sp, File(dir, "win.wav"), synthWinArpeggio())
            mechDownId = loadSynth(sp, File(dir, "mdown.wav"), synthMechKey(1350f, 420f, 30, sharp = true))
            mechUpId = loadSynth(sp, File(dir, "mup.wav"), synthMechKey(1780f, 760f, 22, sharp = false))
            switchId = loadSynth(sp, File(dir, "sw.wav"), synthToggleSwitch())

            val pentatonic = floatArrayOf(523.25f, 587.33f, 659.25f, 783.99f, 880.00f, 1046.50f)
            for (i in pentatonic.indices) {
                comboIds[i] = loadSynth(sp, File(dir, "c$i.wav"), synthChime(pentatonic[i], 76))
            }
            // Publish all sample IDs together. Never make release wait for synthesis or disk I/O.
            synchronized(lock) {
                if (!released) {
                    pool = sp
                    pending = null
                }
            }
        } catch (_: Exception) {
            // Play stays available if audio initialization or cache writes fail.
        } finally {
            synchronized(lock) { warming = false }
            pending?.release()
        }
    }

    private fun nextJitter(): Float {
        jitterTick = (jitterTick + 1) % 5
        return 0.985f + jitterTick * 0.0075f
    }

    internal val currentComboStep: Int get() = comboStep

    fun resetCombo() {
        comboStep = 0
        lastMoveMs = 0L
    }

    fun onPause() {
        pool?.autoPause()
    }

    fun onResume() {
        pool?.autoResume()
    }

    fun playKeyDown(enabled: Boolean) {
        if (!enabled || !ready) return
        val sp = pool ?: return
        if (mechDownId != 0) sp.play(mechDownId, 0.42f, 0.42f, 1, 0, nextJitter())
    }

    fun playKeyUp(enabled: Boolean) {
        if (!enabled || !ready) return
        val sp = pool ?: return
        if (mechUpId != 0) sp.play(mechUpId, 0.24f, 0.24f, 0, 0, 1.03f * nextJitter())
    }

    fun playSwitchToggle(enabled: Boolean, on: Boolean) {
        if (!enabled || !ready) return
        val sp = pool ?: return
        if (switchId != 0) sp.play(switchId, 0.40f, 0.40f, 1, 0, if (on) 1.08f else 0.92f)
    }

    fun playMove(enabled: Boolean, isRotate: Boolean = false): Int {
        val now = android.os.SystemClock.uptimeMillis()
        comboStep = if (lastMoveMs > 0L && now - lastMoveMs < 1800L) (comboStep + 1).coerceAtMost(comboIds.lastIndex) else 0
        lastMoveMs = now
        if (!enabled || !ready) return comboStep
        val sp = pool ?: return comboStep
        val baseId = if (isRotate) rotateId else clickId
        if (baseId != 0) sp.play(baseId, 0.38f, 0.38f, 1, 0, (0.96f + comboStep * 0.022f) * nextJitter())
        if (comboStep >= 2) {
            val cid = comboIds[comboStep]
            if (cid != 0) sp.play(cid, 0.14f, 0.14f, 0, 0, 1.0f)
        }
        return comboStep
    }

    fun playSecondary(enabled: Boolean) {
        if (!enabled || !ready) return
        val sp = pool ?: return
        if (secondaryId != 0) sp.play(secondaryId, 0.32f, 0.32f, 1, 0, nextJitter())
    }

    fun playError(enabled: Boolean) {
        resetCombo()
        if (!enabled || !ready) return
        val sp = pool ?: return
        if (errorId != 0) sp.play(errorId, 0.38f, 0.38f, 1, 0, 1.0f)
    }

    fun playSolved(enabled: Boolean) {
        resetCombo()
        if (!enabled || !ready) return
        val sp = pool ?: return
        if (winId != 0) sp.play(winId, 0.46f, 0.46f, 2, 0, 1.0f)
    }

    fun release() {
        val active = synchronized(lock) {
            released = true
            ready = false
            pool.also { pool = null }
        }
        active?.release()
    }

    private fun loadSynth(sp: SoundPool, file: File, samples: ShortArray): Int {
        if (released) return 0
        val bytes = 44L + samples.size * 2L
        if (file.length() != bytes) {
            // A replacement activity can load this same clip while the first one shuts down.
            val temp = File.createTempFile("clip", ".tmp", file.parentFile)
            try {
                writeWav(temp, samples)
                check(temp.renameTo(file) || file.length() == bytes)
            } finally {
                temp.delete()
            }
        }
        return sp.load(file.absolutePath, 1)
    }

    private fun synthMechKey(fHigh: Float, fLow: Float, ms: Int, sharp: Boolean): ShortArray {
        val count = (sampleRate * ms) / 1000
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toFloat() / count
            val freq = fLow + (fHigh - fLow) * exp(-t * 14f)
            phase += 2.0 * PI * freq / sampleRate
            val snap = if (sharp && i < 16) sin(i * 1.4).toFloat() * (1f - i / 16f) * 0.55f else 0f
            val env = exp(-t * 11f) * (1f - exp(-t * 120f))
            val body = (sin(phase).toFloat() + 0.35f * sin(phase * 2.1).toFloat()) * env + snap
            out[i] = (body * 24500f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthToggleSwitch(): ShortArray {
        val count = (sampleRate * 54) / 1000
        val out = ShortArray(count)
        val half = count / 2
        for (i in 0 until count) {
            val t1 = i.toFloat() / half
            val a = if (i < half) sin(2.0 * PI * 720.0 * i / sampleRate).toFloat() * exp(-t1 * 12f) else 0f
            val b = if (i >= half) {
                val t2 = (i - half).toFloat() / half
                sin(2.0 * PI * 1180.0 * (i - half) / sampleRate).toFloat() * exp(-t2 * 10f)
            } else 0f
            out[i] = ((a * 0.65f + b * 0.9f) * 23000f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthWoodClick(fStart: Float, fEnd: Float, ms: Int): ShortArray {
        val count = (sampleRate * ms) / 1000
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toFloat() / count
            val freq = fStart + (fEnd - fStart) * t
            phase += 2.0 * PI * freq / sampleRate
            val env = exp(-t * 9.5f) * (1f - exp(-t * 85f))
            val body = sin(phase).toFloat() + 0.22f * sin(phase * 2.7).toFloat()
            out[i] = (body * env * 22500f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthSweep(fStart: Float, fEnd: Float, ms: Int): ShortArray {
        val count = (sampleRate * ms) / 1000
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toFloat() / count
            val freq = fStart + (fEnd - fStart) * (t * (2f - t))
            phase += 2.0 * PI * freq / sampleRate
            val env = sin(t * PI).toFloat() * exp(-t * 3.5f)
            out[i] = (sin(phase).toFloat() * env * 20000f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthChime(freq: Float, ms: Int): ShortArray {
        val count = (sampleRate * ms) / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toFloat() / count
            val env = exp(-t * 6.5f) * (1f - exp(-t * 60f))
            val s = sin(2.0 * PI * freq * i / sampleRate).toFloat()
            out[i] = (s * env * 18500f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthWinArpeggio(): ShortArray {
        val notes = floatArrayOf(523.25f, 659.25f, 783.99f, 1046.50f, 1318.51f)
        val totalMs = 520
        val count = (sampleRate * totalMs) / 1000
        val out = ShortArray(count)
        val stepSamples = (sampleRate * 64) / 1000
        for (i in 0 until count) {
            var mix = 0f
            for (n in notes.indices) {
                val start = n * stepSamples
                if (i >= start) {
                    val localT = (i - start).toFloat() / (sampleRate * 0.26f)
                    if (localT < 1.8f) {
                        val env = exp(-localT * 4.2f) * (1f - exp(-localT * 55f))
                        mix += sin(2.0 * PI * notes[n] * (i - start) / sampleRate).toFloat() * env
                    }
                }
            }
            out[i] = (mix * 9200f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun writeWav(file: File, pcm: ShortArray) {
        val dataBytes = pcm.size * 2
        val buf = ByteBuffer.allocate(44 + dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray())
        buf.putInt(36 + dataBytes)
        buf.put("WAVE".toByteArray())
        buf.put("fmt ".toByteArray())
        buf.putInt(16)
        buf.putShort(1)
        buf.putShort(1)
        buf.putInt(sampleRate)
        buf.putInt(sampleRate * 2)
        buf.putShort(2)
        buf.putShort(16)
        buf.put("data".toByteArray())
        buf.putInt(dataBytes)
        for (s in pcm) buf.putShort(s)
        FileOutputStream(file).use { it.write(buf.array()) }
    }

    private companion object {
        const val DEFAULT_SAMPLE_RATE = 48000

        fun resolveNativeSampleRate(context: Context): Int {
            val am = context.getSystemService(AudioManager::class.java)
            val raw = am?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
            return if (raw != null && raw in 16000..96000) raw else DEFAULT_SAMPLE_RATE
        }
    }
}
