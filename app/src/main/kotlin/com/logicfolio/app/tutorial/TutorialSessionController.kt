package com.logicfolio.app.tutorial

import android.graphics.Typeface
import android.os.SystemClock
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.logicfolio.app.audio.PuzzleSoundEngine
import com.logicfolio.app.board.SpokenBoardDiff
import com.logicfolio.app.board.UnitEffectKind
import com.logicfolio.app.board.UnitVisualEffect
import com.logicfolio.app.board.VectorDrawSink
import com.logicfolio.app.board.computeCrispTileSize
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.session.ActiveStroke
import com.logicfolio.app.session.PaintStroke
import com.logicfolio.app.session.boardKeys
import com.logicfolio.app.session.pressKey
import com.logicfolio.app.session.tap
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.showcase.GestureCoach
import com.logicfolio.showcase.ResolvedBoardPalette
import com.logicfolio.showcase.ShowcaseGame
import com.logicfolio.showcase.TextKey
import com.logicfolio.showcase.TutorialStep
import com.logicfolio.showcase.UnitSelector
import name.boyle.chris.sgtpuzzles.engine.BoardGeometry
import name.boyle.chris.sgtpuzzles.engine.BoardSnapshotFactory
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.Filling
import name.boyle.chris.sgtpuzzles.engine.GameBoardSnapshot
import name.boyle.chris.sgtpuzzles.engine.Guess
import name.boyle.chris.sgtpuzzles.engine.KeyRequest
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.PencilUi
import name.boyle.chris.sgtpuzzles.engine.SPOKEN_SELECTED
import name.boyle.chris.sgtpuzzles.engine.SgtpSave
import name.boyle.chris.sgtpuzzles.engine.SpokenBoard
import name.boyle.chris.sgtpuzzles.engine.SpokenUnit

/** Three-beat Socratic tutorial flow: EXPLAIN rule -> ASK player on live board -> FREE_FINISH -> COMPLETED. */
enum class TutorialPhase { EXPLAIN, ASK, FREE_FINISH, COMPLETED }

class TutorialSessionController(
    val showcase: ShowcaseGame,
    initialPalette: ResolvedBoardPalette,
    private val storage: FolioStorage,
    private val haptics: PuzzleHapticsEngine,
    private val sound: PuzzleSoundEngine,
    private val isCurrent: () -> Boolean = { true },
) {
    private val game = showcase.game
    private val lesson = showcase.tutorial
    val vectorSink = VectorDrawSink()
    val lightPalette: ResolvedBoardPalette = showcase.paletteMapper.resolve(game, false)
    val darkPalette: ResolvedBoardPalette = showcase.paletteMapper.resolve(game, true)
    private var midend: Midend = Midend.fromGameId(game, lesson.frozenGameId)
    private var checkpoint: SgtpSave = midend.serialise()
    private var freeFinishEntryPos: Int = 1
    private var stroke: ActiveStroke? = null
    private var paused = false
    // Back can change the route in the same frame as the final pointer release.
    private val acceptsInput get() = !paused && isCurrent() && phase != TutorialPhase.COMPLETED
    private val undoTargets = ArrayDeque<Int>()
    private var viewportMinPx: Int = 1080

    var phase by mutableStateOf(initialPhaseFor(0))
        private set
    var stepIndex by mutableIntStateOf(0)
        private set
    var missCount by mutableIntStateOf(0)
        private set
    var backingBitmap by mutableStateOf<ImageBitmap?>(null)
        private set
    val previousThemeBitmap: ImageBitmap? = null
    var boardSnapshot by mutableStateOf<GameBoardSnapshot?>(null)
        private set
    var frameVersion by mutableIntStateOf(0)
        private set
    var boardGeometry by mutableStateOf(BoardGeometry(game.preferredTileSize, 0, 0, 1, 1))
        private set
    var spokenBoard by mutableStateOf<SpokenBoard?>(null)
        private set
    var spotlightUnits by mutableStateOf<List<SpokenUnit>>(emptyList())
        private set
    var unitEffects by mutableStateOf<List<UnitVisualEffect>>(emptyList())
        private set
    var nudgeKey by mutableStateOf<TextKey?>(null)
        private set
    private var selectedTool by mutableStateOf(false)
    var secondaryMode: Boolean
        get() = selectedTool
        set(value) {
            if (value != selectedTool) frameVersion++
            selectedTool = value
            if ((midend.ui as? PencilUi)?.selectPencil(value) == true) {
                render(diffJuice = false, view = null)
            }
        }
    var canUndoFreeFinish by mutableStateOf(false)
        private set

    val currentStep: TutorialStep get() = lesson.steps[stepIndex.coerceIn(0, lesson.steps.lastIndex)]
    val totalSteps: Int get() = lesson.steps.size
    val keyRequest: KeyRequest = midend.boardKeys().let { request ->
        request.copy(labels = request.labels.filterNot { isLessonShortcut(it.button) })
    }

    private fun isLessonShortcut(button: Int): Boolean =
        when (showcase.backendName) {
            "bridges", "unequal" -> button == 'H'.code || button == 'h'.code
            "net" -> button == 'J'.code || button == 'j'.code
            else -> false
        }

    /** Lessons describe the default touch mode. The alternate mode swaps taps and holds. */
    val activeGestureCoach: GestureCoach?
        get() {
            val coach = when {
                phase == TutorialPhase.FREE_FINISH && !canUndoFreeFinish -> currentStep.gestureCoach
                phase != TutorialPhase.ASK || (currentStep.fadeScaffold && missCount < 2) -> null
                else -> spokenBoard?.let(currentStep.remainingGesture) ?: currentStep.gestureCoach
            } ?: return null
            // The keypad is next. Repeating the tap would switch the selected cell back to pencil.
            if (coach is GestureCoach.Tap && (midend.ui as? PencilUi)?.selectedPencil == false) {
                val target = spokenBoard?.let { coach.target.resolve(it) }
                if (target != null && ", cursor" in target.text) return null
            }
            if (!secondaryMode) return coach
            return when (coach) {
                is GestureCoach.Tap -> GestureCoach.LongPress(coach.target)
                is GestureCoach.LongPress -> GestureCoach.Tap(coach.target)
                is GestureCoach.TapEdge -> GestureCoach.LongPress(UnitSelector.Centroid(listOf(coach.from, coach.to)))
                // A hold cannot start a primary drag in the alternate mode.
                is GestureCoach.Drag -> null
            }
        }

    init {
        if (phase == TutorialPhase.FREE_FINISH) enterFreeFinish()
        rebuildSurfaceForViewport(viewportMinPx)
    }

    private fun initialPhaseFor(idx: Int): TutorialPhase {
        val step = lesson.steps[idx.coerceIn(0, lesson.steps.lastIndex)]
        return when {
            step.explainKey != null -> TutorialPhase.EXPLAIN
            step.allowAnyValidMove -> TutorialPhase.FREE_FINISH
            else -> TutorialPhase.ASK
        }
    }

    private fun enterFreeFinish() {
        phase = TutorialPhase.FREE_FINISH
        freeFinishEntryPos = midend.statePos
        undoTargets.clear()
        canUndoFreeFinish = false
    }

    fun acknowledgeExplain(view: View) {
        if (!acceptsInput || phase != TutorialPhase.EXPLAIN) return
        if (currentStep.allowAnyValidMove) enterFreeFinish() else phase = TutorialPhase.ASK
        missCount = 0
        nudgeKey = null
        frameVersion++
        haptics.playDragTick(view, storage.settings.hapticsEnabled)
        sound.playSecondary(storage.settings.soundEnabled)
        refreshSpotlights()
    }

    fun updateBoardTypeface(sansBold: Typeface) = Unit

    fun updatePalette(newPalette: ResolvedBoardPalette) = Unit

    fun updateViewportSize(minPx: Int) {
        if (minPx <= 0 || kotlin.math.abs(minPx - viewportMinPx) < 48) return
        viewportMinPx = minPx
        rebuildSurfaceForViewport(minPx)
    }

    private fun rebuildSurfaceForViewport(minPx: Int) {
        val ts = computeCrispTileSize(game, midend.params, midend.ui, minPx)
        if (boardSnapshot != null && kotlin.math.abs(ts - boardGeometry.tileSize) < 6) return
        onCancelStroke()
        val size = game.computeSize(midend.params, midend.ui, ts)
        midend.freeDrawState()
        boardGeometry = BoardGeometry(ts, 0, 0, size.width, size.height)
        vectorSink.updateTileScale(ts)
        midend.forceRedraw()
        render(diffJuice = false, view = null)
    }

    fun onTap(gameX: Float, gameY: Float, secondary: Boolean, view: View) {
        val button = if (secondary xor secondaryMode) Buttons.RIGHT_BUTTON else Buttons.LEFT_BUTTON
        onSpokenAction(gameX, gameY, button, view)
    }

    /** A named action already specifies the engine button regardless of the current touch mode. */
    fun onSpokenAction(gameX: Float, gameY: Float, button: Int, view: View) {
        if (!acceptsInput || stroke != null) return
        if (phase == TutorialPhase.EXPLAIN) {
            acknowledgeExplain(view)
            return
        }
        if (!Buttons.isMouseDown(button)) return onKeyInput(button, view)
        val ts = boardGeometry.tileSize

        if (phase == TutorialPhase.ASK && !isWithinAllowedUnits(gameX, gameY)) {
            recordGentleMiss(view)
            return
        }

        val prevPos = midend.statePos
        midend.tap(gameX, gameY, button, ts)
        evaluateAfterInput(prevPos, view)
    }

    fun onBeginStroke(downX: Float, downY: Float, moveX: Float, moveY: Float, view: View) {
        if (!acceptsInput || stroke != null) return
        if (phase == TutorialPhase.EXPLAIN) {
            acknowledgeExplain(view)
            return
        }
        if (phase == TutorialPhase.ASK && !isWithinAllowedUnits(downX, downY)) {
            recordGentleMiss(view)
            return
        }
        val ts = boardGeometry.tileSize
        val button = if (secondaryMode) Buttons.RIGHT_BUTTON else Buttons.LEFT_BUTTON
        val paint = if (showcase.supportsDragPaint && phase == TutorialPhase.FREE_FINISH) {
            PaintStroke(game, midend, button, ts, spokenBoard)
        } else null
        stroke = ActiveStroke(midend.serialise(), midend.statePos, button, ts, paint).also {
            it.begin(midend, downX, downY, moveX, moveY)
        }
        render(diffJuice = false, view = null)
    }

    fun onDragStep(toX: Float, toY: Float) {
        val active = stroke ?: return
        if (!acceptsInput) return onCancelStroke()
        if (active.move(midend, toX, toY)) render(diffJuice = false, view = null)
    }

    fun onCommitStroke(x: Float, y: Float, view: View) {
        val active = stroke ?: return
        if (!acceptsInput) return onCancelStroke()
        if (phase == TutorialPhase.ASK && !isWithinAllowedUnits(x, y)) {
            onCancelStroke()
            recordGentleMiss(view)
            return
        }
        if (!active.finish(midend, x, y)) return onCancelStroke()
        stroke = null
        evaluateAfterInput(active.start, view)
    }

    fun onCancelStroke() {
        val active = stroke ?: return
        stroke = null
        restore(active.save)
        render(diffJuice = false, view = null)
    }

    private fun restore(saved: SgtpSave) {
        midend.freeDrawState()
        midend = Midend.fromSave(game, saved)
        midend.forceRedraw()
    }

    fun onKeyInput(button: Int, view: View) {
        if (!acceptsInput || phase == TutorialPhase.EXPLAIN) return
        if (stroke != null || isLessonShortcut(button)) return
        val prevPos = midend.statePos
        midend.pressKey(button, boardGeometry.tileSize, secondaryMode)
        evaluateAfterInput(prevPos, view)
    }

    fun undoInFreeFinish(view: View) {
        if (!acceptsInput || phase != TutorialPhase.FREE_FINISH || stroke != null) return
        val target = undoTargets.removeLastOrNull() ?: return
        if (game === Guess && target == freeFinishEntryPos) {
            // Guess stores the guided peg in the draft. Undoing the first submitted row clears it.
            restore(checkpoint)
        } else {
            while (midend.statePos > target && midend.canUndo) midend.undo()
        }
        canUndoFreeFinish = midend.statePos > freeFinishEntryPos
        render(diffJuice = true, view = view)
    }

    fun resetFreeFinish(view: View) {
        if (!acceptsInput || phase != TutorialPhase.FREE_FINISH || stroke != null) return
        undoTargets.clear()
        canUndoFreeFinish = false
        selectedTool = false
        restore(checkpoint)
        render(diffJuice = false, view = view)
    }

    fun onPause() {
        paused = true
        frameVersion++
        onCancelStroke()
    }

    fun onStop() {
        if (!paused) onPause()
        dispose()
    }

    fun onResume() {
        paused = false
        if (vectorSink.batchCount == 0 && boardSnapshot == null) rebuildSurfaceForViewport(viewportMinPx)
    }

    fun dispose() {
        midend.freeDrawState()
        backingBitmap = null
        vectorSink.clear()
    }

    private fun recordGentleMiss(view: View) {
        missCount++
        nudgeKey = currentStep.wrongMoveHintKey
        haptics.playDragTick(view, storage.settings.hapticsEnabled)
        sound.playError(storage.settings.soundEnabled)
        refreshSpotlights()
    }

    private fun isWithinAllowedUnits(x: Float, y: Float): Boolean {
        val allowed = currentStep.allowedInputUnits
        if (allowed.isEmpty()) return true
        val board = spokenBoard ?: return true
        val pad = boardGeometry.tileSize * 0.06f
        return allowed.any { sel ->
            val u = sel.resolve(board) ?: return@any false
            x >= u.left - pad && x <= u.left + u.width + pad &&
                y >= u.top - pad && y <= u.top + u.height + pad
        }
    }

    private fun selectionMatchesStep(step: TutorialStep): Boolean {
        if (game !== Filling || step.allowedInputUnits.isEmpty()) return true
        // Entering a digit clears the selection. Check the cells selected before that key.
        val before = spokenBoard ?: return false
        return before.units.none { unit ->
            SPOKEN_SELECTED in unit.text && step.allowedInputUnits.none { it.resolve(before) == unit }
        }
    }

    private fun evaluateAfterInput(prevPos: Int, view: View) {
        nudgeKey = null
        val ts = boardGeometry.tileSize
        val nextSpoken = game.spokenBoard(midend.state, midend.ui, ts)

        if (phase == TutorialPhase.FREE_FINISH) {
            if (midend.statePos > prevPos) {
                undoTargets.addLast(prevPos)
                canUndoFreeFinish = true
            }
            if (midend.status() == 1) {
                phase = TutorialPhase.COMPLETED
                storage.markTutorialCompleted(showcase.backendName)
            }
            render(diffJuice = true, view = view)
            return
        }

        val step = currentStep
        if (step.isStepSatisfied(nextSpoken, midend.status()) && selectionMatchesStep(step)) {
            missCount = 0
            if (midend.status() == 1) {
                phase = TutorialPhase.COMPLETED
                storage.markTutorialCompleted(showcase.backendName)
            } else if (stepIndex + 1 < lesson.steps.size) {
                (midend.ui as? PencilUi)?.clearSelection()
                checkpoint = midend.serialise()
                stepIndex++
                selectedTool = false
                phase = initialPhaseFor(stepIndex)
                if (phase == TutorialPhase.FREE_FINISH) enterFreeFinish()
            }
            render(diffJuice = true, view = view)
        } else if (midend.statePos > prevPos && step.remainingGesture(nextSpoken) == null) {
            // Undo alone can leave a selected cell. Tapping it again would toggle pencil mode in Solo.
            restore(checkpoint)
            selectedTool = false
            recordGentleMiss(view)
            render(diffJuice = false, view = null)
        } else {
            val moved = midend.statePos > prevPos
            if (moved) checkpoint = midend.serialise()
            if (!moved && step.expectedActions.size == 1 && nextSpoken == spokenBoard) recordGentleMiss(view)
            render(diffJuice = moved, view = view)
        }
    }

    private fun refreshSpotlights() {
        val board = spokenBoard ?: return
        spotlightUnits = when {
            phase == TutorialPhase.FREE_FINISH && !canUndoFreeFinish && currentStep.gestureCoach != null ->
                currentStep.spotlightUnits.mapNotNull { it.resolve(board) }
            phase == TutorialPhase.ASK && (!currentStep.fadeScaffold || missCount >= 1) ->
                currentStep.spotlightUnits.mapNotNull { it.resolve(board) }
            else -> emptyList()
        }
    }

    private fun render(diffJuice: Boolean, view: View?) {
        (midend.ui as? PencilUi)?.selectedPencil?.let { selectedTool = it }
        val ts = boardGeometry.tileSize
        val size = game.computeSize(midend.params, midend.ui, ts)
        val snap = BoardSnapshotFactory.capture(game, midend.state, midend.ui, ts)
        boardSnapshot = snap
        if (snap == null) {
            if (vectorSink.ensureSurface(size.width, size.height)) midend.forceRedraw()
            val ds = midend.ensureDrawState(ts, vectorSink)
            val first = midend.takeFirstDraw()
            vectorSink.startDraw()
            if (first) vectorSink.rect(0, 0, size.width, size.height, 0)
            game.redraw(midend.state, midend.ui, ds, vectorSink, ts)
            if (first) vectorSink.update(0, 0, size.width, size.height)
            vectorSink.endDraw()
            backingBitmap = null
        }
        frameVersion++

        val prev = spokenBoard
        val next = game.spokenBoard(midend.state, midend.ui, ts)
        spokenBoard = next
        refreshSpotlights()

        val soundOn = storage.settings.soundEnabled
        val hapticsOn = storage.settings.hapticsEnabled
        if (phase == TutorialPhase.COMPLETED) {
            val now = SystemClock.uptimeMillis()
            unitEffects = if (storage.settings.reducedMotion) emptyList()
            else SpokenBoardDiff.buildWinWaveEffects(next, now)
            if (view != null) haptics.playSolved(view, hapticsOn)
            sound.playSolved(soundOn)
        } else if (diffJuice) {
            val diff = SpokenBoardDiff.diff(prev, next)
            val now = SystemClock.uptimeMillis()
            if (diff.changedUnits.isNotEmpty() && !storage.settings.reducedMotion) {
                unitEffects = diff.changedUnits.map {
                    UnitVisualEffect(it.left, it.top, it.width, it.height, UnitEffectKind.POP, 0L, now)
                }
            }
            if (view != null) haptics.playMoveCommit(view, hapticsOn)
            sound.playMove(soundOn, isRotate = showcase.backendName == "net")
        }
    }
}
