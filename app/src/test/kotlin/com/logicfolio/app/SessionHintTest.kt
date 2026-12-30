package com.logicfolio.app

import com.logicfolio.app.board.hintLabel
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.SPOKEN_WRONG
import name.boyle.chris.sgtpuzzles.engine.SgtpSave
import name.boyle.chris.sgtpuzzles.engine.SpokenUnit
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SessionHintTest {
    private val SpokenUnit.x get() = left + width * 0.5f
    private val SpokenUnit.y get() = top + height * 0.5f

    private fun SessionFixture.hint(): SpokenUnit {
        val saved = assertNotNull(controller.exportSgtp())
        val board = controller.spokenBoard
        assertTrue(controller.hud.canHint)
        controller.requestHint(view)
        assertNull(controller.hud.errorBanner)
        assertEquals(saved, controller.exportSgtp())
        assertEquals(board, controller.spokenBoard)
        val target = assertNotNull(controller.hintHighlight)
        assertEquals(target.text, controller.hud.hintMessage)
        return target
    }

    private fun SessionFixture.dragTo(target: SpokenUnit) {
        val source = assertNotNull(controller.hintSource)
        controller.onBeginStroke(source.x, source.y, target.x, target.y, view)
        assertEquals(target.text, controller.hud.hintMessage)
        controller.onCommitStroke(target.x, target.y, view)
        assertNull(controller.hintSource)
        assertNull(controller.hintHighlight)
    }

    @Test
    fun aRouteLongerThanTheRemainingBudgetDoesNotConsumeATurnOrCloseTheGame() = SessionFixture("flood").use {
        with(it) {
            assertNull(controller.loadFromGameIdOrSave("2x2:0112,2"))
            val last = assertNotNull(controller.spokenBoard).units.last()
            controller.onTap(last.x, last.y, false, view)
            val before = assertNotNull(controller.exportSgtp())
            controller.requestHint(view)
            assertNotNull(controller.hud.errorBanner)
            assertNull(controller.hintHighlight)
            controller.solveFull(view)
            assertNotNull(controller.hud.errorBanner)
            assertEquals(before, controller.exportSgtp())
            assertEquals(0, controller.hud.status)
            controller.undo(view)
            assertNull(controller.hud.errorBanner)
            assertEquals("yellow", hint().text)
        }
    }

    @Test
    fun activeRoutesStillExplainTheirNextMoveWithoutAddingAnotherSolution() {
        for ((name, id) in listOf("flood" to "2x2:0112,2", "inertia" to "3x2:Sbgwww")) {
            SessionFixture(name).use {
                with(it) {
                    assertNull(controller.loadFromGameIdOrSave(id))
                    controller.solveFull(view)
                    assertFalse(controller.hud.canSolve)
                    val target = hint()
                    controller.onTap(target.x, target.y, false, view)
                    if (name == "flood") assertEquals("green", hint().text)
                    else assertEquals(1, controller.hud.status)
                }
            }
        }
    }

    @Test
    fun unequalHasOnlyOneHintAndItDoesNotFillTheLastCell() = SessionFixture("unequal").use {
        with(it) {
            assertNull(controller.loadFromGameIdOrSave("3:3,1,2,1,2L,3,2,0U,1,"))
            assertFalse(assertNotNull(controller.hud.keyRequest).labels.any { key -> key.button == 'H'.code })
            hint()
            assertFalse(controller.hud.canUndo)
            assertEquals(0, controller.hud.status)
        }
    }

    @Test
    fun fillingShowsOneEraseKeyAndNamesTheSuggestedDigit() = SessionFixture("filling").use {
        with(it) {
            loadLesson()
            val keys = assertNotNull(controller.hud.keyRequest).labels
            assertEquals(listOf("Clear"), keys.filter { key -> key.name in setOf("Clear", "0") }.map { key -> key.name })
            val resources = view.resources
            assertEquals("Enter 2 in the highlighted cell", resources.hintLabel("2", "filling"))
        }
    }

    @Test
    fun aFillingHintSkipsAnUnchangedClueEvenWhenItsRegionBecomesComplete() = SessionFixture("filling").use {
        with(it) {
            loadLesson()
            val target = hint()
            assertEquals(1 to 2, target.row to target.column)
            assertEquals("2", target.text)
        }
    }

    @Test
    fun aDuplicateOfAGivenPointsToThePlayersEntry() = SessionFixture("unequal").use {
        with(it) {
            assertNull(controller.loadFromGameIdOrSave("3:3,1,2,1,2L,3,2,0U,1,"))
            val cell = assertNotNull(controller.spokenBoard).units[7]
            controller.onTap(cell.x, cell.y, false, view)
            controller.onKeyInput('1'.code, view)
            val target = hint()
            assertTrue(SPOKEN_WRONG in target.text)
            assertEquals(3 to 2, target.row to target.column)
        }
    }

    @Test
    fun anIncorrectComparisonTakesPriorityOverAnUnrelatedEmptyCell() = SessionFixture("unequal").use {
        with(it) {
            loadLesson()
            for ((index, key) in listOf(3 to '3', 4 to '1')) {
                val cell = assertNotNull(controller.spokenBoard).units[index]
                controller.onTap(cell.x, cell.y, false, view)
                controller.onKeyInput(key.code, view)
            }
            val target = hint()
            assertTrue(SPOKEN_WRONG in target.text)
            assertEquals(2, target.row)
            assertTrue(target.column in 1..2)
        }
    }

    @Test
    fun unequalHintCoversTheDigitButLeavesTheComparisonGapFree() = SessionFixture("unequal").use {
        with(it) {
            assertNull(controller.loadFromGameIdOrSave("3:3,1,2,1,2L,3,2,0U,1,"))
            val digit = hint()
            assertEquals(3 to 2, digit.row to digit.column)
            assertEquals(controller.boardGeometry.tileSize, digit.width)
            assertEquals(digit.width, digit.height)
            assertEquals("3", digit.text)
            controller.updateViewportSize(516)
            val resized = assertNotNull(controller.hintHighlight)
            assertEquals(controller.boardGeometry.tileSize, resized.width)
            assertEquals(resized.width, resized.height)
            assertEquals("3", resized.text)
        }
    }

    @Test
    fun duplicateNumbersAreReportedBeforeGivingAnotherDigit() {
        for (name in listOf("towers", "keen")) SessionFixture(name).use {
            with(it) {
                loadLesson()
                for (cell in assertNotNull(controller.spokenBoard).units.take(2)) {
                    controller.onTap(cell.x, cell.y, false, view)
                    controller.onKeyInput('3'.code, view)
                }
                val wrong = assertNotNull(controller.spokenBoard).units.take(2)
                assertTrue(wrong.all { cell -> SPOKEN_WRONG in cell.text }, "$name $wrong")
                assertTrue(SPOKEN_WRONG in hint().text)
                controller.undo(view)
                assertNull(controller.hintHighlight)
                assertFalse(SPOKEN_WRONG in assertNotNull(controller.spokenBoard).units[1].text)
            }
        }
    }

    @Test
    fun floodHintsGivePlayableColorsInOrder() = SessionFixture("flood").use {
        with(it) {
            assertNull(controller.loadFromGameIdOrSave("2x2:0112,2"))
            for (color in listOf("yellow", "green")) {
                val target = hint()
                assertEquals(color, target.text)
                assertNull(controller.hintSource)
                controller.onTap(target.x, target.y, false, view)
                assertEquals(color, assertNotNull(controller.spokenBoard).units.first().text)
            }
            assertEquals(1, controller.hud.status)
        }
    }

    @Test
    fun inertiaHintNamesTheSlideAndPointsAtItsLandingSquare() = SessionFixture("inertia").use {
        with(it) {
            assertNull(controller.loadFromGameIdOrSave("3x2:Sbgwww"))
            val target = hint()
            assertEquals("right", target.text)
            assertEquals(1 to 3, target.row to target.column)
            controller.onTap(target.x, target.y, false, view)
            assertEquals(1, controller.hud.status)
        }
    }

    @Test
    fun gamesWithoutTheirRequiredSolutionDataDoNotOfferSolverActions() {
        for ((name, id) in listOf("netslide" to "3x3m1:c159d6234", "untangle" to "4:0-1,0-2,1-2,1-3,2-3")) {
            SessionFixture(name).use {
                with(it) {
                    assertNull(controller.loadFromGameIdOrSave(id))
                    assertEquals(0, controller.hud.status)
                    assertFalse(controller.hud.canSolve, name)
                    assertFalse(controller.hud.canHint, name)
                    controller.requestHint(view)
                    controller.solveFull(view)
                    assertNull(controller.hud.errorBanner)
                }
            }
        }
    }

    @Test
    fun aHintRemainsPlayableWhenItsCaptionChangesTheBoardSize() = SessionFixture("guess").use {
        with(it) {
            assertNull(controller.loadFromGameIdOrSave("c3p3g5Bm:670e5d"))
            val first = hint()
            val oldSize = controller.boardGeometry.tileSize
            controller.updateViewportSize(480)
            assertTrue(oldSize != controller.boardGeometry.tileSize)
            val target = assertNotNull(controller.hintHighlight)
            assertEquals(first.text, target.text)
            assertTrue(target.left != first.left)
            dragTo(target)
            val next = hint()
            assertEquals("yellow", next.text)
        }
    }

    @Test
    fun guessHintsSkipCorrectDraftPegsAndEndAtSubmit() = SessionFixture("guess").use {
        with(it) {
            assertNull(controller.loadFromGameIdOrSave("c3p3g5Bm:670e5d"))
            for (color in listOf("red", "yellow", "yellow")) {
                controller.secondaryMode = true
                val peg = hint()
                assertFalse(controller.secondaryMode)
                assertEquals(color, peg.text)
                assertEquals(color, controller.hintSource?.text)
                dragTo(peg)
            }
            controller.secondaryMode = true
            val submit = hint()
            assertFalse(controller.secondaryMode)
            assertNull(controller.hintSource)
            assertEquals("Submit", submit.text)
            controller.onTap(submit.x, submit.y, false, view)
            assertEquals(1, controller.hud.status)
        }
    }

    @Test
    fun untangleHintMovesOneVertexToItsOwnSolutionPosition() = SessionFixture("untangle").use {
        with(it) {
            controller.startNewGame("6", "42")
            val game = showcase.game
            val copy = Midend.fromSave(game, SgtpSave.parse(assertNotNull(controller.exportSgtp())))
            assertNull(copy.solveAttempt())
            val answer = game.spokenBoard(copy.state, copy.ui, controller.boardGeometry.tileSize)
            val target = hint()
            val source = assertNotNull(controller.hintSource)
            val vertex = assertNotNull(controller.spokenBoard).units.indexOf(source)
            assertTrue(vertex >= 0)
            assertFalse(source.x == target.x && source.y == target.y)
            assertEquals(answer.units[vertex].x, target.x)
            assertEquals(answer.units[vertex].y, target.y)
            dragTo(target)
            val moved = assertNotNull(controller.spokenBoard).units[vertex]
            assertEquals(target.x, moved.x)
            assertEquals(target.y, moved.y)
        }
    }
}
