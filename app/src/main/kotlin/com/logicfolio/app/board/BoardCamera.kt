package com.logicfolio.app.board

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.logicfolio.app.theme.FolioMotion
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal const val BOARD_FIT_FRACTION = 0.89f

class BoardCameraState {
    private var boardWidth = 0
    private var boardHeight = 0
    private var settling: Job? = null
    var scale by mutableFloatStateOf(1f)
    var offsetX by mutableFloatStateOf(0f)
    var offsetY by mutableFloatStateOf(0f)
    var fitScale by mutableFloatStateOf(1f)
    var viewport by mutableStateOf(IntSize.Zero)
    var initialized by mutableStateOf(false)

    val isZoomed by derivedStateOf { abs(scale / fitScale - 1f) > 0.01f }

    fun fitTo(viewportSize: IntSize, boardW: Int, boardH: Int) {
        if (viewportSize.width <= 0 || viewportSize.height <= 0 || boardW <= 0 || boardH <= 0) return
        stopSettling()
        boardWidth = boardW
        boardHeight = boardH
        val nextFit = minOf(
            (viewportSize.width * BOARD_FIT_FRACTION) / boardW,
            (viewportSize.height * BOARD_FIT_FRACTION) / boardH,
        ).coerceAtMost(4f)
        viewport = viewportSize
        fitScale = nextFit
        scale = nextFit
        offsetX = (viewportSize.width - boardW * nextFit) * 0.5f
        offsetY = (viewportSize.height - boardH * nextFit) * 0.5f
        initialized = true
    }

    /** Keep the same board point under the viewport center as the window or tile size changes. */
    internal fun resize(viewportSize: IntSize, boardW: Int, boardH: Int) {
        if (!initialized || !isZoomed) return fitTo(viewportSize, boardW, boardH)
        if (viewportSize.width <= 0 || viewportSize.height <= 0 || boardW <= 0 || boardH <= 0) return
        val focusX = (viewport.width * 0.5f - offsetX) / (boardWidth * scale)
        val focusY = (viewport.height * 0.5f - offsetY) / (boardHeight * scale)
        val zoom = (scale / fitScale).coerceIn(1f, 4f)
        fitTo(viewportSize, boardW, boardH)
        scale = fitScale * zoom
        offsetX = viewport.width * 0.5f - focusX * boardWidth * scale
        offsetY = viewport.height * 0.5f - focusY * boardHeight * scale
        panBy(0f, 0f)
    }

    internal fun panBy(dx: Float, dy: Float) {
        offsetX = boundedOffset(offsetX + dx, viewport.width - boardWidth * scale)
        offsetY = boundedOffset(offsetY + dy, viewport.height - boardHeight * scale)
    }

    internal fun zoomAt(focus: Offset, factor: Float) {
        stopSettling()
        val next = (scale * factor).coerceIn(fitScale, fitScale * 4f)
        val ratio = next / scale
        scale = next
        panBy((focus.x - offsetX) * (1f - ratio), (focus.y - offsetY) * (1f - ratio))
    }

    internal fun pinch(previous: Offset, focus: Offset, factor: Float) {
        val next = (scale * factor).coerceIn(fitScale * 0.8f, fitScale * 4.5f)
        val ratio = next / scale
        scale = next
        val rawX = focus.x - (previous.x - offsetX) * ratio
        val rawY = focus.y - (previous.y - offsetY) * ratio
        offsetX = rubberBandOffset(rawX, viewport.width - boardWidth * scale)
        offsetY = rubberBandOffset(rawY, viewport.height - boardHeight * scale)
    }

    internal fun stopSettling(): Boolean {
        val spring = settling ?: return false
        settling = null
        if (!spring.isActive) return false
        spring.cancel()
        return true
    }

    internal fun settle(
        scaleAnim: Animatable<Float, *>,
        oxAnim: Animatable<Float, *>,
        oyAnim: Animatable<Float, *>,
        scope: CoroutineScope,
    ) {
        stopSettling()
        val targetScale = scale.coerceIn(fitScale, fitScale * 4f)
        val targetX = boundedOffset(offsetX, viewport.width - boardWidth * targetScale)
        val targetY = boundedOffset(offsetY, viewport.height - boardHeight * targetScale)
        settling = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            scaleAnim.snapTo(scale)
            oxAnim.snapTo(offsetX)
            oyAnim.snapTo(offsetY)
            launch { scaleAnim.animateTo(targetScale, FolioMotion.snappyTile) { scale = value } }
            launch { oxAnim.animateTo(targetX, FolioMotion.snappyTile) { offsetX = value } }
            launch { oyAnim.animateTo(targetY, FolioMotion.snappyTile) { offsetY = value } }
        }
    }

    fun screenToGame(pos: Offset): Offset =
        Offset((pos.x - offsetX) / scale, (pos.y - offsetY) / scale)
}

private fun boundedOffset(position: Float, freeSpace: Float): Float =
    if (freeSpace >= 0f) freeSpace * 0.5f else position.coerceIn(freeSpace, 0f)

private fun rubberBandOffset(position: Float, freeSpace: Float): Float {
    val edge = boundedOffset(position, freeSpace)
    return if (position == edge) edge else edge + FolioMotion.rubberBand(position - edge, 90f)
}
