package com.logicfolio.app.board.render

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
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
    private val boldTypeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    private val mediumTypeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    private val bounds = Rect()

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
        paint.getTextBounds(text, 0, text.length, bounds)
        val baselineY = cy - (bounds.top + bounds.bottom) * 0.5f
        scope.drawContext.canvas.nativeCanvas.drawText(text, cx, baselineY, paint)
    }
}
