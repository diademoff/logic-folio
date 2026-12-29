package com.logicfolio.app.session

import android.os.SystemClock
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.logicfolio.app.audio.PuzzleSoundEngine
import com.logicfolio.app.board.RetainedDrawSink
import com.logicfolio.app.board.SpokenBoardDiff
import com.logicfolio.app.board.UnitVisualEffect
import com.logicfolio.app.board.canAllocateRestart
import com.logicfolio.app.board.computeCrispTileSize
import com.logicfolio.app.board.requireBoardFits
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.storage.SavedSession
import com.logicfolio.showcase.ResolvedBoardPalette
import com.logicfolio.showcase.ShowcaseGame
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import name.boyle.chris.sgtpuzzles.engine.BOARD_UNIT_CAP
import name.boyle.chris.sgtpuzzles.engine.BoardGeometry
import name.boyle.chris.sgtpuzzles.engine.BoardSnapshotFactory
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.ConfigItem
import name.boyle.chris.sgtpuzzles.engine.GameBoardSnapshot
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.Mines
import name.boyle.chris.sgtpuzzles.engine.Preset
import name.boyle.chris.sgtpuzzles.engine.SPOKEN_WRONG
import name.boyle.chris.sgtpuzzles.engine.SpokenBoard
import name.boyle.chris.sgtpuzzles.engine.SpokenUnit

/** Owns the live Midend on Main. Background work only touches new games or private copies. */
class PuzzleSessionController(
    val showcase: ShowcaseGame,
    initialPalette: ResolvedBoardPalette,
    private val storage: FolioStorage,
    private val haptics: PuzzleHapticsEngine,
    private val sound: PuzzleSoundEngine,
    scope: CoroutineScope,
    private val worker: CoroutineDispatcher = Dispatchers.Default,
    private val sizeError: String = "Board too large",
) {
    private val game = showcase.game
    private var midend: Midend? = null
    private val sink = RetainedDrawSink(initialPalette)
    private val loader = SessionLoader(game, scope, worker, sizeError)
    private val history = StrokeHistory()
    private var stroke: ActiveStroke? = null
    private val clock = SessionClock(scope, ::tick)
    private val hintLoader = SessionLoader(game, scope, worker, sizeError)
    private var drawingStopped = false
    private var sessionStartedMoving = false
    // A recorded win or a revealed solution closes scoring for this game, even after undo.
    private var scoreClosed = false
    private var viewportMinPx = 1080
    var activeDailyDate: String? = null
        private set

    var palette by mutableStateOf(initialPalette)
        private set
    var backingBitmap by mutableStateOf<ImageBitmap?>(null)
        private set
    var boardSnapshot by mutableStateOf<GameBoardSnapshot?>(null)
        private set
    var frameVersion by mutableIntStateOf(0)
        private set
    var boardRevision by mutableIntStateOf(0)
        private set
    var boardGeometry by mutableStateOf(BoardGeometry(game.preferredTileSize, 0, 0, 1, 1))
        private set
    var spokenBoard by mutableStateOf<SpokenBoard?>(null)
        private set
    var hud by mutableStateOf(HudSnapshot(isGenerating = true))
        private set
    var unitEffects by mutableStateOf<List<UnitVisualEffect>>(emptyList())
        private set
    var hintHighlight by mutableStateOf<SpokenUnit?>(null)
        private set
    var secondaryMode by mutableStateOf(false)

    val presets: List<Preset> = game.presets()
    private val defaultParams get() = presets.firstOrNull()?.params ?: game.encodeParams(game.defaultParams(), true)
    private val acceptsInput get() = !hud.isGenerating && stroke == null

    fun updatePalette(newPalette: ResolvedBoardPalette) {
        if (palette.isDark == newPalette.isDark && palette.surfaceArgb == newPalette.surfaceArgb) return
        palette = newPalette
        sink.updatePalette(newPalette)
        midend?.let {
            it.forceRedraw()
            renderNow(it, diffJuice = false, view = null)
        }
    }

    fun updateViewportSize(minPx: Int) {
        if (minPx <= 0 || kotlin.math.abs(minPx - viewportMinPx) < 48) return
        viewportMinPx = minPx
        val m = midend ?: return
        val ts = computeCrispTileSize(game, m.params, m.ui, viewportMinPx)
        if (ts == boardGeometry.tileSize) return
        dismissHint()
        onCancelStroke()
        midend?.let { current ->
            current.freeDrawState()
            resize(current, ts)
            renderNow(current, diffJuice = false, view = null)
        }
    }

    private fun resize(m: Midend, ts: Int) {
        val size = game.computeSize(m.params, m.ui, ts)
        boardGeometry = BoardGeometry(ts, 0, 0, size.width, size.height)
        sink.updateTileScale(ts)
        m.forceRedraw()
    }

    fun startOrResume() = open(defaultParams, saved = storage.loadGameSession(showcase.backendName))

    fun startDailyChallenge(today: String = LocalDate.now().toString()) =
        open(defaultParams, date = today, saved = storage.loadGameSession(showcase.backendName, today))

    fun startNewGame(paramsText: String, explicitSeed: String? = null, dailyDate: String? = null) =
        open(paramsText, explicitSeed, dailyDate)

    fun newWithCurrentRules() =
        startNewGame(midend?.generationParams()?.let { game.encodeParams(it, true) } ?: defaultParams)

    private fun open(params: String, seed: String? = null, date: String? = null, saved: SavedSession? = null) {
        beginWork()
        loader.submit({ loader.load(params, seed, date, saved, it) }, ::showError) {
            attach(it, date)
        }
    }

    private fun beginWork() {
        onCancelStroke()
        dismissHint()
        hud = hud.copy(isGenerating = true, errorBanner = null)
    }

    fun cancelGeneration() {
        loader.cancel()
        hud = hud.copy(isGenerating = false)
    }

    private fun showError(message: String) {
        hud = hud.copy(isGenerating = false, errorBanner = message)
    }

    suspend fun importGame(input: String): String? =
        acceptImport(withContext(worker) { readPuzzleInput { loader.parse(input) } })

    internal fun loadFromGameIdOrSave(input: String): String? = acceptImport(readPuzzleInput { loader.parse(input) })

    private fun acceptImport(parsed: Result<LoadedBoard>): String? {
        val instance = parsed.getOrElse { return loader.message(it) }
        cancelGeneration()
        attach(instance, null)
        return null
    }

    fun configureItems(): List<ConfigItem>? = game.configure(midend?.generationParams() ?: game.defaultParams())

    fun applyCustomConfig(items: List<ConfigItem>): String? {
        val params = readPuzzleInput {
            game.customParams(items).also { requireBoardFits(game, it) }
        }.getOrElse { return loader.message(it) }
        startNewGame(game.encodeParams(params, true))
        return null
    }

    fun exportSgtp(): String? = (stroke?.save ?: midend?.serialise())?.serialise()

    private fun attach(board: LoadedBoard, dailyDate: String?) {
        val (created, saved) = board
        val ts = computeCrispTileSize(game, created.params, created.ui, viewportMinPx)
        midend?.freeDrawState()
        midend = created
        boardRevision++
        activeDailyDate = dailyDate
        scoreClosed = board.scoreClosed
        sessionStartedMoving = created.canUndo || created.canRedo
        history.restore(saved?.strokeGroups, created)
        stroke = null
        dismissHint()
        unitEffects = emptyList()
        val elapsed = if (game.isTimed) created.elapsed.toInt() else saved?.elapsedSeconds ?: 0
        hud = HudSnapshot(elapsedSeconds = elapsed.coerceAtLeast(0))
        resize(created, ts)
        renderNow(created, diffJuice = false, view = null)
        if (saved == null) persist()
        clock.restart()
    }

    fun onTap(gameX: Float, gameY: Float, secondary: Boolean, view: View) {
        val button = if (secondary xor secondaryMode) Buttons.RIGHT_BUTTON else Buttons.LEFT_BUTTON
        onSpokenAction(gameX, gameY, button, view)
    }

    fun onSpokenAction(gameX: Float, gameY: Float, button: Int, view: View) {
        val m = midend ?: return
        if (!acceptsInput || m.playStatus() != 0) return
        val ts = boardGeometry.tileSize
        val previous = m.statePos
        if (button == Buttons.LEFT_BUTTON && m.needsMineLayout()) {
            uncover(gameX, gameY, view)
            return
        }
        if (button != Buttons.LEFT_BUTTON || !tryMinesAutoChord(boardSnapshot, m, gameX, gameY, ts)) {
            m.tap(gameX, gameY, button, ts)
        }
        finishMove(m, previous, view, button == Buttons.RIGHT_BUTTON)
    }

    fun onKeyInput(button: Int, view: View) {
        val m = midend ?: return
        if (!acceptsInput || m.playStatus() != 0) return
        val cursor = m.ui as? Mines.Ui
        if (button == Buttons.CURSOR_SELECT && cursor?.curVisible == true && m.needsMineLayout()) {
            uncover(0f, 0f, view, cursor.curX to cursor.curY)
            return
        }
        val previous = m.statePos
        m.processKey(0, 0, button, boardGeometry.tileSize)
        finishMove(m, previous, view)
    }

    // Mines chooses a solvable layout only after the player selects the first square.
    private fun uncover(x: Float, y: Float, view: View, cursor: Pair<Int, Int>? = null) {
        val m = midend ?: return
        val saved = stroke?.save ?: m.serialise()
        val previous = m.statePos
        val ts = boardGeometry.tileSize
        beginWork()
        loader.submit({ uncoverFirstSquare(saved, x, y, ts, cursor, it) }, ::showError) { next ->
            replace(next)
            hud = hud.copy(isGenerating = false)
            finishMove(next, previous, view)
        }
    }

    fun onBeginStroke(downX: Float, downY: Float, moveX: Float, moveY: Float, view: View) {
        val m = midend ?: return
        if (!acceptsInput || m.playStatus() != 0) return
        dismissHint()
        val ts = boardGeometry.tileSize
        val btn = if (secondaryMode) Buttons.RIGHT_BUTTON else Buttons.LEFT_BUTTON
        val paint = if (showcase.supportsDragPaint) PaintStroke(game, m, btn, ts, spokenBoard) else null
        stroke = ActiveStroke(m.serialise(), m.statePos, btn, ts, paint).also {
            it.begin(m, downX, downY, moveX, moveY)
        }
        renderNow(m, diffJuice = true, view = view, isDragTick = true)
    }

    fun onDragStep(fromX: Float, fromY: Float, toX: Float, toY: Float, view: View) {
        val m = midend ?: return
        val active = stroke ?: return
        if (m.playStatus() != 0) return
        if (!active.move(m, fromX, fromY, toX, toY)) return
        renderNow(m, diffJuice = true, view = view, isDragTick = true)
    }

    fun onCommitStroke(x: Float, y: Float, view: View) {
        val m = midend ?: return
        val active = stroke ?: return
        if (active.button == Buttons.LEFT_BUTTON && m.needsMineLayout()) {
            uncover(x, y, view)
            return
        }
        active.finish(m, x, y)
        stroke = null
        finishMove(m, active.start, view, active.button == Buttons.RIGHT_BUTTON)
    }

    fun onCancelStroke() {
        val active = stroke ?: return
        val restored = active.rollback(checkNotNull(midend))
        stroke = null
        replace(restored)
        unitEffects = emptyList()
        renderNow(restored, diffJuice = false, view = null)
    }

    private fun replace(next: Midend) {
        midend?.freeDrawState()
        midend = next
        next.forceRedraw()
    }

    fun undo(view: View) = travel(view, redo = false)
    fun redo(view: View) = travel(view, redo = true)

    private fun travel(view: View, redo: Boolean) {
        val m = midend ?: return
        if (!acceptsInput || !(if (redo) m.canRedo else m.canUndo)) return
        dismissHint()
        if (redo) history.redo(m) else history.undo(m)
        renderNow(m, diffJuice = true, view = view)
        persist()
    }

    fun restart(view: View) {
        val m = midend ?: return
        if (!acceptsInput || !m.canUndo) return
        if (!m.canAllocateRestart()) return showError(sizeError)
        val previous = m.statePos
        if (m.restart()) {
            history.record(previous, m.statePos)
            dismissHint()
            renderNow(m, diffJuice = false, view = view)
            persist()
        }
    }

    fun dismissHint() {
        hintLoader.cancel()
        hintHighlight = null
        hud = hud.copy(hintMessage = null, errorBanner = null)
    }

    fun requestHint(view: View) {
        val m = midend ?: return
        if (!acceptsInput || !hud.canHint || m.playStatus() != 0) return
        dismissHint()
        val current = spokenBoard
        val conflict = current?.units?.firstOrNull { SPOKEN_WRONG in it.text }
        val ts = boardGeometry.tileSize
        val snapshot = if (conflict == null) m.serialise() else null
        hintLoader.submit({ cancel ->
            conflict ?: computeNextHintUnit(game, checkNotNull(snapshot), current, ts, cancel)
        }, ::showError) { target ->
            if (target == null) return@submit
            hintHighlight = target
            hud = hud.copy(hintMessage = target.text)
            haptics.playSecondaryMark(view, storage.settings.hapticsEnabled)
        }
    }

    fun solveFull(view: View) {
        val m = midend ?: return
        if (!acceptsInput || m.playStatus() != 0) return
        val save = m.serialise()
        val previous = m.statePos
        beginWork()
        loader.submit({ cancel ->
            val copy = Midend.fromSave(game, save)
            copy.solveAttempt(cancel)?.let { throw IllegalArgumentException(it) }
            copy
        }, ::showError) { next ->
            replace(next)
            hud = hud.copy(isGenerating = false)
            history.record(previous, next.statePos)
            scoreClosed = true
            renderNow(next, diffJuice = true, view = view)
            persist()
        }
    }

    fun saveBeforeNavigation() {
        cancelGeneration()
        dismissHint()
        onCancelStroke()
        persist(flush = true)
    }

    fun onPauseOrStop() {
        clock.pause()
        hintLoader.cancel()
        onCancelStroke()
        persist(flush = true)
    }

    fun onResume() {
        if (drawingStopped) {
            drawingStopped = false
            midend?.let { renderNow(it, diffJuice = false, view = null) }
        }
        clock.resume()
    }

    fun onStop() {
        if (clock.resumed) onPauseOrStop()
        drawingStopped = true
        midend?.freeDrawState()
        backingBitmap = null
        sink.release()
    }

    private fun persist(flush: Boolean = false) {
        val text = exportSgtp() ?: return
        val name = showcase.backendName
        val groups = history.encode()
        if (flush) storage.flushGameNow(name, text, activeDailyDate, hud.elapsedSeconds, scoreClosed, groups)
        else storage.saveGameDebounced(name, text, activeDailyDate, hud.elapsedSeconds, scoreClosed, groups)
    }

    fun dispose() {
        cancelGeneration()
        dismissHint()
        onStop()
        midend = null
    }

    private fun finishMove(m: Midend, previous: Int, view: View, secondary: Boolean = false) {
        dismissHint()
        val committed = m.statePos > previous
        val completed = committed && m.playStatus() == 1
        val won = m.takeCompletedEvent() && completed && !scoreClosed
        if (committed) {
            history.record(previous, m.statePos)
            sessionStartedMoving = true
            if (completed) scoreClosed = true
            if (won) storage.recordSolved(showcase.backendName, hud.elapsedSeconds, activeDailyDate)
        }
        renderNow(m, diffJuice = true, view, isSecondary = secondary, won = won)
        if (committed) persist(flush = won)
    }

    private fun renderNow(
        m: Midend,
        diffJuice: Boolean,
        view: View?,
        isSecondary: Boolean = false,
        isDragTick: Boolean = false,
        won: Boolean = false,
    ) {
        val ts = boardGeometry.tileSize
        val snap = BoardSnapshotFactory.capture(game, m.state, m.ui, ts)
        boardSnapshot = snap
        if (snap == null && !drawingStopped) {
            val size = game.computeSize(m.params, m.ui, ts)
            if (sink.ensureSurface(size.width, size.height)) {
                boardGeometry = BoardGeometry(ts, 0, 0, size.width, size.height)
                m.forceRedraw()
            }
            renderFallbackBitmap(game, m, sink, ts, size)
            backingBitmap = sink.imageBitmap
        } else {
            backingBitmap = null
        }
        frameVersion++
        val prevSpoken = spokenBoard
        val nextSpoken = game.spokenBoard(m.state, m.ui, ts)
        spokenBoard = nextSpoken
        val settings = storage.settings
        // A winning preview becomes final only on release. Undo and redo never award a win.
        if (stroke == null) m.takeCompletedEvent()
        var combo = 0
        val celebrate = won && clock.resumed
        if (celebrate) {
            unitEffects = if (settings.reducedMotion) emptyList()
            else SpokenBoardDiff.buildWinWaveEffects(nextSpoken, SystemClock.uptimeMillis())
            if (view != null) haptics.playSolved(view, settings.hapticsEnabled)
            sound.playSolved(settings.soundEnabled)
        } else if (diffJuice && clock.resumed) {
            val (fx, streak) = emitMoveFeedback(
                prevSpoken, nextSpoken, SystemClock.uptimeMillis(), settings.reducedMotion,
                settings.hapticsEnabled, settings.soundEnabled, isSecondary, isDragTick, showcase.backendName == "net",
                view, haptics, sound,
            )
            if (fx != null) unitEffects = fx
            combo = if (streak >= 0) streak + 1 else hud.comboStreak
        }
        val currentEncoded = game.encodeParams(m.currentParams, true)
        val presetLabel = presets.firstOrNull { it.params == currentEncoded }?.title
            ?: game.encodeParams(m.currentParams, false)
        hud = hud.copy(
            canUndo = m.canUndo && stroke == null,
            canRedo = m.canRedo && stroke == null,
            canHint = (game.canSolve && nextSpoken.units.size in 2..BOARD_UNIT_CAP) ||
                nextSpoken.units.any { SPOKEN_WRONG in it.text },
            status = if (stroke == null) m.playStatus() else 0,
            mineTriggered = (m.state as? Mines.State)?.dead == true,
            statusText = m.statusText(),
            progress = m.boardProgress(snap),
            comboStreak = combo,
            winTrigger = if (celebrate) hud.winTrigger + 1 else hud.winTrigger,
            gameId = m.id(),
            presetTitle = presetLabel,
            isDaily = activeDailyDate != null,
            keyRequest = game.requestKeys(m.currentParams, false),
        )
    }

    private fun tick(seconds: Int) {
        val m = midend ?: return
        if (!sessionStartedMoving || m.playStatus() != 0 || hud.isGenerating || hud.hintMessage != null) return
        val elapsed = m.advanceTime(hud.elapsedSeconds, seconds)
        hud = hud.copy(elapsedSeconds = elapsed, statusText = m.statusText())
    }
}
