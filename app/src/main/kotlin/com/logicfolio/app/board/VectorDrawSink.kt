package com.logicfolio.app.board

import android.graphics.Paint
import androidx.compose.runtime.Stable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import com.logicfolio.app.board.render.BoardStrokeCache
import com.logicfolio.app.board.render.BoardTextPainter
import com.logicfolio.showcase.ResolvedBoardPalette
import name.boyle.chris.sgtpuzzles.engine.DrawSink
import name.boyle.chris.sgtpuzzles.engine.Text as EngineText

internal data class VecBounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    fun contains(other: VecBounds): Boolean =
        left <= other.left && top <= other.top && right >= other.right && bottom >= other.bottom

    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val centerX: Int get() = (left + right) / 2
}

internal sealed interface VecCmd {
    data class FillRect(val x: Int, val y: Int, val w: Int, val h: Int, val colour: Int) : VecCmd
    data class StrokeLine(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val thickness: Float, val colour: Int) : VecCmd
    data class DrawCircle(val cx: Int, val cy: Int, val r: Int, val thickness: Float, val fill: Int, val outline: Int) : VecCmd
    data class DrawPoly(val points: IntArray, val thickness: Float, val fill: Int, val outline: Int) : VecCmd
    data class DrawText(
        val x: Int,
        val y: Int,
        val fixedFont: Boolean,
        val sizePx: Float,
        val align: Int,
        val colour: Int,
        val text: String,
        val maxRightWidthPx: Float,
    ) : VecCmd
}

internal class VecBatch(
    val clip: VecBounds?,
    val commands: ArrayList<VecCmd>,
    val bounds: VecBounds?,
    val opaqueCover: VecBounds?,
)

/**
 * Resolution-independent vector [DrawSink] with tile-rect occlusion and palette-index lookup.
 *
 * Groups incremental `:engine` redraw commands by clip/update bounds so overwritten tiles occlude
 * stale batches (bounding scene size to `O(tiles)` even after thousands of moves), replays crisp
 * vectors at any GPU zoom matrix without bitmap re-rasterization, and interpolates palette colours
 * continuously across Light <-> Dark transitions.
 */
@Stable
class VectorDrawSink : DrawSink {

    private val batches = ArrayList<VecBatch>(64)
    private val pendingBatches = ArrayList<VecBatch>(16)
    private var activeCommands = ArrayList<VecCmd>(16)
    private var activeClip: VecBounds? = null
    private var activeCover: VecBounds? = null
    private var minX = Int.MAX_VALUE
    private var minY = Int.MAX_VALUE
    private var maxX = Int.MIN_VALUE
    private var maxY = Int.MIN_VALUE

    private var firstLabel: String? = null
    private var firstLabelY = 0
    private var firstLabelFont = 0
    private var firstLabelSize = 0
    private var firstLabelAlign = 0
    private var firstLabelColour = 0
    private var columnTextLimit = Float.POSITIVE_INFINITY

    private val blitters = HashMap<Int, List<VecBatch>>()
    private var nextBlitterId = 1

    var width: Int = 0
        private set
    var height: Int = 0
        private set
    var baseLineWidth: Float = 2.4f
        private set
    private var minimumTextSize = 12f
    var latestStatusText: String = ""
        private set

    private val resolvedColours = LongArray(MAX_PALETTE_SLOTS)
    private val resolvedCircleFills = LongArray(MAX_PALETTE_SLOTS)
    private var lastLight: ResolvedBoardPalette? = null
    private var lastDark: ResolvedBoardPalette? = null
    private var lastFraction = Float.NaN
    private var background = Color.Transparent

    val batchCount: Int get() = batches.size
    val totalCommandCount: Int
        get() {
            var n = 0
            for (i in 0 until batches.size) n += batches[i].commands.size
            return n
        }

    fun updateTileScale(tileSize: Int) {
        baseLineWidth = (tileSize / 34f).coerceIn(1.6f, 3.8f)
        minimumTextSize = minOf(12f, tileSize * 0.75f)
    }

    fun ensureSurface(w: Int, h: Int): Boolean {
        if (w == width && h == height && batches.isNotEmpty()) return false
        width = w
        height = h
        clear()
        return true
    }

    fun clear() {
        batches.clear()
        pendingBatches.clear()
        resetActiveBatch(null)
        blitters.clear()
    }

    override fun changedState(canUndo: Boolean, canRedo: Boolean) = Unit

    override fun startDraw() {
        pendingBatches.clear()
        resetActiveBatch(null)
    }

    override fun endDraw() {
        flushActiveBatch()
        commitPendingBatches()
    }

    private fun commitPendingBatches() {
        for (i in 0 until pendingBatches.size) {
            addBatchWithOcclusion(pendingBatches[i])
        }
        pendingBatches.clear()
    }

    private fun addBatchWithOcclusion(b: VecBatch) {
        val cover = b.opaqueCover
        if (cover != null) {
            var j = batches.size - 1
            while (j >= 0) {
                val oldBounds = batches[j].bounds
                if (oldBounds != null && cover.contains(oldBounds)) {
                    batches.removeAt(j)
                }
                j--
            }
        }
        batches.add(b)
    }

    override fun rect(x: Int, y: Int, width: Int, height: Int, colour: Int) {
        if (colour < 0 || width <= 0 || height <= 0) return
        val r = VecBounds(x, y, x + width, y + height)
        val clippedRect = intersectClip(r)
        if (activeCommands.isEmpty()) {
            activeCover = clippedRect
        } else {
            val prev = activeCover
            if (prev == null || clippedRect.contains(prev)) activeCover = clippedRect
        }
        expandBounds(clippedRect)
        activeCommands.add(VecCmd.FillRect(x, y, width, height, colour))
    }

    override fun line(x1: Int, y1: Int, x2: Int, y2: Int, colour: Int) {
        thickLine(x1.toFloat(), y1.toFloat(), x2.toFloat(), y2.toFloat(), baseLineWidth, colour)
    }

    override fun thickLine(x1: Float, y1: Float, x2: Float, y2: Float, thickness: Float, colour: Int) {
        if (colour < 0) return
        val t = DrawSink.clampThickness(thickness)
        val pad = (t * 0.5f).toInt() + 1
        expandBounds(
            intersectClip(
                VecBounds(
                    minOf(x1, x2).toInt() - pad,
                    minOf(y1, y2).toInt() - pad,
                    maxOf(x1, x2).toInt() + pad,
                    maxOf(y1, y2).toInt() + pad,
                ),
            ),
        )
        activeCommands.add(VecCmd.StrokeLine(x1, y1, x2, y2, t, colour))
    }

    override fun circle(cx: Int, cy: Int, radius: Int, fillColour: Int, outlineColour: Int) {
        thickCircle(cx, cy, radius, baseLineWidth, fillColour, outlineColour)
    }

    override fun thickCircle(
        cx: Int,
        cy: Int,
        radius: Int,
        thickness: Float,
        fillColour: Int,
        outlineColour: Int,
    ) {
        if (fillColour < 0 && outlineColour < 0) return
        val t = DrawSink.clampThickness(thickness)
        val pad = radius + (t * 0.5f).toInt() + 1
        expandBounds(intersectClip(VecBounds(cx - pad, cy - pad, cx + pad, cy + pad)))
        activeCommands.add(VecCmd.DrawCircle(cx, cy, radius, t, fillColour, outlineColour))
    }

    override fun poly(points: IntArray, fillColour: Int, outlineColour: Int) {
        thickPoly(points, baseLineWidth, fillColour, outlineColour)
    }

    override fun thickPoly(points: IntArray, thickness: Float, fillColour: Int, outlineColour: Int) {
        if (points.size < 4 || (fillColour < 0 && outlineColour < 0)) return
        val t = DrawSink.clampThickness(thickness)
        val copy = points.copyOf()
        var px0 = Int.MAX_VALUE; var py0 = Int.MAX_VALUE; var px1 = Int.MIN_VALUE; var py1 = Int.MIN_VALUE
        var i = 0
        while (i + 1 < copy.size) {
            val px = copy[i]; val py = copy[i + 1]
            if (px < px0) px0 = px; if (px > px1) px1 = px
            if (py < py0) py0 = py; if (py > py1) py1 = py
            i += 2
        }
        val pad = (t * 0.5f).toInt() + 1
        expandBounds(intersectClip(VecBounds(px0 - pad, py0 - pad, px1 + pad, py1 + pad)))
        activeCommands.add(VecCmd.DrawPoly(copy, t, fillColour, outlineColour))
    }

    override fun text(x: Int, y: Int, font: Int, size: Int, align: Int, colour: Int, text: String) {
        if (colour < 0 || text.isEmpty()) return
        val clip = activeClip
        if (firstLabel != null && clip != null) {
            if (x == clip.centerX && y > firstLabelY) {
                columnTextLimit = (y - firstLabelY - 1).coerceAtLeast(1).toFloat()
            }
            flushFirstLabel(clip)
        }
        val centered = (align and EngineText.ALIGN_VCENTRE) != 0
        val hCenter = (align and EngineText.ALIGN_HCENTRE) != 0
        if (clip != null && centered && hCenter &&
            clip.height > 2 * clip.width && x == clip.centerX &&
            columnTextLimit == Float.POSITIVE_INFINITY
        ) {
            firstLabel = text; firstLabelY = y; firstLabelFont = font
            firstLabelSize = size; firstLabelAlign = align; firstLabelColour = colour
            return
        }
        recordText(x, y, font, size, align, colour, text, clip)
    }

    private fun flushFirstLabel(clip: VecBounds) {
        val label = firstLabel ?: return
        firstLabel = null
        recordText(clip.centerX, firstLabelY, firstLabelFont, firstLabelSize, firstLabelAlign, firstLabelColour, label, clip)
    }

    private fun recordText(x: Int, y: Int, font: Int, size: Int, align: Int, colour: Int, text: String, clip: VecBounds?) {
        val clampedSize = size.toFloat().coerceAtLeast(minimumTextSize).coerceAtMost(columnTextLimit)
        val isRight = (align and EngineText.ALIGN_HRIGHT) != 0
        val maxRight = if (clip != null && isRight && x == clip.right) clip.width.toFloat() else 0f
        val pad = clampedSize.toInt().coerceAtLeast(8)
        val raw = intersectClip(VecBounds(x - pad, y - pad, x + pad, y + pad))
        // Keep text bounds inside the current tile's opaque cover when present so subsequent
        // tile redraws cleanly occlude this batch even without an explicit clip rect.
        val cover = activeCover
        val bounded = if (cover != null && x in cover.left..cover.right && y in cover.top..cover.bottom) {
            VecBounds(
                maxOf(raw.left, cover.left),
                maxOf(raw.top, cover.top),
                minOf(raw.right, cover.right),
                minOf(raw.bottom, cover.bottom),
            )
        } else {
            raw
        }
        expandBounds(bounded)
        activeCommands.add(
            VecCmd.DrawText(x, y, font == EngineText.FONT_FIXED, clampedSize, align, colour, text, maxRight),
        )
    }

    override fun clip(x: Int, y: Int, width: Int, height: Int) {
        flushActiveBatch()
        resetActiveBatch(VecBounds(x, y, x + width, y + height))
    }

    override fun unclip() {
        flushActiveBatch()
        resetActiveBatch(null)
    }

    override fun update(x: Int, y: Int, width: Int, height: Int) = Unit

    override fun status(text: String) {
        latestStatusText = text
    }

    override fun inertiaFollow(isSolved: Boolean) = Unit

    override fun blitterNew(width: Int, height: Int): Int = nextBlitterId++

    override fun blitterFree(id: Int) {
        blitters.remove(id)
    }

    override fun blitterSave(id: Int, x: Int, y: Int) {
        flushActiveBatch()
        commitPendingBatches()
        blitters[id] = ArrayList(batches)
    }

    override fun blitterLoad(id: Int, x: Int, y: Int) {
        val saved = blitters[id] ?: return
        flushActiveBatch()
        val preLoad = if (pendingBatches.isNotEmpty()) ArrayList(pendingBatches) else null
        pendingBatches.clear()
        batches.clear()
        batches.addAll(saved)
        if (preLoad != null) {
            for (i in 0 until preLoad.size) addBatchWithOcclusion(preLoad[i])
        }
    }

    private fun flushActiveBatch() {
        activeClip?.let { flushFirstLabel(it) }
        if (activeCommands.isNotEmpty()) {
            val b = if (minX <= maxX && minY <= maxY) VecBounds(minX, minY, maxX, maxY) else activeClip
            pendingBatches.add(VecBatch(activeClip, activeCommands, b, activeCover))
            activeCommands = ArrayList(16)
        }
        columnTextLimit = Float.POSITIVE_INFINITY
        activeCover = null
        minX = Int.MAX_VALUE; minY = Int.MAX_VALUE; maxX = Int.MIN_VALUE; maxY = Int.MIN_VALUE
    }

    private fun resetActiveBatch(clip: VecBounds?) {
        activeClip = clip
        activeCover = null
        firstLabel = null
        columnTextLimit = Float.POSITIVE_INFINITY
        minX = Int.MAX_VALUE; minY = Int.MAX_VALUE; maxX = Int.MIN_VALUE; maxY = Int.MIN_VALUE
    }

    private fun intersectClip(r: VecBounds): VecBounds {
        val c = activeClip ?: return r
        return VecBounds(
            maxOf(r.left, c.left), maxOf(r.top, c.top),
            minOf(r.right, c.right), minOf(r.bottom, c.bottom),
        )
    }

    private fun expandBounds(r: VecBounds) {
        if (r.left < minX) minX = r.left
        if (r.top < minY) minY = r.top
        if (r.right > maxX) maxX = r.right
        if (r.bottom > maxY) maxY = r.bottom
    }

    /** Replays the full vector display list with live Light <-> Dark palette interpolation and zero draw allocs. */
    fun drawTo(
        scope: DrawScope,
        lightPalette: ResolvedBoardPalette,
        darkPalette: ResolvedBoardPalette,
        darkFraction: Float,
        textPainter: BoardTextPainter,
    ) {
        val df = darkFraction.coerceIn(0f, 1f)
        if (lastLight !== lightPalette || lastDark !== darkPalette || lastFraction != df) {
            fun resolve(a: Int, b: Int) = when {
                df <= 0.001f -> Color(a)
                df >= 0.999f -> Color(b)
                else -> lerp(Color(a), Color(b), df)
            }
            for (i in 0 until MAX_PALETTE_SLOTS) {
                resolvedColours[i] = resolve(lightPalette.colourAt(i), darkPalette.colourAt(i)).value.toLong()
                resolvedCircleFills[i] = resolve(lightPalette.circleFillAt(i), darkPalette.circleFillAt(i)).value.toLong()
            }
            background = resolve(lightPalette.surfaceArgb, darkPalette.surfaceArgb)
            lastLight = lightPalette
            lastDark = darkPalette
            lastFraction = df
        }
        if (width > 0 && height > 0) {
            scope.drawRect(background, Offset.Zero, Size(width.toFloat(), height.toFloat()))
        }
        val scratchPath = textPainter.scratchPath
        for (bi in 0 until batches.size) {
            val batch = batches[bi]
            val clip = batch.clip
            if (clip != null) {
                scope.clipRect(clip.left.toFloat(), clip.top.toFloat(), clip.right.toFloat(), clip.bottom.toFloat()) {
                    replayBatch(this, batch.commands, textPainter, scratchPath)
                }
            } else {
                replayBatch(scope, batch.commands, textPainter, scratchPath)
            }
        }
    }

    private fun colorAt(idx: Int): Color =
        Color(resolvedColours[if (idx in 0 until MAX_PALETTE_SLOTS) idx else 0].toULong())

    private fun circleFillAt(idx: Int): Color =
        Color(resolvedCircleFills[if (idx in 0 until MAX_PALETTE_SLOTS) idx else 0].toULong())

    private fun replayBatch(
        scope: DrawScope,
        cmds: ArrayList<VecCmd>,
        textPainter: BoardTextPainter,
        scratchPath: androidx.compose.ui.graphics.Path,
    ) {
        for (ci in 0 until cmds.size) {
            when (val cmd = cmds[ci]) {
                is VecCmd.FillRect -> scope.drawRect(
                    color = colorAt(cmd.colour),
                    topLeft = Offset(cmd.x.toFloat(), cmd.y.toFloat()),
                    size = Size(cmd.w.toFloat(), cmd.h.toFloat()),
                )
                is VecCmd.StrokeLine -> scope.drawLine(
                    color = colorAt(cmd.colour),
                    start = Offset(cmd.x1, cmd.y1),
                    end = Offset(cmd.x2, cmd.y2),
                    strokeWidth = cmd.thickness,
                    cap = StrokeCap.Round,
                )
                is VecCmd.DrawCircle -> {
                    val center = Offset(cmd.cx.toFloat(), cmd.cy.toFloat())
                    val r = cmd.r.toFloat()
                    if (cmd.fill >= 0) scope.drawCircle(circleFillAt(cmd.fill), r, center)
                    if (cmd.outline >= 0) {
                        scope.drawCircle(colorAt(cmd.outline), r, center, style = BoardStrokeCache.stroke(cmd.thickness))
                    }
                }
                is VecCmd.DrawPoly -> {
                    scratchPath.rewind()
                    val pts = cmd.points
                    scratchPath.moveTo(pts[0].toFloat(), pts[1].toFloat())
                    var i = 2
                    while (i + 1 < pts.size) {
                        scratchPath.lineTo(pts[i].toFloat(), pts[i + 1].toFloat())
                        i += 2
                    }
                    scratchPath.close()
                    if (cmd.fill >= 0) scope.drawPath(scratchPath, colorAt(cmd.fill))
                    if (cmd.outline >= 0) {
                        scope.drawPath(scratchPath, colorAt(cmd.outline), style = BoardStrokeCache.stroke(cmd.thickness))
                    }
                }
                is VecCmd.DrawText -> {
                    val align = when {
                        (cmd.align and EngineText.ALIGN_HCENTRE) != 0 -> Paint.Align.CENTER
                        (cmd.align and EngineText.ALIGN_HRIGHT) != 0 -> Paint.Align.RIGHT
                        else -> Paint.Align.LEFT
                    }
                    textPainter.drawAligned(
                        scope = scope,
                        text = cmd.text,
                        x = cmd.x.toFloat(),
                        y = cmd.y.toFloat(),
                        sizePx = cmd.sizePx,
                        color = colorAt(cmd.colour),
                        align = align,
                        verticalCenter = (cmd.align and EngineText.ALIGN_VCENTRE) != 0,
                        fixedWidth = cmd.fixedFont,
                        maxRightWidthPx = cmd.maxRightWidthPx,
                    )
                }
            }
        }
    }

    private companion object {
        const val MAX_PALETTE_SLOTS = 48
    }
}
