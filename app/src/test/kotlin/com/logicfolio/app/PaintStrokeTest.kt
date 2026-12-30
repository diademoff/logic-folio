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
    fun straightPalisadeStrokesFollowOnlyTheFenceAtAnySampleRate() {
        val vertical = listOf("F1,0,8F0,0,2", "F1,1,8F0,1,2")
        val horizontal = listOf("F0,1,1F0,0,4", "F1,1,1F1,0,4")
        for (tile in listOf(95, 96)) for (offset in -1..1) for (samples in listOf(1, 7, 96)) {
            val edge = (tile / 2 + tile + offset).toFloat()
            val start = tile / 2 + tile * 0.5f
            fun paint(alongColumn: Boolean, reverse: Boolean): List<String> {
                val game = Midend.fromGameId(Palisade, "3x3n3:3b3b3")
                val stroke = PaintStroke(Palisade, game, Buttons.LEFT_BUTTON, tile)
                fun pos(i: Int) = start + tile * (if (reverse) samples - i else i).toFloat() / samples
                for (i in 0 until samples) {
                    if (alongColumn) stroke.line(edge, pos(i), edge, pos(i + 1))
                    else stroke.line(pos(i), edge, pos(i + 1), edge)
                }
                return game.serialise().values("MOVE")
            }
            val trace = "tile=$tile offset=$offset samples=$samples"
            assertEquals(vertical, paint(alongColumn = true, reverse = false), trace)
            assertEquals(horizontal, paint(alongColumn = false, reverse = false), trace)
            assertEquals(vertical.reversed(), paint(alongColumn = true, reverse = true), trace)
            assertEquals(horizontal.reversed(), paint(alongColumn = false, reverse = true), trace)
        }
    }

    @Test
    fun shortPalisadeStrokesReachBothSidesOfAVertex() {
        val vertical = listOf("F1,0,8F0,0,2", "F1,1,8F0,1,2")
        val horizontal = listOf("F0,1,1F0,0,4", "F1,1,1F1,0,4")
        // The vertex at 144 meets the two fence boxes at 120 and 168.
        val paths = listOf(
            listOf(121, 167), listOf(143, 145), (121..167).toList(),
            listOf(121, 168), listOf(121, 167, 168), listOf(120, 168), (120..168).toList(),
        )
        for (samples in paths) {
            fun paint(alongColumn: Boolean, points: List<Int>): List<String> {
                val game = Midend.fromGameId(Palisade, "3x3n3:3b3b3")
                val stroke = PaintStroke(Palisade, game, Buttons.LEFT_BUTTON, 96)
                points.zipWithNext { a, b ->
                    if (alongColumn) stroke.line(144f, a.toFloat(), 144f, b.toFloat())
                    else stroke.line(a.toFloat(), 144f, b.toFloat(), 144f)
                }
                return game.serialise().values("MOVE")
            }
            assertEquals(vertical, paint(true, samples), "vertical $samples")
            assertEquals(horizontal, paint(false, samples), "horizontal $samples")
            assertEquals(vertical.reversed(), paint(true, samples.reversed()), "up $samples")
            assertEquals(horizontal.reversed(), paint(false, samples.reversed()), "left $samples")
        }
    }

    @Test
    fun palisadeCanTurnAndRetraceBetweenExactFenceBoundaries() {
        for (tile in listOf(95, 96)) {
            val game = Midend.fromGameId(Palisade, "3x3n3:3b3b3")
            val stroke = PaintStroke(Palisade, game, Buttons.RIGHT_BUTTON, tile)
            val vertex = (tile / 2 + tile).toFloat()
            val boundary = vertex + tile / 4f
            assertTrue(stroke.line(vertex, boundary, vertex, vertex))
            assertTrue(stroke.line(boundary, vertex))
            assertFalse(stroke.line(vertex, vertex))
            assertFalse(stroke.line(vertex, boundary))
            assertEquals(listOf("F1,1,128F0,1,32", "F1,1,16F1,0,64"), game.serialise().values("MOVE"))
        }
    }

    @Test
    fun palisadeDiagonalsThroughAVertexNeverChooseAFence() {
        val paths = listOf(listOf(96, 192), listOf(96, 132, 156, 192), (96..192).toList())
        for (path in paths) for (mirror in listOf(false, true)) {
            val game = Midend.fromGameId(Palisade, "3x3n3:3b3b3")
            val stroke = PaintStroke(Palisade, game, Buttons.LEFT_BUTTON, 96)
            fun y(x: Float) = if (mirror) 288f - x else x
            // The one-pixel path also stops on the half-grid corners at 120 and 168.
            for ((a, b) in (path + path.reversed()).zipWithNext()) {
                val x0 = a.toFloat()
                val x1 = b.toFloat()
                assertFalse(stroke.line(x0, y(x0), x1, y(x1)), "mirror=$mirror, $a to $b")
            }
            assertTrue(game.serialise().values("MOVE").isEmpty())
        }
    }

    @Test
    fun palisadeStopsAtTheVertexUntilTheFingerChoosesAnEdge() {
        val game = Midend.fromGameId(Palisade, "3x3n3:3b3b3")
        val stroke = PaintStroke(Palisade, game, Buttons.LEFT_BUTTON, 96)
        assertTrue(stroke.line(144f, 143f, 144f, 144f))
        assertEquals(listOf("F1,0,8F0,0,2"), game.serialise().values("MOVE"))
        assertFalse(stroke.line(144f, 144f))
        assertTrue(stroke.line(145f, 144f))
        assertEquals(listOf("F1,0,8F0,0,2", "F1,1,1F1,0,4"), game.serialise().values("MOVE"))
    }

    @Test
    fun palisadeTurnsAtAVertexAndCanRetraceTheSameCrosses() {
        val game = Midend.fromGameId(Palisade, "3x3n3:3b3b3")
        val stroke = PaintStroke(Palisade, game, Buttons.RIGHT_BUTTON, 96)
        stroke.line(144f, 96f, 144f, 144f)
        stroke.line(240f, 144f)
        stroke.line(144f, 144f)
        stroke.line(144f, 96f)
        assertEquals(listOf("F1,0,128F0,0,32", "F1,1,16F1,0,64"), game.serialise().values("MOVE"))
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
