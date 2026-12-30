package com.logicfolio.app.board.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.logicfolio.app.board.NativeBoardAnimator
import com.logicfolio.app.theme.BoardVisualTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import name.boyle.chris.sgtpuzzles.engine.BoardGeometry
import name.boyle.chris.sgtpuzzles.engine.BridgesSnapshot
import name.boyle.chris.sgtpuzzles.engine.FloodSnapshot
import name.boyle.chris.sgtpuzzles.engine.GalaxiesSnapshot
import name.boyle.chris.sgtpuzzles.engine.GameBoardSnapshot
import name.boyle.chris.sgtpuzzles.engine.LoopySnapshot
import name.boyle.chris.sgtpuzzles.engine.MinesSnapshot
import name.boyle.chris.sgtpuzzles.engine.NetSnapshot
import name.boyle.chris.sgtpuzzles.engine.SlantSnapshot
import name.boyle.chris.sgtpuzzles.engine.SoloSnapshot
import name.boyle.chris.sgtpuzzles.engine.TentsSnapshot

/**
 * Dispatches native 120 FPS vector rendering for all 8 flagship games plus celebratory win sparks.
 */
internal fun DrawScope.drawNativeBoard(
    snapshot: GameBoardSnapshot,
    geometry: BoardGeometry,
    theme: BoardVisualTheme,
    anim: NativeBoardAnimator,
    textPainter: BoardTextPainter,
    nowMs: Long,
) {
    val ts = geometry.tileSize.toFloat().coerceAtLeast(16f)
    when (snapshot) {
        is MinesSnapshot -> drawMinesBoard(snapshot, ts, theme, anim, textPainter, nowMs)
        is SoloSnapshot -> drawSoloBoard(snapshot, ts, theme, anim, textPainter, nowMs)
        is NetSnapshot -> drawNetBoard(snapshot, ts, theme, anim, nowMs)
        is BridgesSnapshot -> drawBridgesBoard(snapshot, ts, theme, anim, textPainter, nowMs)
        is LoopySnapshot -> drawLoopyBoard(snapshot, geometry.width.toFloat(), geometry.height.toFloat(), ts, theme, anim, textPainter, nowMs)
        is SlantSnapshot -> drawSlantBoard(snapshot, ts, theme, anim, textPainter, nowMs)
        is TentsSnapshot -> drawTentsBoard(snapshot, ts, theme, anim, textPainter, nowMs)
        is GalaxiesSnapshot -> drawGalaxiesBoard(snapshot, ts, theme, anim, nowMs)
        is FloodSnapshot -> drawFloodBoard(snapshot, ts, theme, anim, nowMs)
    }

    // Celebratory radial win sparks (zero-allocation)
    val wt = anim.winSparkProgress(nowMs)
    if (wt in 0f..1f) {
        val cx = geometry.width * 0.5f
        val cy = geometry.height * 0.5f
        val maxR = hypot(cx, cy) * 0.88f
        val alpha = (1f - wt) * (1f - wt) * 0.85f
        val strokeW = (ts * 0.065f).coerceIn(3f, 8f)
        for (i in 0 until 14) {
            val angle = (i / 14f) * 2f * PI.toFloat() + wt * 0.35f
            val r0 = maxR * (0.20f + wt * 0.72f)
            val r1 = r0 + strokeW * 4.5f * (1f - wt * 0.5f)
            val col = if (i % 2 == 0) theme.accent else theme.sage
            drawLine(
                color = col.copy(alpha = alpha),
                start = Offset(cx + cos(angle) * r0, cy + sin(angle) * r0),
                end = Offset(cx + cos(angle) * r1, cy + sin(angle) * r1),
                strokeWidth = strokeW,
                cap = StrokeCap.Round,
            )
        }
    }
}
