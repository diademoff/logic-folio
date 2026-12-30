package com.logicfolio.app.board

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.logicfolio.app.board.render.BoardTextPainter
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.ColorUtils
import com.logicfolio.app.SessionFixture
import com.logicfolio.app.session.renderFallbackBitmap
import com.logicfolio.showcase.WarmPaperPaletteMapper
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.Game
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.Mosaic
import name.boyle.chris.sgtpuzzles.engine.Pattern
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
class DenseBoardGridTest {
    // Every Pattern square must be black. Alternate Mosaic rows have a zero at
    // each odd column, forcing every square blank and leaving even rows clear.
    private val patternId = "30x30:" + List(60) { "30" }.joinToString("/")
    private val mosaicId = "50x50:" + ("zx" + "a0".repeat(25)).repeat(25)

    @Test
    fun patternKeepsEveryDividerOnSmallScreens() = checkPhoneSizes(Pattern, patternId)

    @Test
    fun mosaicKeepsEveryDividerOnSmallScreens() = checkPhoneSizes(Mosaic, mosaicId)

    @Test
    fun narrowingTheWindowRebuildsTheDenseMosaic() {
        SessionFixture(Mosaic.backendName).use { fixture ->
            val controller = fixture.controller
            controller.updateViewportSize(720)
            assertNull(controller.loadFromGameIdOrSave(mosaicId))
            val wide = controller.boardGeometry
            controller.updateViewportSize(320)
            assertTrue(controller.boardGeometry.tileSize < wide.tileSize, "Kept the wide tile size ${wide.tileSize}")
            checkDividers(fixture, 320)
        }
    }

    @Test
    fun renderingTinyCellsDoesNotRelaxImportLimits() {
        assertFailsWith<BoardSizeException> { requireBoardFits(Pattern, "80x80", full = false) }
        assertFailsWith<BoardSizeException> { requireBoardFits(Mosaic, "85x85", full = false) }
    }

    @Test
    fun resizingPreservesTheGameIdAndPaintedCellsInTheSave() {
        for ((game, id) in listOf(Pattern to patternId, Mosaic to mosaicId)) {
            SessionFixture(game.backendName).use { fixture ->
                val controller = fixture.controller
                controller.updateViewportSize(320)
                assertNull(controller.loadFromGameIdOrSave(id))
                val first = assertNotNull(controller.spokenBoard).units.first()
                val x = first.left + first.width / 2f
                val y = first.top + first.height / 2f
                val end = x + first.width * 2
                controller.secondaryMode = game === Mosaic
                controller.onBeginStroke(x, y, end, y, fixture.view)
                controller.onCommitStroke(end, y, fixture.view)
                val before = assertNotNull(controller.exportSgtp())
                controller.updateViewportSize(720)
                assertEquals(before, controller.exportSgtp())
                val loaded = Midend.fromSave(game, SgtpSave.parse(before))
                assertEquals(id, loaded.id())
                when (val state = loaded.state) {
                    is Pattern.State -> assertEquals(List(3) { Pattern.GRID_FULL } + Pattern.GRID_UNKNOWN, state.grid.take(4))
                    is Mosaic.State -> assertEquals(
                        List(3) { Mosaic.STATE_BLANK } + Mosaic.STATE_UNMARKED,
                        state.cells.take(4).map { it and Mosaic.STATE_OK_NUM },
                    )
                    else -> error("Unexpected game")
                }
            }
        }
    }

    @Test
    fun doubleDigitPatternClueFitsItsColumn() {
        val tile = 8
        val (image, cell) = renderClues(Pattern, patternId, tile)
        val first = cell.left
        // The same "30" is printed down the left and across the top. Measure the
        // unclipped row text to catch digits that would spill past a column clip.
        val paper = image.getPixel(0, 0)
        val ink = (0 until first - tile / 2).filter { x ->
            (first until first + tile).any { y -> ColorUtils.calculateContrast(image.getPixel(x, y), paper) > 1.5 }
        }
        assertTrue(ink.isNotEmpty())
        assertTrue(ink.last() - ink.first() + 1 in 3 until tile, "Clue columns $ink")
    }

    @Test
    fun patternRowKeepsAllFifteenClues() = checkStripedPattern(vertical = false)

    @Test
    fun patternColumnSeparatesAllFifteenClues() = checkStripedPattern(vertical = true)

    private fun checkStripedPattern(vertical: Boolean) {
        // Alternating full and empty lines force fifteen single squares in every crossing line.
        for ((length, breadth) in listOf(30 to 30, 29 to 1)) {
            val stripes = List(length) { if (it % 2 == 0) breadth.toString() else "" }
            val singles = List(breadth) { List(15) { "1" }.joinToString(".") }
            val clues = if (vertical) singles + stripes else stripes + singles
            val shape = if (vertical) "${breadth}x$length" else "${length}x$breadth"
            val id = "$shape:" + clues.joinToString("/")
            for (tile in listOf(8, 12, 16, 24)) checkClueCount(id, vertical, tile)
        }
    }

    private fun checkClueCount(id: String, vertical: Boolean, tile: Int) {
        val (image, first) = renderClues(Pattern, id, tile)
        val band = if (vertical) first.left else first.top
        val end = (if (vertical) first.top else first.left) - tile / 2
        val paper = image.getPixel(0, 0)
        // Project the first clue band onto its long axis. Every 1 should form
        // one continuous run of ink separated from its neighbors by paper.
        var inDigit = false
        var digits = 0
        for (along in 0 until end) {
            val ink = (band until band + tile).any { across ->
                val pixel = if (vertical) image.getPixel(across, along) else image.getPixel(along, across)
                ColorUtils.calculateContrast(pixel, paper) >= 2.0
            }
            if (ink && !inDigit) digits++
            inDigit = ink
        }
        assertEquals(15, digits, "Separated clues for ${id.substringBefore(':')} at tile size $tile")
    }

    @Test
    fun mosaicDigitLeavesRoomForGridLines() {
        val tile = 8
        val (image, cell) = renderClues(Mosaic, mosaicId, tile)
        val first = cell.left
        val fill = image.getPixel(first + tile / 2, first + tile / 2)
        val start = first + tile
        val ink = (start until start + tile - 1).filter { y ->
            (start until start + tile - 1).any { x -> ColorUtils.calculateContrast(image.getPixel(x, y), fill) > 1.5 }
        }
        assertTrue(ink.size in 2..tile - 2, "Clue rows $ink")
    }

    private fun renderClues(game: Game, id: String, tile: Int): Pair<Bitmap, SpokenUnit> {
        val board = Midend.fromGameId(game, id)
        val sink = RetainedDrawSink(WarmPaperPaletteMapper.resolve(game, false))
        val size = game.computeSize(board.params, board.ui, tile)
        sink.ensureSurface(size.width, size.height)
        sink.updateTileScale(tile)
        renderFallbackBitmap(game, board, sink, tile, size)
        board.freeDrawState()
        val first = game.spokenBoard(board.state, board.ui, tile).units.first()
        return assertNotNull(sink.imageBitmap).asAndroidBitmap() to first
    }

    private fun checkPhoneSizes(game: Game, id: String) {
        for (width in listOf(320, 390)) {
            SessionFixture(game.backendName).use { fixture ->
                fixture.controller.updateViewportSize(width)
                assertNull(fixture.controller.loadFromGameIdOrSave(id))
                checkDividers(fixture, width)
                fixture.controller.updatePalette(WarmPaperPaletteMapper.resolve(game, true))
                checkDividers(fixture, width)
            }
        }
    }

    private fun checkDividers(fixture: SessionFixture, width: Int) {
        val controller = fixture.controller
        val w = controller.boardGeometry.width
        val h = controller.boardGeometry.height
        val source = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val drawScope = CanvasDrawScope()
        val painter = BoardTextPainter()
        drawScope.draw(
            density = Density(1f),
            layoutDirection = LayoutDirection.Ltr,
            canvas = ComposeCanvas(source.asImageBitmap()),
            size = Size(w.toFloat(), h.toFloat()),
        ) {
            controller.vectorSink.drawTo(this, controller.palette, controller.palette, 0f, painter)
        }
        val board = assertNotNull(controller.spokenBoard)
        assertEquals(board.rows, board.columns)
        val tile = controller.boardGeometry.tileSize
        val mosaic = fixture.showcase.game === Mosaic
        val start = board.units.first().left - if (mosaic) 1 else 0
        // Sample an empty row and column halfway between intersections.
        val center = start + 24 * tile + tile / 2
        val fill = source.getPixel(center, center)
        val camera = BoardCameraState()
        // Different parity on the two axes exercises both sampling offsets.
        camera.fitTo(IntSize(width, width + 1), source.width, source.height)
        val image = Bitmap.createBitmap(width, width + 1, Bitmap.Config.ARGB_8888)
        Canvas(image).apply {
            translate(camera.offsetX, camera.offsetY)
            scale(camera.scale, camera.scale)
            drawBitmap(source, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        fun x(px: Int) = (camera.offsetX + camera.scale * (px + 0.5f)).toInt()
        fun y(py: Int) = (camera.offsetY + camera.scale * (py + 0.5f)).toInt()
        val missing = mutableListOf<String>()
        for (i in 1 until board.columns) {
            val edge = start + i * tile
            val vertical = (-1..1).maxOf { ColorUtils.calculateContrast(image.getPixel(x(edge) + it, y(center)), fill) }
            val horizontal = (-1..1).maxOf { ColorUtils.calculateContrast(image.getPixel(x(center), y(edge) + it), fill) }
            if (vertical < 1.1) missing += "column $i"
            if (horizontal < 1.1) missing += "row $i"
        }
        assertTrue(missing.isEmpty(), "Missing at $width px, tile=$tile, dark=${controller.palette.isDark} $missing")
    }
}
