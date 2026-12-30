package com.logicfolio.app.board.render

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb

/**
 * Reusable zero-allocation crisp vector text helper for native Compose Canvas board renderers.
 */
class BoardTextPainter {
    private val paint = Paint(
        Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG,
    ).apply {
        style = Paint.Style.FILL
        textAlign = Paint.Align.CENTER
        fontFeatureSettings = "tnum"
    }
    private var boldTypeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    private var mediumTypeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    private val monoTypeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    private val bounds = Rect()
    private val centerOffsetCache = HashMap<Long, Float>(64)
    internal val scratchPath = Path()

    internal fun setTypefaces(bold: Typeface, medium: Typeface) {
        if (boldTypeface === bold && mediumTypeface === medium) return
        boldTypeface = bold
        mediumTypeface = medium
        centerOffsetCache.clear()
    }

    fun drawCentered(
        scope: DrawScope,
        text: String,
        cx: Float,
        cy: Float,
        sizePx: Float,
        color: Color,
        bold: Boolean = true,
    ) {
        if (text.isEmpty() || sizePx < 2f) return
        paint.color = color.toArgb()
        paint.textSize = sizePx
        paint.typeface = if (bold) boldTypeface else mediumTypeface
        val halfSum = if (text.length == 1) {
            val key = (text[0].code.toLong() shl 20) or ((sizePx * 4f).toInt().toLong() shl 1) or (if (bold) 1L else 0L)
            centerOffsetCache[key] ?: run {
                paint.getTextBounds(text, 0, 1, bounds)
                val computed = (bounds.top + bounds.bottom) * 0.5f
                if (centerOffsetCache.size < 256) centerOffsetCache[key] = computed
                computed
            }
        } else {
            paint.getTextBounds(text, 0, text.length, bounds)
            (bounds.top + bounds.bottom) * 0.5f
        }
        scope.drawContext.canvas.nativeCanvas.drawText(text, cx, cy - halfSum, paint)
    }

    /** Zero-allocation aligned text drawing for [com.logicfolio.app.board.VectorDrawSink]. */
    fun drawAligned(
        scope: DrawScope,
        text: String,
        x: Float,
        y: Float,
        sizePx: Float,
        color: Color,
        align: Paint.Align,
        verticalCenter: Boolean,
        fixedWidth: Boolean,
        maxRightWidthPx: Float = 0f,
    ) {
        if (text.isEmpty() || sizePx < 2f) return
        paint.color = color.toArgb()
        paint.typeface = if (fixedWidth) monoTypeface else boldTypeface
        paint.textAlign = align
        paint.textSize = sizePx
        if (maxRightWidthPx > 0f && align == Paint.Align.RIGHT) {
            val adv = paint.measureText(text)
            if (adv > maxRightWidthPx) paint.textSize = sizePx * (maxRightWidthPx / adv)
        }
        val drawY = if (verticalCenter) {
            paint.getTextBounds(text, 0, text.length, bounds)
            y - (bounds.top + bounds.bottom) * 0.5f
        } else {
            y
        }
        scope.drawContext.canvas.nativeCanvas.drawText(text, x, drawY, paint)
        paint.textAlign = Paint.Align.CENTER
    }

    companion object {
        private val SMALL_INTS = Array(100) { it.toString() }
        fun smallInt(value: Int): String = if (value in SMALL_INTS.indices) SMALL_INTS[value] else value.toString()
    }
}

/** Bounded thread-safe cache for Stroke and PathEffect instances keyed by quantized pixel sizes. */
internal object BoardStrokeCache {
    private val lock = Any()
    private val strokes = LinkedHashMap<Int, Stroke>(24, 0.75f, true)
    private val dashes = LinkedHashMap<Long, PathEffect>(8, 0.75f, true)

    fun stroke(widthPx: Float): Stroke {
        val key = (widthPx * 4f).toInt()
        return synchronized(lock) {
            strokes[key] ?: Stroke(width = widthPx).also {
                if (strokes.size >= 48) strokes.remove(strokes.keys.first())
                strokes[key] = it
            }
        }
    }

    fun dash(onPx: Float, offPx: Float): PathEffect {
        val key = ((onPx * 4f).toInt().toLong() shl 32) or ((offPx * 4f).toInt().toLong() and 0xFFFFFFFFL)
        return synchronized(lock) {
            dashes[key] ?: PathEffect.dashPathEffect(floatArrayOf(onPx, offPx), 0f).also {
                if (dashes.size >= 16) dashes.remove(dashes.keys.first())
                dashes[key] = it
            }
        }
    }
}
