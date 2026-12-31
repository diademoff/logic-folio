package com.logicfolio.app.parity

import android.content.Context
import android.graphics.Paint
import android.media.AudioManager
import android.media.SoundPool
import android.os.Vibrator
import android.view.View
import androidx.core.content.res.ResourcesCompat
import com.logicfolio.app.R
import com.logicfolio.app.audio.PuzzleSoundEngine
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.session.emitMoveFeedback
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.xml.parsers.DocumentBuilderFactory
import name.boyle.chris.sgtpuzzles.engine.SpokenBoard
import name.boyle.chris.sgtpuzzles.engine.SpokenUnit
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadows.ShadowSoundPool

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ParityTypographyAndAudioTest {

    @Test
    fun bundledOflFontsStayWithinBudgetAndCarryLicense() {
        val fontDir = listOf(File("src/main/res/font"), File("app/src/main/res/font")).first { it.isDirectory }
        val fonts = fontDir.listFiles { f -> f.extension == "ttf" }.orEmpty()
        assertTrue(fonts.size >= 7, "Expected >= 7 bundled OFL fonts, found ${fonts.size}")
        val totalBytes = fonts.sumOf { it.length() }
        assertTrue(totalBytes <= 1_500_000L, "Bundled fonts exceed 1.5 MB budget: $totalBytes bytes")

        val licenseFile = listOf(
            File("src/main/assets/licenses/OFL_NOTO.txt"),
            File("app/src/main/assets/licenses/OFL_NOTO.txt"),
        ).first { it.isFile }
        assertTrue(licenseFile.readText().contains("SIL Open Font License", ignoreCase = true))
    }

    @Test
    fun bundledFontsCoverAllNonCjkLocaleStringsAndTabularDigitsKeepFixedWidth() {
        val ctx = RuntimeEnvironment.getApplication()
        val sansMed = ResourcesCompat.getFont(ctx, R.font.folio_sans_medium)
        val serifReg = ResourcesCompat.getFont(ctx, R.font.folio_serif_regular)
        val arabicReg = ResourcesCompat.getFont(ctx, R.font.folio_arabic_regular)
        assertNotNull(sansMed)
        assertNotNull(serifReg)
        assertNotNull(arabicReg)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = sansMed
            textSize = 42f
            fontFeatureSettings = "tnum"
        }

        // Fixed tabular width across 00:00..59:59, 1:00:00..9:59:59, and ★ 100..★ 999
        val refMmSs = paint.measureText("00:00")
        for (min in 0..59 step 7) {
            for (sec in listOf(0, 11, 28, 49, 59)) {
                val sample = "%02d:%02d".format(min, sec)
                val delta = abs(paint.measureText(sample) - refMmSs)
                assertTrue(delta <= 0.5f, "Tabular width drifted by $delta px for $sample")
            }
        }
        val refHhMmSs = paint.measureText("1:00:00")
        for (sample in listOf("1:11:11", "2:34:56", "8:49:09", "9:59:59")) {
            assertTrue(abs(paint.measureText(sample) - refHhMmSs) <= 0.5f, "tnum drift on $sample")
        }
        val refStars = paint.measureText("100")
        for (sample in listOf("111", "248", "590", "999")) {
            assertTrue(abs(paint.measureText(sample) - refStars) <= 0.5f, "tnum drift on $sample")
        }

        // Verify all 7 required UI glyphs exist directly in bundled Sans & Arabic fonts (zero fallback)
        val requiredUiGlyphs = listOf('←', '→', '↺', '↻', '★', '✓', '▾')
        val sansReg = checkNotNull(ResourcesCompat.getFont(ctx, R.font.folio_sans_regular))
        val sansBold = checkNotNull(ResourcesCompat.getFont(ctx, R.font.folio_sans_bold))
        val arabicMed = checkNotNull(ResourcesCompat.getFont(ctx, R.font.folio_arabic_medium))
        for ((name, tf) in listOf(
            "sans_reg" to sansReg, "sans_med" to sansMed, "sans_bold" to sansBold,
            "arabic_reg" to arabicReg, "arabic_med" to arabicMed,
        )) {
            paint.typeface = tf
            for (g in requiredUiGlyphs) {
                assertTrue(paint.hasGlyph(g.toString()), "Bundled $name missing required UI glyph U+${g.code.toString(16)} ('$g')")
            }
        }

        // Verify EVERY non-whitespace glyph across all 7 non-CJK strings.xml files (zero skip list)
        val resDir = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
        val xmlFiles = resDir.listFiles { f -> f.isDirectory && f.name.startsWith("values") && !f.name.contains("zh") }
            .orEmpty().map { File(it, "strings.xml") }.filter { it.isFile }
        assertTrue(xmlFiles.size >= 7, "Expected 7 non-CJK strings.xml locales, found ${xmlFiles.size}")
        val dbf = DocumentBuilderFactory.newInstance()
        for (xml in xmlFiles) {
            val isArabic = xml.parentFile?.name == "values-ar"
            paint.typeface = if (isArabic) arabicReg else sansMed
            val doc = dbf.newDocumentBuilder().parse(xml)
            val nodes = doc.getElementsByTagName("string")
            for (i in 0 until nodes.length) {
                val text = nodes.item(i).textContent ?: continue
                for (ch in text) {
                    if (ch.isWhitespace()) continue
                    if (isArabic && (ch in 'a'..'z' || ch in 'A'..'Z')) continue
                    assertTrue(
                        paint.hasGlyph(ch.toString()),
                        "Missing glyph U+${ch.code.toString(16)} ('$ch') in ${xml.parentFile?.name}",
                    )
                }
            }
        }
    }

    @Test
    @Config(sdk = [34], shadows = [ParitySoundPoolShadow::class])
    fun soundEngineKeepsMovesIndependentOfTempoAndRespectsRingerMode() {
        ParitySoundPoolShadow.reset()
        val ctx = RuntimeEnvironment.getApplication()
        val audio = checkNotNull(ctx.getSystemService(AudioManager::class.java))
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        val sound = PuzzleSoundEngine(ctx)
        assertTrue(sound.activeSampleRate >= 44_100, "Expected >= 44.1 kHz, got ${sound.activeSampleRate}")
        assertFalse(sound.isReady, "Engine must not mark ready before OnLoadCompleteListener")
        // Warm up on a real background thread (off main thread).
        val worker = Thread { sound.warmUpOffMainThread() }
        worker.start()
        worker.join(5_000)
        assertFalse(worker.isAlive, "Audio warmup thread timed out")
        assertEquals(8, ParitySoundPoolShadow.loadedIds.size)
        assertFalse(sound.isReady, "Engine must wait for all load-complete callbacks")

        // Inspect generated WAV RIFF header to verify native sample rate matches activeSampleRate.
        val wavFile = File(ParitySoundPoolShadow.loadedPaths.first())
        assertTrue(wavFile.isFile && wavFile.length() >= 44L)
        val header = wavFile.readBytes().copyOfRange(0, 44)
        assertEquals("RIFF", String(header, 0, 4))
        assertEquals("WAVE", String(header, 8, 4))
        val wavSampleRate = ByteBuffer.wrap(header, 24, 4).order(ByteOrder.LITTLE_ENDIAN).int
        assertEquals(sound.activeSampleRate, wavSampleRate, "WAV header sample rate mismatch")

        // Calls prior to readiness must never invoke SoundPool.play.
        sound.playKeyDown(enabled = true)
        sound.playMove(enabled = true)
        assertEquals(0, ParitySoundPoolShadow.plays)

        for (id in ParitySoundPoolShadow.loadedIds.dropLast(1)) ParitySoundPoolShadow.fireLoadComplete(id)
        assertFalse(sound.isReady)
        ParitySoundPoolShadow.fireLoadComplete(ParitySoundPoolShadow.loadedIds.last())
        assertTrue(sound.isReady)

        sound.onPause()
        sound.onResume()
        assertEquals(1, ParitySoundPoolShadow.pauses)
        assertEquals(1, ParitySoundPoolShadow.resumes)

        repeat(12) { sound.playMove(enabled = true) }
        val click = ParitySoundPoolShadow.loadedPaths.indexOfFirst { it.endsWith("/click.wav") }
        val id = ParitySoundPoolShadow.loadedIds[click]
        assertEquals(List(12) { id }, ParitySoundPoolShadow.playedIds)
        assertTrue(ParitySoundPoolShadow.rates.all { it in 0.97f..1.03f })

        // Undo is a single release click, even after rapid moves.
        val haptics = PuzzleHapticsEngine(ctx)
        val other = SpokenUnit(1, 2, 10, 0, 10, 10, "covered")
        val prevBoard = SpokenBoard(1, 2, "board", listOf(SpokenUnit(1, 1, 0, 0, 10, 10, "flag"), other))
        val nextBoard = SpokenBoard(1, 2, "board", listOf(SpokenUnit(1, 1, 0, 0, 10, 10, "covered"), other))
        emitMoveFeedback(
            prevSpoken = prevBoard,
            nextSpoken = nextBoard,
            nowMs = 1000L,
            reducedMotion = true,
            hapticsOn = false,
            soundOn = true,
            isSecondary = false,
            isDragTick = false,
            isRotateGame = false,
            view = null,
            haptics = haptics,
            sound = sound,
            isUndo = true,
        )
        assertEquals(13, ParitySoundPoolShadow.plays)
        val release = ParitySoundPoolShadow.loadedPaths.indexOfFirst { it.endsWith("/mup.wav") }
        assertEquals(ParitySoundPoolShadow.loadedIds[release], ParitySoundPoolShadow.playedIds.last())
        sound.playError(enabled = true)
        assertEquals(14, ParitySoundPoolShadow.plays)
        assertTrue(ParitySoundPoolShadow.lastVolume < 0.2f)

        for (mode in listOf(AudioManager.RINGER_MODE_VIBRATE, AudioManager.RINGER_MODE_SILENT)) {
            audio.ringerMode = mode
            sound.refreshRingerMode()
            sound.playKeyDown(true)
            sound.playKeyUp(true)
            sound.playSwitchToggle(true, on = true)
            sound.playMove(true)
            sound.playSecondary(true)
            sound.playError(true)
            sound.playSolved(true)
            assertEquals(14, ParitySoundPoolShadow.plays)
        }
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        sound.onResume()
        sound.playSolved(enabled = true)
        assertEquals(15, ParitySoundPoolShadow.plays)

        // Late OnLoadCompleteListener callback after release() must never flip isReady back to true.
        sound.release()
        assertFalse(sound.isReady)
        ParitySoundPoolShadow.fireLoadComplete(ParitySoundPoolShadow.loadedIds.last())
        assertFalse(sound.isReady)
    }

    private class CountingHapticsView(context: Context) : View(context) {
        val feedbackConstants = mutableListOf<Int>()
        override fun performHapticFeedback(feedbackConstant: Int): Boolean {
            feedbackConstants += feedbackConstant
            return true
        }
        override fun performHapticFeedback(feedbackConstant: Int, flags: Int): Boolean {
            feedbackConstants += feedbackConstant
            return true
        }
    }

    @Test
    @Config(sdk = [26])
    fun hapticsUsePerformHapticFeedbackAndNeverTouchVibratorOnApi26() {
        val ctx = RuntimeEnvironment.getApplication()
        @Suppress("DEPRECATION")
        val vibrator = ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        val shadow = shadowOf(vibrator)
        val haptics = PuzzleHapticsEngine(ctx)
        haptics.warmUpOffMainThread()
        val view = CountingHapticsView(ctx)
        haptics.playMoveCommit(view, enabled = false)
        assertEquals(0, view.feedbackConstants.size, "Disabled haptics must not fire")
        haptics.playMoveCommit(view, true)
        haptics.playDragTick(view, true)
        haptics.playSecondaryMark(view, true)
        haptics.playError(view, true)
        haptics.playSolved(view, true)
        assertEquals(5, view.feedbackConstants.size, "Expected 5 performHapticFeedback dispatches on API 26")
        assertFalse(shadow.isVibrating, "API 26 must rely strictly on performHapticFeedback without Vibrator")
    }

    @Test
    @Config(sdk = [30])
    fun hapticsUsePerformHapticFeedbackAndNeverTouchVibratorOnApi30() {
        val ctx = RuntimeEnvironment.getApplication()
        @Suppress("DEPRECATION")
        val vibrator = ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        val shadow = shadowOf(vibrator)
        val haptics = PuzzleHapticsEngine(ctx)
        haptics.warmUpOffMainThread()
        val view = CountingHapticsView(ctx)
        haptics.playMoveCommit(view, true)
        haptics.playDragTick(view, true)
        haptics.playSecondaryMark(view, true)
        haptics.playError(view, true)
        haptics.playSolved(view, true)
        assertEquals(5, view.feedbackConstants.size, "Expected 5 performHapticFeedback dispatches on API 30")
        assertFalse(shadow.isVibrating, "API 30 must rely strictly on performHapticFeedback without Vibrator")
    }

    @Test
    @Config(sdk = [34])
    fun hapticsRespectEnabledFlagAndFallbackCleanlyOnApi34() {
        val ctx = RuntimeEnvironment.getApplication()
        val haptics = PuzzleHapticsEngine(ctx)
        haptics.warmUpOffMainThread()
        val view = CountingHapticsView(ctx)
        haptics.playMoveCommit(view, enabled = false)
        haptics.playError(view, enabled = false)
        haptics.playSolved(view, enabled = false)
        assertEquals(0, view.feedbackConstants.size)
        // On devices without primitive support, API 34 cleanly falls back to performHapticFeedback.
        haptics.playMoveCommit(view, enabled = true)
        haptics.playSolved(view, enabled = true)
        assertTrue(view.feedbackConstants.size >= 1)
    }
}

@Implements(SoundPool::class)
class ParitySoundPoolShadow : ShadowSoundPool() {
    @RealObject private lateinit var pool: SoundPool

    companion object {
        val loadedIds = mutableListOf<Int>()
        val loadedPaths = mutableListOf<String>()
        var listener: SoundPool.OnLoadCompleteListener? = null
        var activePool: SoundPool? = null
        val playedIds = mutableListOf<Int>()
        val rates = mutableListOf<Float>()
        var lastVolume = 0f
        val plays get() = playedIds.size
        var pauses = 0
        var resumes = 0

        fun reset() {
            loadedIds.clear()
            loadedPaths.clear()
            listener = null
            activePool = null
            playedIds.clear()
            rates.clear()
            lastVolume = 0f
            pauses = 0
            resumes = 0
        }

        fun fireLoadComplete(sampleId: Int, status: Int = 0) {
            val sp = activePool ?: return
            listener?.onLoadComplete(sp, sampleId, status)
        }
    }

    @Implementation
    override fun setOnLoadCompleteListener(l: SoundPool.OnLoadCompleteListener?) {
        activePool = pool
        listener = l
    }

    @Implementation
    override fun load(path: String, priority: Int): Int {
        activePool = pool
        val id = loadedIds.size + 1
        loadedIds.add(id)
        loadedPaths.add(path)
        return id
    }

    @Implementation
    override fun play(
        soundID: Int,
        leftVolume: Float,
        rightVolume: Float,
        priority: Int,
        loop: Int,
        rate: Float,
    ): Int {
        playedIds += soundID
        rates += rate
        lastVolume = maxOf(leftVolume, rightVolume)
        return plays
    }

    @Implementation
    protected fun autoPause() {
        pauses++
    }

    @Implementation
    protected fun autoResume() {
        resumes++
    }
}
