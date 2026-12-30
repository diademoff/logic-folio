package com.logicfolio.app

import android.view.View
import androidx.compose.ui.geometry.Offset
import com.logicfolio.app.audio.PuzzleSoundEngine
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.tutorial.TutorialPhase
import com.logicfolio.app.tutorial.TutorialSessionController
import com.logicfolio.showcase.ExpectedTutorialAction
import com.logicfolio.showcase.GestureCoach
import com.logicfolio.showcase.GestureEffect
import com.logicfolio.showcase.ShowcaseRegistry
import com.logicfolio.showcase.UnitSelector
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.Buttons
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class TutorialControllerTest {
    private val context = RuntimeEnvironment.getApplication()
    private val view = View(context)
    private val storage = FolioStorage(context).apply {
        updateSettings { it.copy(hapticsEnabled = false, soundEnabled = false, reducedMotion = true) }
    }
    private val haptics = PuzzleHapticsEngine(context)
    private val sound = PuzzleSoundEngine(context)

    @After
    fun release() = sound.release()

    private fun lesson(name: String, run: TutorialSessionController.() -> Unit) {
        val item = requireNotNull(ShowcaseRegistry.byBackend(name))
        val palette = item.paletteMapper.resolve(item.game, isDark = false)
        val session = TutorialSessionController(item, palette, storage, haptics, sound)
        try {
            session.run()
        } finally {
            session.dispose()
        }
    }

    @Test
    fun solvingKeysCannotCompleteALesson() {
        for ((name, key) in listOf("unequal" to 'H', "bridges" to 'H', "net" to 'J')) lesson(name) {
            acknowledgeExplain(view)
            val before = spokenBoard
            assertTrue(keyRequest.labels.none { it.button == key.code }, name)
            onKeyInput(key.code, view)
            assertEquals(before, spokenBoard, name)
            assertEquals(TutorialPhase.ASK, phase, name)
        }
    }

    @Test
    fun changingToolsInALessonKeepsTheTargetUntilTheNextStep() {
        for (name in listOf("towers", "solo", "keen", "unequal", "undead")) lesson(name) {
            acknowledgeExplain(view)
            val (select, enter) = currentStep.expectedActions
            secondaryMode = true
            perform(select)
            assertTrue(activeGestureCoach is GestureCoach.LongPress, name)
            secondaryMode = false
            assertEquals(null, activeGestureCoach, name)
            perform(enter)
            assertEquals(TutorialPhase.FREE_FINISH, phase, name)
            val before = spokenBoard
            onKeyInput(if (name == "undead") 'G'.code else '2'.code, view)
            assertEquals(before, spokenBoard, name)
            assertTrue(!canUndoFreeFinish, name)
        }
    }

    @Test
    fun followingTheHoldPromptDoesNotInviteATapThatReversesIt() {
        for (name in listOf("towers", "solo", "keen", "unequal", "undead")) lesson(name) {
            acknowledgeExplain(view)
            secondaryMode = true
            val hold = activeGestureCoach as GestureCoach.LongPress
            perform(ExpectedTutorialAction(hold.target, Buttons.RIGHT_BUTTON))
            assertTrue(!secondaryMode, name)
            assertEquals(null, activeGestureCoach, name)
            perform(currentStep.expectedActions.last())
            assertEquals(TutorialPhase.FREE_FINISH, phase, name)
        }
    }

    @Test
    fun aPencilMarkCannotCountAsTheAnswerInALesson() {
        for (name in listOf("towers", "solo", "keen", "unequal", "undead")) lesson(name) {
            acknowledgeExplain(view)
            val (select, enter) = currentStep.expectedActions
            perform(select)
            secondaryMode = true
            perform(enter)
            assertEquals(TutorialPhase.ASK, phase, name)
        }
    }

    @Test
    fun stoppingALessonInvalidatesAPendingPressBeforeItReachesTheBoard() = lesson("mines") {
        acknowledgeExplain(view)
        val press = currentStep.expectedActions.first()
        val version = frameVersion
        onStop()
        assertTrue(frameVersion != version)
        perform(press)
        assertEquals(TutorialPhase.ASK, phase)
        onResume()
        perform(press)
        assertEquals(1, stepIndex)
        assertEquals(TutorialPhase.EXPLAIN, phase)
    }

    @Test
    fun stoppingALessonDropsTheDrawingSurfaceWithoutLosingItsStep() = lesson("flip") {
        acknowledgeExplain(view)
        val before = phase
        val image = checkNotNull(backingBitmap)
        onStop()
        assertEquals(null, backingBitmap)
        onResume()
        assertTrue(checkNotNull(backingBitmap) !== image)
        assertEquals(before, phase)
    }

    @Test
    fun allLessonsFinishWithBoardGesturesAndVisibleKeys() {
        val failures = mutableListOf<String>()
        for (item in ShowcaseRegistry.all) {
            lesson(item.backendName) {
                for ((index, step) in item.tutorial.steps.withIndex()) {
                    val location = "${item.backendName} step ${index + 1}"
                    assertEquals(index, stepIndex, location)
                    if (step.explainKey != null) {
                        assertEquals(TutorialPhase.EXPLAIN, phase, location)
                        assertTrue(spotlightUnits.isEmpty(), location)
                        acknowledgeExplain(view)
                    }
                    if (step.allowAnyValidMove) {
                        assertEquals(TutorialPhase.FREE_FINISH, phase, location)
                        resetFreeFinish(view)
                    } else {
                        assertEquals(TutorialPhase.ASK, phase, location)
                        if (!step.fadeScaffold) {
                            assertEquals(step.spotlightUnits.size, spotlightUnits.size, location)
                            assertNotNull(activeGestureCoach, location)
                        }
                    }
                    val actions = if (step.allowAnyValidMove) item.tutorial.freeFinishSolution else step.expectedActions
                    for (action in actions) {
                        if (phase == TutorialPhase.COMPLETED) break
                        perform(action)
                    }
                }
                if (phase != TutorialPhase.COMPLETED || !storage.loadStats(item.backendName).tutorialCompleted) {
                    failures += "${item.backendName} at $phase step ${stepIndex + 1}"
                }
            }
        }
        assertTrue(failures.isEmpty(), "Unfinished lessons: $failures")
    }

    @Test
    fun flagModeShowsATapThatPlacesTheRequestedFlag() = lesson("mines") {
        acknowledgeExplain(view)
        val target = UnitSelector.GridCell(3, 3)
        assertEquals(GestureCoach.LongPress(target), activeGestureCoach)
        secondaryMode = true
        assertEquals(GestureCoach.Tap(target), activeGestureCoach)
        perform(ExpectedTutorialAction(target, Buttons.LEFT_BUTTON))
        assertEquals(1, stepIndex)
        assertEquals(TutorialPhase.EXPLAIN, phase)
        assertTrue(!secondaryMode)
    }

    @Test
    fun alternateModeKeepsTheHoldOnTheSharedEdge() = lesson("galaxies") {
        acknowledgeExplain(view)
        secondaryMode = true
        val coach = activeGestureCoach as GestureCoach.LongPress
        perform(ExpectedTutorialAction(coach.target, Buttons.RIGHT_BUTTON))
        assertEquals(TutorialPhase.FREE_FINISH, phase)
    }

    @Test
    fun oneStepFreeLessonsExplainAndPointToTheActualTarget() {
        lesson("sixteen") {
            assertEquals(TutorialPhase.EXPLAIN, phase)
            acknowledgeExplain(view)
            assertEquals(TutorialPhase.FREE_FINISH, phase)
            val arrow = center(UnitSelector.GridCell(1, 3)) + Offset(boardGeometry.tileSize.toFloat(), 0f)
            val coach = activeGestureCoach as GestureCoach.Tap
            assertEquals(arrow, center(coach.target))
            assertTrue(spotlightUnits.isNotEmpty())
            secondaryMode = true
            assertEquals(GestureCoach.LongPress(coach.target), activeGestureCoach)
            perform(ExpectedTutorialAction(coach.target, Buttons.RIGHT_BUTTON))
            assertEquals(TutorialPhase.COMPLETED, phase)
        }
        lesson("untangle") {
            assertEquals(TutorialPhase.EXPLAIN, phase)
            acknowledgeExplain(view)
            assertEquals(TutorialPhase.FREE_FINISH, phase)
            val coach = activeGestureCoach as GestureCoach.Drag
            assertEquals(center(UnitSelector.ByIndex(0)), center(coach.from))
            val centroid = (1..3).map { center(UnitSelector.ByIndex(it)) }.reduce(Offset::plus) / 3f
            assertTrue((centroid - center(coach.to)).getDistance() <= 1.5f)
            assertTrue(spotlightUnits.isNotEmpty())
        }
    }

    @Test
    fun firstFreeMoveCanBeReset() = lesson("sixteen") {
        if (phase == TutorialPhase.EXPLAIN) acknowledgeExplain(view)
        val before = spokenBoard
        val wrongRow = center(UnitSelector.GridCell(2, 1)) - Offset(boardGeometry.tileSize.toFloat(), 0f)
        onTap(wrongRow.x, wrongRow.y, false, view)
        assertNotEquals(before, spokenBoard)
        resetFreeFinish(view)
        assertEquals(before, spokenBoard)
        perform(showcase.tutorial.freeFinishSolution.single())
        assertEquals(TutorialPhase.COMPLETED, phase)
    }

    @Test
    fun aDragOutsideTheStepCannotChangeTheBoard() = lesson("pearl") {
        acknowledgeExplain(view)
        val before = spokenBoard
        val action = ExpectedTutorialAction(
            UnitSelector.GridCell(5, 1), Buttons.LEFT_BUTTON, UnitSelector.GridCell(5, 2),
        )
        perform(action)
        assertEquals(TutorialPhase.ASK, phase)
        assertEquals(before, spokenBoard)
        assertNotNull(nudgeKey)
    }

    @Test
    fun cancellingTheWinningJumpRestoresTheSmallPegsBoard() = lesson("pegs") {
        acknowledgeExplain(view)
        val before = spokenBoard
        val jump = currentStep.expectedActions.single()
        val peg = center(jump.target)
        val hole = center(requireNotNull(jump.dragTo))
        onBeginStroke(peg.x, peg.y, hole.x, hole.y, view)
        onCancelStroke()
        assertEquals(before, spokenBoard)
        assertEquals(TutorialPhase.ASK, phase)
        perform(jump)
        assertEquals(TutorialPhase.COMPLETED, phase)
    }

    @Test
    fun wrongDigitPromptsThePlayerAndAllowsAnotherAttempt() = lesson("solo") {
        acknowledgeExplain(view)
        val (select, enter) = currentStep.expectedActions
        perform(select)
        perform(enter.copy(button = '2'.code))
        assertEquals(TutorialPhase.ASK, phase)
        assertNotNull(nudgeKey)
        perform(select)
        perform(enter)
        assertEquals(TutorialPhase.FREE_FINISH, phase)
    }

    @Test
    fun pearlShowsTheSecondSegmentAfterTheFirstDrag() = lesson("pearl") {
        acknowledgeExplain(view)
        val (right, down) = currentStep.expectedActions
        perform(right)
        assertEquals(TutorialPhase.ASK, phase)
        assertEquals(GestureCoach.Drag(down.target, requireNotNull(down.dragTo)), activeGestureCoach)
        val firstLine = spokenBoard
        perform(right.copy(target = UnitSelector.GridCell(2, 1), dragTo = UnitSelector.GridCell(2, 2)))
        assertEquals(firstLine, spokenBoard)
        perform(down)
        assertEquals(TutorialPhase.FREE_FINISH, phase)
    }

    @Test
    fun pearlRejectsAClosedSquareAndAcceptsJustTheRequestedCorner() = lesson("pearl") {
        acknowledgeExplain(view)
        val before = spokenBoard
        val right = center(UnitSelector.GridCell(1, 2))
        val corner = center(UnitSelector.GridCell(1, 1))
        val below = center(UnitSelector.GridCell(2, 1))
        val diagonal = center(UnitSelector.GridCell(2, 2))
        onBeginStroke(right.x, right.y, corner.x, corner.y, view)
        onDragStep(below.x, below.y)
        onDragStep(diagonal.x, diagonal.y)
        onDragStep(right.x, right.y)
        onCommitStroke(right.x, right.y, view)
        assertEquals(TutorialPhase.ASK, phase)
        assertEquals(before, spokenBoard)
        assertNotNull(nudgeKey)

        onBeginStroke(right.x, right.y, corner.x, corner.y, view)
        onDragStep(below.x, below.y)
        onCommitStroke(below.x, below.y, view)
        assertEquals(TutorialPhase.FREE_FINISH, phase)
    }

    @Test
    fun pearlRejectsExtraSegmentsBeforeSavingTheFirstLine() = lesson("pearl") {
        acknowledgeExplain(view)
        val before = spokenBoard
        val corner = center(UnitSelector.GridCell(1, 1))
        val right = center(UnitSelector.GridCell(1, 2))
        onBeginStroke(corner.x, corner.y, right.x, right.y, view)
        val detour = (3..4).map { center(UnitSelector.GridCell(1, it)) } +
            (4 downTo 1).map { center(UnitSelector.GridCell(2, it)) }
        for (point in detour) onDragStep(point.x, point.y)
        onCommitStroke(detour.last().x, detour.last().y, view)
        assertEquals(TutorialPhase.ASK, phase)
        assertEquals(before, spokenBoard)
        assertNotNull(nudgeKey)
    }

    @Test
    fun rectAcceptsTheRequestedRectangleWithTheCursorAtEitherEnd() {
        lesson("rect") {
            acknowledgeExplain(view)
            pressKeys(Buttons.CURSOR_SELECT, Buttons.CURSOR_SELECT, Buttons.CURSOR_RIGHT, Buttons.CURSOR_SELECT)
            assertEquals(TutorialPhase.FREE_FINISH, phase)
        }
        lesson("rect") {
            acknowledgeExplain(view)
            pressKeys(Buttons.CURSOR_SELECT, Buttons.CURSOR_RIGHT, Buttons.CURSOR_SELECT)
            pressKeys(Buttons.CURSOR_LEFT, Buttons.CURSOR_SELECT)
            assertEquals(TutorialPhase.FREE_FINISH, phase)
        }
    }

    @Test
    fun loopyAcceptsTheLineOnTheFocusedEdge() = lesson("loopy") {
        acknowledgeExplain(view)
        repeat(3) { onKeyInput(Buttons.CURSOR_UP, view) }
        val edge = currentStep.expectedActions.single().target.resolve(requireNotNull(spokenBoard))
        assertTrue("cursor" in requireNotNull(edge).text)
        onKeyInput(Buttons.CURSOR_SELECT, view)
        assertEquals(1, stepIndex)
        assertEquals(TutorialPhase.EXPLAIN, phase)
        acknowledgeExplain(view)
        perform(currentStep.expectedActions.single())
        assertEquals(TutorialPhase.FREE_FINISH, phase)
    }

    @Test
    fun fillingHasOneEraseKeyInTheLesson() = lesson("filling") {
        assertTrue(keyRequest.labels.none { it.name == "0" })
        assertTrue(keyRequest.labels.any { it.name == "Clear" })
    }

    @Test
    fun fillingRejectsExtraCellsSelectedWithTheCursor() = lesson("filling") {
        acknowledgeExplain(view)
        val before = spokenBoard
        pressKeys(Buttons.CURSOR_RIGHT, Buttons.CURSOR_SELECT, Buttons.CURSOR_RIGHT, '2'.code)
        assertEquals(TutorialPhase.ASK, phase)
        assertEquals(before, spokenBoard)
        assertNotNull(nudgeKey)
        // A separate group can be valid on the board but outside the question.
        pressKeys(
            Buttons.CURSOR_RIGHT, Buttons.CURSOR_SELECT2, Buttons.CURSOR_DOWN,
            Buttons.CURSOR_DOWN, Buttons.CURSOR_SELECT2, '2'.code,
        )
        assertEquals(TutorialPhase.ASK, phase)
        assertEquals(before, spokenBoard)
        pressKeys(Buttons.CURSOR_RIGHT, '2'.code)
        assertEquals(TutorialPhase.FREE_FINISH, phase)
    }

    @Test
    fun guessUndoRestoresTheGuidedPegBeforeAnotherAttempt() = lesson("guess") {
        acknowledgeExplain(view)
        perform(currentStep.expectedActions.single())
        assertEquals(TutorialPhase.FREE_FINISH, phase)
        val draft = spokenBoard
        val (middle, last, submit) = showcase.tutorial.freeFinishSolution
        perform(middle.copy(target = UnitSelector.ByTextPrefix("red")))
        perform(last)
        perform(submit)
        assertTrue(canUndoFreeFinish)
        undoInFreeFinish(view)
        assertEquals(draft, spokenBoard)
        assertTrue(!canUndoFreeFinish)
        showcase.tutorial.freeFinishSolution.forEach { perform(it) }
        assertEquals(TutorialPhase.COMPLETED, phase)
    }

    @Test
    fun floodAcceptsTheColorSelectedWithTheCursor() = lesson("flood") {
        acknowledgeExplain(view)
        pressKeys(Buttons.CURSOR_RIGHT, Buttons.CURSOR_SELECT)
        assertEquals(TutorialPhase.FREE_FINISH, phase)
    }

    @Test
    fun pearlKeepsTheFirstLineWhenTheCursorStopsOnTheCorner() {
        fun checkTurn(start: Int, back: Int, next: Int, target: UnitSelector.GridCell) {
            lesson("pearl") {
                acknowledgeExplain(view)
                pressKeys(Buttons.CURSOR_SELECT, start, Buttons.CURSOR_SELECT, back, Buttons.CURSOR_SELECT)
                val corner = UnitSelector.GridCell(1, 1)
                val firstLine = requireNotNull(corner.resolve(requireNotNull(spokenBoard))).text
                assertTrue("line" in firstLine && "cursor" in firstLine, firstLine)
                assertEquals(TutorialPhase.ASK, phase)
                assertEquals(GestureCoach.Drag(corner, target), activeGestureCoach)
                pressKeys(Buttons.CURSOR_SELECT, next, Buttons.CURSOR_SELECT)
                assertEquals(TutorialPhase.FREE_FINISH, phase)
            }
        }
        checkTurn(Buttons.CURSOR_RIGHT, Buttons.CURSOR_LEFT, Buttons.CURSOR_DOWN, UnitSelector.GridCell(2, 1))
        checkTurn(Buttons.CURSOR_DOWN, Buttons.CURSOR_UP, Buttons.CURSOR_RIGHT, UnitSelector.GridCell(1, 2))
    }

    private fun TutorialSessionController.pressKeys(vararg buttons: Int) {
        for (button in buttons) onKeyInput(button, view)
    }

    @Test
    fun oneUndoRevertsTheEntireFreePaintStroke() = lesson("unruly") {
        acknowledgeExplain(view)
        perform(currentStep.expectedActions.single())
        val before = spokenBoard
        val left = UnitSelector.GridCell(1, 1)
        val right = UnitSelector.GridCell(1, 2)
        secondaryMode = true
        perform(ExpectedTutorialAction(left, Buttons.LEFT_BUTTON, right))
        val painted = requireNotNull(spokenBoard)
        assertEquals("white", left.resolve(painted)?.text)
        assertEquals("white", right.resolve(painted)?.text)
        assertTrue(canUndoFreeFinish)
        undoInFreeFinish(view)
        assertEquals(before, spokenBoard)
        assertTrue(!canUndoFreeFinish)
    }

    private fun TutorialSessionController.center(target: UnitSelector): Offset {
        val unit = requireNotNull(target.resolve(requireNotNull(spokenBoard))) { "${showcase.backendName}: $target" }
        return Offset((unit.left + unit.width / 2).toFloat(), (unit.top + unit.height / 2).toFloat())
    }

    private fun TutorialSessionController.perform(action: ExpectedTutorialAction) {
        if (!Buttons.isMouseDown(action.button)) {
            assertTrue(keyRequest.labels.any { !it.needsArrows && it.button == action.button }, showcase.backendName)
            onKeyInput(action.button, view)
            return
        }
        val effects = action.effectsFor(showcase.inputMode, checkNotNull(spokenBoard))
        for (effect in effects) {
            when (effect) {
                is GestureEffect.PrimaryTap -> onTap(effect.x, effect.y, false, view)
                is GestureEffect.SecondaryLongPress -> onTap(effect.x, effect.y, true, view)
                is GestureEffect.BeginStroke -> onBeginStroke(effect.downX, effect.downY, effect.moveX, effect.moveY, view)
                is GestureEffect.DragStep -> onDragStep(effect.toX, effect.toY)
                is GestureEffect.CommitStroke -> onCommitStroke(effect.x, effect.y, view)
                GestureEffect.CancelLongPressTimer -> Unit
                else -> error("Unexpected $effect while playing ${showcase.backendName}")
            }
        }
    }
}
