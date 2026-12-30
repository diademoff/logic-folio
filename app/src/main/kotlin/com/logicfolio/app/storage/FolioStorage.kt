package com.logicfolio.app.storage

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.logicfolio.app.theme.ThemeMode

@Immutable
data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val localeTag: String = "",
    val dynamicColor: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val reducedMotion: Boolean = false,
)

@Immutable
data class GameStats(
    val solvedCount: Int = 0,
    val bestSeconds: Int? = null,
    val tutorialCompleted: Boolean = false,
)

/** A null clock lets older saves fall back to the engine's TIME record. */
data class SavedSession(
    val sgtpText: String,
    val elapsedSeconds: Int?,
    val scoreClosed: Boolean,
    val strokeGroups: String = "",
)

/** Pending saves belong to the preference file so they survive activity recreation. */
@Stable
class FolioStorage(appContext: Context) {

    private val prefs: SharedPreferences =
        appContext.getSharedPreferences("logic_folio_store", Context.MODE_PRIVATE)

    var settings by mutableStateOf(loadSettingsSync())
        private set

    var statsVersion by mutableIntStateOf(0)
        private set

    private fun loadSettingsSync(): UserSettings {
        val mode = prefs.getString(KEY_THEME, ThemeMode.SYSTEM.name)
            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.SYSTEM
        return UserSettings(
            themeMode = mode,
            localeTag = prefs.getString(KEY_LOCALE, "").orEmpty(),
            dynamicColor = prefs.getBoolean(KEY_DYNAMIC, false),
            hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true),
            soundEnabled = prefs.getBoolean(KEY_SOUND, true),
            reducedMotion = prefs.getBoolean(KEY_REDUCED_MOTION, false),
        )
    }

    fun updateSettings(transform: (UserSettings) -> UserSettings) {
        synchronized(storeLock) {
            val next = transform(loadSettingsSync())
            prefs.edit()
                .putString(KEY_THEME, next.themeMode.name)
                .putString(KEY_LOCALE, next.localeTag)
                .putBoolean(KEY_DYNAMIC, next.dynamicColor)
                .putBoolean(KEY_HAPTICS, next.hapticsEnabled)
                .putBoolean(KEY_SOUND, next.soundEnabled)
                .putBoolean(KEY_REDUCED_MOTION, next.reducedMotion)
                .apply()
            settings = next
        }
    }

    fun loadGameSave(backendName: String): String? = loadGameSession(backendName)?.sgtpText

    fun loadGameSession(backendName: String, dailyDateIso: String? = null): SavedSession? {
        val slot = slotFor(backendName, dailyDateIso)
        synchronized(storeLock) {
            val queued = pending[slot]
            if (queued != null) return queued.session.takeIf { queued.dailyDateIso == dailyDateIso }
            val key = slot.key
            if (dailyDateIso != null && prefs.getString("$key.date", null) != dailyDateIso) return null
            val stored = prefs.getString(key, null) ?: return null
            // Android can indent the closing XML tag after the last record's newline.
            // Preserve spaces that belong to a record, including one without a final newline.
            val unindented = stored.trimEnd(' ', '\t')
            return SavedSession(
                sgtpText = if (unindented.endsWith('\n')) unindented else stored,
                elapsedSeconds = prefs.getInt("$key.elapsed", -1).takeIf { it >= 0 },
                scoreClosed = prefs.getBoolean("$key.solved", false),
                strokeGroups = prefs.getString("$key.strokes", null).orEmpty(),
            )
        }
    }

    fun saveGameDebounced(
        backendName: String,
        sgtpText: String,
        dailyDateIso: String? = null,
        elapsedSeconds: Int? = null,
        scoreClosed: Boolean = false,
        strokeGroups: String = "",
    ) {
        val slot = slotFor(backendName, dailyDateIso)
        val session = SavedSession(sgtpText, elapsedSeconds, scoreClosed, strokeGroups)
        SaveRequest(slot, dailyDateIso, session).submit(debounce = true)
    }

    fun flushGameNow(
        backendName: String,
        sgtpText: String,
        dailyDateIso: String? = null,
        elapsedSeconds: Int? = null,
        scoreClosed: Boolean = false,
        strokeGroups: String = "",
    ) {
        val slot = slotFor(backendName, dailyDateIso)
        val session = SavedSession(sgtpText, elapsedSeconds, scoreClosed, strokeGroups)
        SaveRequest(slot, dailyDateIso, session).submit(debounce = false)
    }

    // All dates for a game share one daily slot. Keep the original key for regular games.
    private fun slotFor(backendName: String, dailyDateIso: String?): SaveSlot {
        val key = if (dailyDateIso == null) "save_$backendName" else "daily_save_$backendName"
        return SaveSlot(prefs, key)
    }

    private data class SaveSlot(val prefs: SharedPreferences, val key: String)

    private class SaveRequest(
        val slot: SaveSlot,
        val dailyDateIso: String?,
        val session: SavedSession,
    ) : Runnable {
        fun submit(debounce: Boolean) {
            synchronized(storeLock) {
                pending.remove(slot)?.let(handler::removeCallbacks)
                if (debounce) {
                    pending[slot] = this
                    handler.postDelayed(this, 400L)
                } else {
                    write()
                }
            }
        }

        override fun run() {
            synchronized(storeLock) {
                // A newer save may have replaced this callback after it left the queue.
                if (pending[slot] !== this) return
                pending.remove(slot)
                write()
            }
        }

        private fun write() {
            val key = slot.key
            // apply() publishes the whole snapshot in memory before queuing disk I/O.
            slot.prefs.edit()
                .putString(key, session.sgtpText)
                .putString("$key.date", dailyDateIso)
                .putInt("$key.elapsed", session.elapsedSeconds ?: -1)
                .putBoolean("$key.solved", session.scoreClosed)
                .putString("$key.strokes", session.strokeGroups.takeIf { it.isNotEmpty() })
                .apply()
        }
    }

    fun loadStats(backendName: String): GameStats = synchronized(storeLock) {
        val solved = prefs.getInt("stat_solved_$backendName", 0)
        val bestRaw = prefs.getInt("stat_best_$backendName", -1)
        val tut = prefs.getBoolean("stat_tut_$backendName", false)
        GameStats(
            solvedCount = solved,
            bestSeconds = bestRaw.takeIf { it >= 0 },
            tutorialCompleted = tut,
        )
    }

    fun recordSolved(
        backendName: String,
        elapsedSeconds: Int,
        dailyDateIso: String? = null,
    ): Boolean = synchronized(storeLock) {
        if (dailyDateIso != null && isDailySolved(backendName, dailyDateIso)) return false
        val cur = loadStats(backendName)
        val nextSolved = cur.solvedCount + 1
        val nextBest = if (cur.bestSeconds == null) elapsedSeconds else minOf(cur.bestSeconds, elapsedSeconds)
        prefs.edit().apply {
            putInt("stat_solved_$backendName", nextSolved)
            putInt("stat_best_$backendName", nextBest)
            if (dailyDateIso != null) {
                putBoolean("daily_${backendName}_$dailyDateIso", true)
            }
        }.apply()
        statsVersion++
        true
    }

    fun markTutorialCompleted(backendName: String) {
        if (!prefs.getBoolean("stat_tut_$backendName", false)) {
            prefs.edit().putBoolean("stat_tut_$backendName", true).apply()
            statsVersion++
        }
    }

    fun isDailySolved(backendName: String, isoDate: String): Boolean =
        prefs.getBoolean("daily_${backendName}_$isoDate", false)

    companion object {
        private val storeLock = Any()
        private val handler = Handler(Looper.getMainLooper())
        private val pending = mutableMapOf<SaveSlot, SaveRequest>()

        private const val PREFS_NAME = "logic_folio_store"
        const val KEY_THEME = "settings_theme_mode"
        const val KEY_LOCALE = "settings_locale_tag"
        const val KEY_DYNAMIC = "settings_dynamic_color"
        const val KEY_HAPTICS = "settings_haptics"
        const val KEY_SOUND = "settings_sound"
        const val KEY_REDUCED_MOTION = "settings_reduced_motion"

        fun peekThemeMode(context: Context): ThemeMode {
            val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_THEME, ThemeMode.SYSTEM.name)
            return raw?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM
        }
    }
}
