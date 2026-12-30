package com.logicfolio.app.board

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.logicfolio.showcase.ResolvedBoardPalette
import name.boyle.chris.sgtpuzzles.engine.DrawSink
import name.boyle.chris.sgtpuzzles.engine.Text as EngineText

/**
 * Retained HiDPI offscreen [Bitmap]-backed [DrawSink] for `:engine`.
 *
 * Preserves incremental `DrawState` delta writes and pixel-capturing `blitterSave`/`blitterLoad`
 * (`Loopy`, `Galaxies`) while remapping `:engine` colour indices through [ResolvedBoardPalette]
 * with HiDPI-scaled crisp strokes and subpixel anti-aliased typography.
 */
class RetainedDrawSink(
    private var palette: ResolvedBoardPalette,
) : DrawSink {

    private var backing: Bitmap? = null
    private var canvas: Canvas? = null
    private var cachedImageBitmap: ImageBitmap? = null
    private var previousBitmap: ImageBitmap? = null
    private var clipped = false
    private val clipBounds = Rect()
    private var firstLabel: String? = null
    private var firstLabelY = 0
    private var columnTextLimit = Float.POSITIVE_INFINITY

    private val blitters = HashMap<Int, Pair<Bitmap, Canvas>>()
    private var nextBlitterId = 1

    /** Crisp 1px-equivalent stroke width scaled for the active HiDPI tile size. */
    var baseLineWidth: Float = 2.4f
        private set
    private var minimumTextSize = 12f

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(
        Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG,
    ).apply {
        style = Paint.Style.FILL
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        fontFeatureSettings = "tnum"
    }
    private var monoTypeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    private var sansTypeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    private val scratchPath = Path()
    private val scratchSrcRect = Rect()
    private val scratchDstRect = Rect()
    private val scratchBounds = Rect()
    private val scratchOval = RectF()

    var latestStatusText: String = ""
        private set

    val imageBitmap: ImageBitmap? get() = cachedImageBitmap
    val previousThemeBitmap: ImageBitmap? get() = previousBitmap
    val width: Int get() = backing?.width ?: 0
    val height: Int get() = backing?.height ?: 0

    fun updateTypeface(sansBold: Typeface) {
        if (sansTypeface === sansBold) return
        sansTypeface = sansBold
        textPaint.typeface = sansBold
    }

    fun updatePalette(newPalette: ResolvedBoardPalette) {
        if (palette.isDark != newPalette.isDark) {
            previousBitmap = backing?.copy(Bitmap.Config.ARGB_8888, false)?.asImageBitmap()
        }
        palette = newPalette
    }

    fun updateTileScale(tileSize: Int) {
        baseLineWidth = (tileSize / 34f).coerceIn(1.6f, 3.8f)
        minimumTextSize = minOf(12f, tileSize * 0.75f)
    }

    fun ensureSurface(w: Int, h: Int): Boolean {
        requireSurfaceFits(w, h)
        val cur = backing
        if (cur != null && cur.width == w && cur.height == h) return false
        unclip()
        // Compose may still draw the previous frame after a layout change. Published
        // bitmaps can be reclaimed once both the sink and the UI drop their references.
        val created = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        backing = created
        canvas = Canvas(created)
        cachedImageBitmap = created.asImageBitmap()
        clearToSurface()
        return true
    }

    fun clearToSurface() {
        canvas?.drawColor(palette.surfaceArgb)
    }

    fun release() {
        unclip()
        for ((bmp, _) in blitters.values) bmp.recycle()
        blitters.clear()
        backing = null
        canvas = null
        cachedImageBitmap = null
        previousBitmap = null
    }

    override fun changedState(canUndo: Boolean, canRedo: Boolean) = Unit

    override fun startDraw() = unclip()

    override fun endDraw() = unclip()

    override fun rect(x: Int, y: Int, width: Int, height: Int, colour: Int) {
        val c = canvas ?: return
        if (colour < 0) return
        fillPaint.color = palette.colourAt(colour)
        c.drawRect(x.toFloat(), y.toFloat(), (x + width).toFloat(), (y + height).toFloat(), fillPaint)
    }

    override fun line(x1: Int, y1: Int, x2: Int, y2: Int, colour: Int) {
        thickLine(x1.toFloat(), y1.toFloat(), x2.toFloat(), y2.toFloat(), baseLineWidth, colour)
    }

    override fun thickLine(x1: Float, y1: Float, x2: Float, y2: Float, thickness: Float, colour: Int) {
        val c = canvas ?: return
        if (colour < 0) return
        strokePaint.color = palette.colourAt(colour)
        strokePaint.strokeWidth = DrawSink.clampThickness(thickness)
        c.drawLine(x1, y1, x2, y2, strokePaint)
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
        val c = canvas ?: return
        val r = radius.toFloat()
        if (fillColour >= 0) {
            fillPaint.color = palette.circleFillAt(fillColour)
            c.drawCircle(cx.toFloat(), cy.toFloat(), r, fillPaint)
        }
        if (outlineColour >= 0) {
            strokePaint.color = palette.colourAt(outlineColour)
            strokePaint.strokeWidth = DrawSink.clampThickness(thickness)
            scratchOval.set(cx - r, cy - r, cx + r, cy + r)
            c.drawOval(scratchOval, strokePaint)
        }
    }

    override fun poly(points: IntArray, fillColour: Int, outlineColour: Int) {
        thickPoly(points, baseLineWidth, fillColour, outlineColour)
    }

    override fun thickPoly(points: IntArray, thickness: Float, fillColour: Int, outlineColour: Int) {
        val c = canvas ?: return
        if (points.size < 4) return
        scratchPath.rewind()
        scratchPath.moveTo(points[0].toFloat(), points[1].toFloat())
        var i = 2
        while (i + 1 < points.size) {
            scratchPath.lineTo(points[i].toFloat(), points[i + 1].toFloat())
            i += 2
        }
        scratchPath.close()
        if (fillColour >= 0) {
            fillPaint.color = palette.colourAt(fillColour)
            c.drawPath(scratchPath, fillPaint)
        }
        if (outlineColour >= 0) {
            strokePaint.color = palette.colourAt(outlineColour)
            strokePaint.strokeWidth = DrawSink.clampThickness(thickness)
            c.drawPath(scratchPath, strokePaint)
        }
    }

    override fun text(x: Int, y: Int, font: Int, size: Int, align: Int, colour: Int, text: String) {
        val c = canvas ?: return
        if (colour < 0 || text.isEmpty()) return
        if (firstLabel != null) {
            // Pattern distributes any rounding remainder over the column. Later
            // gaps can be one pixel smaller than the first one.
            if (x == clipBounds.centerX() && y > firstLabelY) {
                columnTextLimit = (y - firstLabelY - 1).coerceAtLeast(1).toFloat()
            }
            flushFirstLabel(c)
        }
        textPaint.color = palette.colourAt(colour)
        textPaint.typeface = if (font == EngineText.FONT_FIXED) monoTypeface else sansTypeface
        textPaint.textSize = size.toFloat().coerceAtLeast(minimumTextSize).coerceAtMost(columnTextLimit)
        textPaint.textAlign = when {
            (align and EngineText.ALIGN_HCENTRE) != 0 -> Paint.Align.CENTER
            (align and EngineText.ALIGN_HRIGHT) != 0 -> Paint.Align.RIGHT
            else -> Paint.Align.LEFT
        }
        val centered = (align and EngineText.ALIGN_VCENTRE) != 0
        if (clipped && textPaint.textAlign == Paint.Align.RIGHT && x == clipBounds.right) {
            val advance = textPaint.measureText(text)
            if (advance > clipBounds.width()) textPaint.textSize *= clipBounds.width() / advance
        }
        // A single centered clue keeps its normal size. A second one gives us
        // the actual spacing before either glyph is written to the bitmap.
        if (clipped && centered && textPaint.textAlign == Paint.Align.CENTER &&
            clipBounds.height() > 2 * clipBounds.width() && x == clipBounds.centerX() &&
            columnTextLimit == Float.POSITIVE_INFINITY
        ) {
            firstLabel = text
            firstLabelY = y
            return
        }
        drawLabel(c, x, y, centered, text)
    }

    private fun flushFirstLabel(c: Canvas) {
        val text = firstLabel ?: return
        textPaint.textSize = minOf(textPaint.textSize, columnTextLimit)
        drawLabel(c, clipBounds.centerX(), firstLabelY, true, text)
        firstLabel = null
    }

    private fun drawLabel(c: Canvas, x: Int, y: Int, centered: Boolean, text: String) {
        val drawY = if (centered) {
            textPaint.getTextBounds(text, 0, text.length, scratchBounds)
            y - (scratchBounds.top + scratchBounds.bottom) * 0.5f
        } else {
            y.toFloat()
        }
        c.drawText(text, x.toFloat(), drawY, textPaint)
    }

    override fun clip(x: Int, y: Int, width: Int, height: Int) {
        val c = canvas ?: return
        if (clipped) unclip()
        c.save()
        clipBounds.set(x, y, x + width, y + height)
        c.clipRect(clipBounds)
        clipped = true
    }

    override fun unclip() {
        val c = canvas ?: return
        if (clipped) {
            flushFirstLabel(c)
            c.restore()
            clipped = false
            columnTextLimit = Float.POSITIVE_INFINITY
        }
    }

    override fun update(x: Int, y: Int, width: Int, height: Int) = Unit

    override fun status(text: String) {
        latestStatusText = text
    }

    override fun inertiaFollow(isSolved: Boolean) = Unit

    override fun blitterNew(width: Int, height: Int): Int {
        requireSurfaceFits(width, height)
        val id = nextBlitterId++
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        blitters[id] = bmp to Canvas(bmp)
        return id
    }

    override fun blitterFree(id: Int) {
        blitters.remove(id)?.first?.recycle()
    }

    override fun blitterSave(id: Int, x: Int, y: Int) {
        val src = backing ?: return
        val (dst, dstCanvas) = blitters[id] ?: return
        val w = dst.width
        val h = dst.height
        scratchSrcRect.set(x, y, x + w, y + h)
        scratchDstRect.set(0, 0, w, h)
        dstCanvas.drawBitmap(src, scratchSrcRect, scratchDstRect, null)
    }

    override fun blitterLoad(id: Int, x: Int, y: Int) {
        val c = canvas ?: return
        val (src, _) = blitters[id] ?: return
        c.drawBitmap(src, x.toFloat(), y.toFloat(), null)
    }
}
