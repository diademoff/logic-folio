package com.logicfolio.showcase

import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.Game
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.SpokenBoard
import name.boyle.chris.sgtpuzzles.engine.SpokenUnit

/**
 * Identifies a [SpokenUnit] on a board by 1-based grid coordinates, stable spoken prefix
 * (for non-grid units such as Loopy edges or Tents clues), or explicit index.
 */
sealed interface UnitSelector {
    data class GridCell(val row: Int, val column: Int) : UnitSelector {
        init {
            require(row >= 1 && column >= 1) { "GridCell uses 1-based coordinates" }
        }
    }

    data class ByTextPrefix(val prefix: String) : UnitSelector
    data class ByIndex(val index: Int) : UnitSelector
    data class Offset(val anchor: GridCell, val columns: Int, val rows: Int = 0) : UnitSelector
    data class Centroid(val vertices: List<UnitSelector>) : UnitSelector

    fun resolve(board: SpokenBoard): SpokenUnit? {
        return when (this) {
            is GridCell -> board.units.firstOrNull { it.row == row && it.column == column }
            is ByTextPrefix -> board.units.firstOrNull { it.text.startsWith(prefix) }
            is ByIndex -> board.units.getOrNull(index)
            is Offset -> anchor.resolve(board)?.let {
                it.copy(left = it.left + columns * it.width, top = it.top + rows * it.height)
            }
            is Centroid -> {
                val points = vertices.map { it.resolve(board) ?: return null }
                val first = points.firstOrNull() ?: return null
                first.copy(
                    left = points.sumOf { it.left + it.width / 2 } / points.size - first.width / 2,
                    top = points.sumOf { it.top + it.height / 2 } / points.size - first.height / 2,
                )
            }
        }
    }
}

sealed interface GestureCoach {
    data class Tap(val target: UnitSelector) : GestureCoach
    data class TapEdge(val from: UnitSelector, val to: UnitSelector) : GestureCoach
    data class Drag(val from: UnitSelector, val to: UnitSelector) : GestureCoach
    data class LongPress(val target: UnitSelector) : GestureCoach
}

/** Compare the move independently of keyboard focus, keeping any error marker. */
internal val SpokenUnit.textWithoutCursor: String
    get() = text.removeSuffix(", cursor")

/** Match complete fields so "slash" cannot match "backslash" or "4" match "pencil 4". */
internal fun cellContains(row: Int, column: Int, field: String): (SpokenBoard, Int) -> Boolean {
    val cell = UnitSelector.GridCell(row, column)
    return { board, _ -> cell.resolve(board)?.text?.splitToSequence(", ")?.contains(field) == true }
}

data class ExpectedTutorialAction(
    val target: UnitSelector,
    val button: Int,
    val dragTo: UnitSelector? = null,
    /** When true with [dragTo], clicks the edge midpoint between [target] and [dragTo] (e.g., Galaxies walls). */
    val clickEdgeMidpoint: Boolean = false,
)

data class TutorialStep(
    val titleKey: TextKey,
    val bodyKey: TextKey,
    /** Optional concise rule statement shown in the EXPLAIN beat before asking the player to act. */
    val explainKey: TextKey? = null,
    val spotlightUnits: List<UnitSelector>,
    val allowedInputUnits: List<UnitSelector> = emptyList(),
    val allowAnyValidMove: Boolean = false,
    val expectedActions: List<ExpectedTutorialAction> = emptyList(),
    val isStepSatisfied: (SpokenBoard, Int) -> Boolean,
    val wrongMoveHintKey: TextKey? = null,
    /** When true, hides the spotlight/coach during ASK until the player misses twice (fading scaffolding). */
    val fadeScaffold: Boolean = false,
    val gestureCoach: GestureCoach? = null,
    /** The next gesture when part of a multi-move answer is already on the board. */
    val remainingGesture: (SpokenBoard) -> GestureCoach? = { null },
)

data class TutorialLesson(
    val id: String,
    val backendName: String,
    val frozenGameId: String,
    val steps: List<TutorialStep>,
    val freeFinishSolution: List<ExpectedTutorialAction> = emptyList(),
)

/**
 * Pure-JVM liveness verifier for [TutorialLesson].
 *
 * Replays every guided step's [TutorialStep.expectedActions] and (when not already solved)
 * [TutorialLesson.freeFinishSolution] on a real [Midend.fromGameId] to check the scripted path.
 */
object TutorialLivenessVerifier {

    fun verify(game: Game, lesson: TutorialLesson) {
        val validationError = Midend.validateGameId(game, lesson.frozenGameId, isSeed = false)
        require(validationError == null) {
            "Invalid frozenGameId for ${lesson.id}: $validationError"
        }
        val midend = Midend.fromGameId(game, lesson.frozenGameId)
        val tileSize = game.preferredTileSize

        for ((index, step) in lesson.steps.withIndex()) {
            if (step.allowAnyValidMove) continue
            require(step.expectedActions.isNotEmpty()) {
                "Guided step $index in ${lesson.id} must declare expectedActions"
            }
            for (action in step.expectedActions) {
                val before = game.spokenBoard(midend.state, midend.ui, tileSize)
                require(!step.isStepSatisfied(before, midend.status())) {
                    "Guided step $index in ${lesson.id} accepted an incomplete answer"
                }
                applyAction(midend, game, action, tileSize)
            }
            val spoken = game.spokenBoard(midend.state, midend.ui, tileSize)
            require(step.isStepSatisfied(spoken, midend.status())) {
                "Guided step $index in ${lesson.id} not satisfied after replaying expectedActions"
            }
        }

        if (midend.status() != 1) {
            require(lesson.freeFinishSolution.isNotEmpty()) {
                "Lesson ${lesson.id} did not reach status=1 after guided steps and has empty freeFinishSolution"
            }
            for (action in lesson.freeFinishSolution) {
                applyAction(midend, game, action, tileSize)
            }
        }
        require(midend.status() == 1) {
            "Lesson ${lesson.id} ended at status=${midend.status()}, expected 1 (solved)"
        }
    }

    fun applyAction(midend: Midend, game: Game, action: ExpectedTutorialAction, tileSize: Int) {
        val spoken = game.spokenBoard(midend.state, midend.ui, tileSize)
        val fromUnit = requireNotNull(action.target.resolve(spoken)) {
            "Could not resolve target ${action.target} on ${game.backendName}"
        }
        val fx = fromUnit.left + fromUnit.width / 2
        val fy = fromUnit.top + fromUnit.height / 2

        if (action.dragTo != null && action.clickEdgeMidpoint && Buttons.isMouseDown(action.button)) {
            val toUnit = requireNotNull(action.dragTo.resolve(spoken)) {
                "Could not resolve midpoint partner ${action.dragTo} on ${game.backendName}"
            }
            val mx = (fx + toUnit.left + toUnit.width / 2) / 2
            val my = (fy + toUnit.top + toUnit.height / 2) / 2
            val relBtn = action.button + (Buttons.LEFT_RELEASE - Buttons.LEFT_BUTTON)
            midend.processKey(mx, my, action.button, tileSize)
            midend.processKey(mx, my, relBtn, tileSize)
        } else if (action.dragTo != null && Buttons.isMouseDown(action.button)) {
            val toUnit = requireNotNull(action.dragTo.resolve(spoken)) {
                "Could not resolve dragTo ${action.dragTo} on ${game.backendName}"
            }
            val tx = toUnit.left + toUnit.width / 2
            val ty = toUnit.top + toUnit.height / 2
            val dragBtn = action.button + (Buttons.LEFT_DRAG - Buttons.LEFT_BUTTON)
            val relBtn = action.button + (Buttons.LEFT_RELEASE - Buttons.LEFT_BUTTON)
            midend.processKey(fx, fy, action.button, tileSize)
            midend.processKey(tx, ty, dragBtn, tileSize)
            midend.processKey(tx, ty, relBtn, tileSize)
        } else if (Buttons.isMouseDown(action.button)) {
            val relBtn = action.button + (Buttons.LEFT_RELEASE - Buttons.LEFT_BUTTON)
            midend.processKey(fx, fy, action.button, tileSize)
            midend.processKey(fx, fy, relBtn, tileSize)
        } else {
            midend.processKey(fx, fy, action.button, tileSize)
        }
    }
}
