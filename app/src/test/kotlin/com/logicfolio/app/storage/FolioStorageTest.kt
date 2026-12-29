package com.logicfolio.app.storage

import android.content.Context
import android.os.Looper
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.showcase.ShowcaseTutorials
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.Slant
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@LooperMode(LooperMode.Mode.PAUSED)
class FolioStorageTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val prefs get() = context.getSharedPreferences("logic_folio_store", Context.MODE_PRIVATE)

    private fun advance(millis: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(millis, TimeUnit.MILLISECONDS)
    }

    @Before
    @After
    fun clearStore() {
        advance(500)
        prefs.edit().clear().commit()
    }

    @Test
    fun reopeningDuringDebounceReadsTheLatestMove() {
        prefs.edit().putString("save_slant", "previous").commit()
        val writer = FolioStorage(context)
        writer.saveGameDebounced("slant", "move")
        val reopened = FolioStorage(context).loadGameSave("slant")
        writer.flushGameNow("slant", "latest")
        assertEquals("move", reopened)
        assertEquals("latest", FolioStorage(context).loadGameSave("slant"))
    }

    @Test
    fun replayingADailyPuzzleDoesNotChangeTheScoreOrBestTime() {
        val today = "2026-03-07"
        assertTrue(FolioStorage(context).recordSolved("solo", 90, today))
        val reopened = FolioStorage(context)
        val version = reopened.statsVersion
        assertFalse(reopened.recordSolved("solo", 5, today))
        assertTrue(reopened.isDailySolved("solo", today))
        assertEquals(version, reopened.statsVersion)
        assertEquals(GameStats(solvedCount = 1, bestSeconds = 90), reopened.loadStats("solo"))
        assertTrue(reopened.recordSolved("solo", 80, "2026-03-08"))
        assertTrue(reopened.recordSolved("solo", 70))
        assertEquals(GameStats(solvedCount = 3, bestSeconds = 70), reopened.loadStats("solo"))
    }

    @Test
    fun previousDebounceCannotOverwriteANewerFlushFromAnotherInstance() {
        FolioStorage(context).saveGameDebounced("slant", "previous", elapsedSeconds = 17)
        val reopened = FolioStorage(context)
        reopened.flushGameNow("slant", "latest", elapsedSeconds = 24, scoreClosed = true)
        val latest = SavedSession("latest", 24, true)
        assertEquals(latest, reopened.loadGameSession("slant"))
        advance(500)
        assertEquals(latest, FolioStorage(context).loadGameSession("slant"))
        assertEquals("latest", prefs.getString("save_slant", null))
    }

    @Test
    fun replacingAPendingMoveRestartsTheDebounceAcrossInstances() {
        FolioStorage(context).saveGameDebounced("slant", "first")
        advance(250)
        FolioStorage(context).saveGameDebounced("slant", "second", elapsedSeconds = 0)
        advance(200)
        assertNull(prefs.getString("save_slant", null))
        assertEquals("second", FolioStorage(context).loadGameSave("slant"))
        advance(250)
        assertEquals("second", prefs.getString("save_slant", null))
        assertEquals(SavedSession("second", 0, false), FolioStorage(context).loadGameSession("slant"))
    }

    @Test
    fun regularAndDailyGamesKeepSeparateProgressAndOnlyTheLatestDailyCanResume() {
        val today = "2026-03-07"
        val tomorrow = "2026-03-08"
        val writer = FolioStorage(context)
        writer.saveGameDebounced("slant", "regular", elapsedSeconds = 47)
        writer.saveGameDebounced("slant", "daily", today, elapsedSeconds = 31, scoreClosed = true)
        val regular = SavedSession("regular", 47, false)
        val daily = SavedSession("daily", 31, true)
        val reader = FolioStorage(context)
        assertEquals(regular, reader.loadGameSession("slant"))
        assertEquals(daily, reader.loadGameSession("slant", today))
        assertNull(reader.loadGameSession("slant", tomorrow))
        advance(500)
        assertEquals(daily, FolioStorage(context).loadGameSession("slant", today))
        reader.saveGameDebounced("slant", "next", tomorrow, elapsedSeconds = 3)
        assertNull(writer.loadGameSession("slant", today))
        advance(500)
        val reopened = FolioStorage(context)
        assertNull(reopened.loadGameSession("slant", today))
        assertEquals(SavedSession("next", 3, false), reopened.loadGameSession("slant", tomorrow))
        assertEquals(regular, reopened.loadGameSession("slant"))
    }

    @Test
    fun legacySaveRetainsTheOriginalTextAndHasNoShellClock() {
        val raw = Midend.fromGameId(Slant, ShowcaseTutorials.slant.frozenGameId).serialise().serialise()
        prefs.edit().putString("save_slant", raw).commit()
        val storage = FolioStorage(context)
        assertEquals(SavedSession(raw, null, false), storage.loadGameSession("slant"))
        assertNull(storage.loadGameSession("slant", "2026-03-07"))
        storage.flushGameNow("slant", raw, elapsedSeconds = 6)
        assertEquals(raw, prefs.getString("save_slant", null))
        assertEquals(raw, FolioStorage(context).loadGameSave("slant"))
    }

    @Test
    fun rapidSettingsChangesSurviveRecreationAndPreserveUnrelatedFields() {
        val first = FolioStorage(context)
        val second = FolioStorage(context)
        first.updateSettings { it.copy(soundEnabled = false) }
        second.updateSettings { it.copy(themeMode = ThemeMode.DARK) }
        second.updateSettings { it.copy(themeMode = ThemeMode.LIGHT) }
        val expected = UserSettings(soundEnabled = false, themeMode = ThemeMode.LIGHT)
        assertEquals(expected, FolioStorage(context).settings)
        advance(500)
        assertEquals(expected, FolioStorage(context).settings)
    }
}
