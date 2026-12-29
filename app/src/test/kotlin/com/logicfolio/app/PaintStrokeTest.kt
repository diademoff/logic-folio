package com.logicfolio.app

import com.logicfolio.app.session.PaintStroke
import com.logicfolio.app.session.PuzzleSessionController
import com.logicfolio.showcase.ShowcaseRegistry
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.Loopy
import name.boyle.chris.sgtpuzzles.engine.LoopySnapshot
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.Palisade
import name.boyle.chris.sgtpuzzles.engine.SgtpSave
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PaintStrokeTest {
    private fun PuzzleSessionController.moves() = SgtpSave.parse(checkNotNull(exportSgtp())).values("MOVE")

    @Test
    fun repeatedSamplesInOneGridCellMatchOneEngineTapForBothButtons() {
        val tile = 91
        for (item in ShowcaseRegistry.all) {
            if (!item.supportsDragPaint || item.game === Loopy || item.game === Palisade) continue
            for (button in listOf(Buttons.LEFT_BUTTON, Buttons.RIGHT_BUTTON)) {
                val tap = Midend.fromGameId(item.game, item.tutorial.frozenGameId)
                val drag = Midend.fromGameId(item.game, item.tutorial.frozenGameId)
                val unit = item.game.spokenBoard(tap.state, tap.ui, tile).units.first {
                    it.row > 0 && it.column > 0 && it.actions.any { action -> action.button == button }
                }
                val x = unit.left + unit.width / 2f
                val y = unit.top + unit.height / 2f
                val release = button + (Buttons.LEFT_RELEASE - Buttons.LEFT_BUTTON)
                tap.processKey(x.toInt(), y.toInt(), button, tile)
                tap.processKey(x.toInt(), y.toInt(), release, tile)
                val stroke = PaintStroke(item.game, drag, button, tile)
                stroke.line(x, y, x + 12f, y)
                stroke.line(x - 9f, y + 10f)
                assertEquals(tap.serialise().values("MOVE"), drag.serialise().values("MOVE"), item.backendName)
            }
        }
    }

    @Test
    fun diagonalThroughExactCornersVisitsOnlyTheDiagonal() {
        SessionFixture("slant").use { fixture ->
            fixture.loadLesson()
            val c = fixture.controller
            val tile = c.boardGeometry.tileSize.toFloat()
            c.onBeginStroke(1.5f * tile, 1.5f * tile, 3.5f * tile, 3.5f * tile, fixture.view)
            c.onCommitStroke(3.5f * tile, 3.5f * tile, fixture.view)
            assertEquals(listOf("\\0,0", "\\1,1", "\\2,2"), c.moves())
        }
    }

    @Test
    fun palisadeRecognizesTheSameFenceFromBothSides() {
        SessionFixture("palisade").use { fixture ->
            fixture.loadLesson()
            val c = fixture.controller
            val tile = c.boardGeometry.tileSize
            val x = tile.toFloat()
            val y = (tile / 2 + tile).toFloat()
            c.onBeginStroke(x, y - 10f, x, y + 10f, fixture.view)
            c.onDragStep(x, y + 10f, x, y - 10f, fixture.view)
            c.onCommitStroke(x, y - 10f, fixture.view)
            assertEquals(1, c.moves().size)
        }
    }

    @Test
    fun pearlPreviewsAPathBetweenCellCentersBeforeOneRelease() =
        checkNativeDrag("pearl", 1, 1, 1, 2)

    @Test
    fun tracksPreviewsAStraightStrokeBeforeOneRelease() =
        checkNativeDrag("tracks", 3, 1, 4, 1)

    private fun checkNativeDrag(backend: String, fromRow: Int, fromCol: Int, toRow: Int, toCol: Int) {
        SessionFixture(backend).use { fixture ->
            fixture.loadLesson()
            val c = fixture.controller
            val cells = checkNotNull(c.spokenBoard).units
            val from = cells.single { it.row == fromRow && it.column == fromCol }
            val to = cells.single { it.row == toRow && it.column == toCol }
            val x = from.left + from.width / 2f
            val y = from.top + from.height / 2f
            val endX = to.left + to.width / 2f
            val endY = to.top + to.height / 2f
            c.onBeginStroke(x, y, endX, endY, fixture.view)
            assertFalse(c.hud.canUndo)
            c.onCommitStroke(endX, endY, fixture.view)
            assertEquals(1, c.moves().size)
        }
    }

    @Test
    fun repeatedSamplesAndBacktrackingPaintEachCellOnce() {
        SessionFixture("slant").use { fixture ->
            fixture.loadLesson()
            val c = fixture.controller
            val view = fixture.view
            val tile = c.boardGeometry.tileSize.toFloat()
            val y = 1.5f * tile
            c.onBeginStroke(1.5f * tile, y, 1.6f * tile, y, view)
            val initialFrame = c.frameVersion
            c.onDragStep(1.6f * tile, y, 1.61f * tile, y, view)
            assertEquals(initialFrame, c.frameVersion)
            c.onDragStep(1.61f * tile, y, 3.5f * tile, y, view)
            assertEquals(initialFrame + 1, c.frameVersion)
            c.onDragStep(3.5f * tile, y, 1.5f * tile, y, view)
            assertEquals(initialFrame + 1, c.frameVersion)
            c.onCommitStroke(1.5f * tile, y, view)
            assertEquals(listOf("\\0,0", "\\1,0", "\\2,0"), c.moves())
        }
    }

    @Test
    fun cancelAndRestartForgetVisitedCellsAndDoNotPaintOutsideTheGrid() {
        SessionFixture("slant").use { fixture ->
            fixture.loadLesson()
            val c = fixture.controller
            val view = fixture.view
            val tile = c.boardGeometry.tileSize.toFloat()
            val y = 1.5f * tile
            c.onBeginStroke(y, y, 2.5f * tile, y, view)
            c.onCancelStroke()
            assertTrue(c.moves().isEmpty())
            c.secondaryMode = true
            c.onBeginStroke(-tile, y, 5f * tile, y, view)
            c.onCommitStroke(5f * tile, y, view)
            assertEquals(listOf("/0,0", "/1,0", "/2,0"), c.moves())
        }
    }

    @Test
    fun fastStrokeCoversEveryColumnBeyondTheSpokenBoardCap() {
        SessionFixture("pattern").use { fixture ->
            val c = fixture.controller
            val view = fixture.view
            val size = 30
            val clues = List(size * 2) { size }.joinToString("/")
            assertNull(c.loadFromGameIdOrSave("30x30:$clues"))
            val anchor = checkNotNull(c.spokenBoard).units.single()
            val tile = anchor.width
            val x = anchor.left - (anchor.column - 1) * tile + 0.5f * tile
            val y = anchor.top - (anchor.row - 1) * tile + 1.5f * tile
            val end = x + (size - 1) * tile
            c.onBeginStroke(x, y, end, y, view)
            c.onCommitStroke(end, y, view)
            assertEquals(List(size) { "F$it,1,1,1" }, c.moves())
        }
    }

    @Test
    fun loopyEdgesRemainDistinctWhereTheirTouchAreasOverlap() {
        SessionFixture("loopy").use { fixture ->
            fixture.loadLesson()
            val c = fixture.controller
            val view = fixture.view
            val tile = c.boardGeometry.tileSize.toFloat()
            val y = (c.boardGeometry.tileSize / 2).toFloat()
            c.onBeginStroke(y + tile * 0.5f, y, y + tile * 0.6f, y, view)
            c.onDragStep(y + tile * 0.6f, y, y + tile * 2.5f, y, view)
            c.onCommitStroke(y + tile * 2.5f, y, view)
            val top = (c.boardSnapshot as LoopySnapshot).edges.filter { it.y1 == y && it.y2 == y }
            assertEquals(listOf(0, 0, 0), top.map { it.state })
            assertEquals(3, c.moves().size)
        }
    }
}
