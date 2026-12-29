package com.logicfolio.app.session

import android.os.SystemClock
import android.view.View
import androidx.compose.runtime.Immutable
import com.logicfolio.app.audio.PuzzleSoundEngine
import com.logicfolio.app.board.RetainedDrawSink
import com.logicfolio.app.board.SpokenBoardDiff
import com.logicfolio.app.board.UnitEffectKind
import com.logicfolio.app.board.UnitVisualEffect
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.Cancellation
import name.boyle.chris.sgtpuzzles.engine.Game
import name.boyle.chris.sgtpuzzles.engine.GameBoardSnapshot
import name.boyle.chris.sgtpuzzles.engine.KeyRequest
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.MinesSnapshot
import name.boyle.chris.sgtpuzzles.engine.SgtpSave
import name.boyle.chris.sgtpuzzles.engine.Size
import name.boyle.chris.sgtpuzzles.engine.Solo
import name.boyle.chris.sgtpuzzles.engine.SpokenBoard
import name.boyle.chris.sgtpuzzles.engine.SpokenUnit

internal fun Midend.boardProgress(snapshot: GameBoardSnapshot?): Float =
    snapshot?.progress ?: (state as? Solo.State)?.progress() ?: if (status() == 1) 1f else 0f

/** A route transition may be reversed without a lifecycle event. Only the activity pauses the clock. */
internal class SessionClock(private val scope: CoroutineScope, private val tick: (Int) -> Unit) {
    private var job: Job? = null
    var resumed = true
        private set

    fun pause() {
        resumed = false
        job?.cancel()
    }

    fun resume() {
        resumed = true
        restart()
    }

    fun restart() {
        job?.cancel()
        if (!resumed) return
        var accountedUntil = SystemClock.uptimeMillis()
        job = scope.launch {
            while (isActive) {
                // A busy UI thread can delay a callback. Keep the next tick on the same timeline.
                delay((accountedUntil + 1000L - SystemClock.uptimeMillis()).coerceAtLeast(1L))
                val seconds = ((SystemClock.uptimeMillis() - accountedUntil) / 1000L).toInt()
                if (seconds <= 0) continue
                accountedUntil += seconds * 1000L
                tick(seconds)
            }
        }
    }
}

internal fun Midend.advanceTime(displayedSeconds: Int, seconds: Int): Int {
    if (!game.isTimed) return displayedSeconds + seconds
    timerTick(seconds.toFloat())
    return elapsed.toInt().coerceAtLeast(0)
}

internal fun tryMinesAutoChord(
    snapshot: GameBoardSnapshot?,
    m: Midend,
    gameX: Float,
    gameY: Float,
    tileSize: Int,
): Boolean {
    val mines = snapshot as? MinesSnapshot ?: return false
    val gx = ((gameX - 8f) / tileSize).toInt()
    val gy = ((gameY - 8f) / tileSize).toInt()
    if (gx !in 0 until mines.width || gy !in 0 until mines.height || !mines.satisfied[gy * mines.width + gx]) {
        return false
    }
    m.processKey(gameX.toInt(), gameY.toInt(), Buttons.MIDDLE_BUTTON, tileSize)
    m.processKey(gameX.toInt(), gameY.toInt(), Buttons.MIDDLE_RELEASE, tileSize)
    return true
}

internal fun renderFallbackBitmap(
    game: Game,
    m: Midend,
    sink: RetainedDrawSink,
    ts: Int,
    size: Size,
) {
    val ds = m.ensureDrawState(ts, sink)
    val first = m.takeFirstDraw()
    sink.startDraw()
    if (first) sink.rect(0, 0, size.width, size.height, 0)
    game.redraw(m.state, m.ui, ds, sink, ts)
    if (game.wantsStatusBar) sink.status(m.statusText())
    if (first) sink.update(0, 0, size.width, size.height)
    sink.endDraw()
}

internal fun emitMoveFeedback(
    prevSpoken: SpokenBoard?,
    nextSpoken: SpokenBoard,
    nowMs: Long,
    reducedMotion: Boolean,
    hapticsOn: Boolean,
    soundOn: Boolean,
    isSecondary: Boolean,
    isDragTick: Boolean,
    isRotateGame: Boolean,
    view: View?,
    haptics: PuzzleHapticsEngine,
    sound: PuzzleSoundEngine,
): Pair<List<UnitVisualEffect>?, Int> {
    val diff = SpokenBoardDiff.diff(prevSpoken, nextSpoken)
    if (diff.newConflicts.isNotEmpty()) {
        if (view != null) haptics.playError(view, hapticsOn)
        sound.playError(soundOn)
        return diff.newConflicts.map {
            UnitVisualEffect(it.left, it.top, it.width, it.height, UnitEffectKind.CONFLICT, 0L, nowMs)
        } to 0
    }
    if (diff.changedUnits.isNotEmpty()) {
        if (view != null) {
            when {
                isDragTick -> haptics.playDragTick(view, hapticsOn)
                isSecondary -> haptics.playSecondaryMark(view, hapticsOn)
                else -> haptics.playMoveCommit(view, hapticsOn)
            }
        }
        val streak = when {
            isSecondary -> {
                sound.playSecondary(soundOn)
                -1
            }
            !isDragTick -> sound.playMove(soundOn, isRotate = isRotateGame)
            else -> -1
        }
        val fx = if (reducedMotion) emptyList() else diff.changedUnits.take(64).map {
            UnitVisualEffect(it.left, it.top, it.width, it.height, UnitEffectKind.POP, 0L, nowMs)
        }
        return fx to streak
    }
    return null to -1
}

@Immutable
data class HudSnapshot(
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val canHint: Boolean = false,
    val status: Int = 0,
    val mineTriggered: Boolean = false,
    val statusText: String = "",
    val progress: Float = 0f,
    val comboStreak: Int = 0,
    val winTrigger: Int = 0,
    val elapsedSeconds: Int = 0,
    val gameId: String = "",
    val presetTitle: String = "",
    val isDaily: Boolean = false,
    val isGenerating: Boolean = false,
    val keyRequest: KeyRequest? = null,
    val hintMessage: String? = null,
    val errorBanner: String? = null,
)

internal fun computeNextHintUnit(
    game: Game,
    snapshot: SgtpSave,
    currentSpoken: SpokenBoard?,
    tileSize: Int,
    cancel: Cancellation = Cancellation.NEVER,
): SpokenUnit? {
    val clone = Midend.fromSave(game, snapshot)
    clone.solveAttempt(cancel)?.let { throw IllegalArgumentException(it) }
    val solvedSpoken = game.spokenBoard(clone.state, clone.ui, tileSize)
    return SpokenBoardDiff.diff(currentSpoken, solvedSpoken).changedUnits.firstOrNull()
}
