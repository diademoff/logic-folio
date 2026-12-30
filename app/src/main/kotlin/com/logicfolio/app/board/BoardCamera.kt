package com.logicfolio.app.board

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.logicfolio.app.theme.FolioMotion
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal const val BOARD_FIT_FRACTION = 0.94f
internal const val RASTER_ZOOM_MAX_SIDE_PX = 2048

@Stable
class BoardCameraState {
    private var boardWidth = 0
    private var boardHeight = 0
    private var settling: Job? = null
    private var settleGen = 0
    var scale by mutableFloatStateOf(1f)
    var offsetX by mutableFloatStateOf(0f)
    var offsetY by mutableFloatStateOf(0f)
    var fitScale by mutableFloatStateOf(1f)
    var viewport by mutableStateOf(IntSize.Zero)
    var initialized by mutableStateOf(false)
    var isInteracting by mutableStateOf(false)
    var isSettling by mutableStateOf(false)
        private set

    val contentWidth: Int get() = boardWidth
    val contentHeight: Int get() = boardHeight
    val isZoomed by derivedStateOf { abs(scale / fitScale - 1f) > 0.01f }

    fun maxScale(isBitmap: Boolean = false): Float {
        if (!isBitmap) return fitScale * 4f
        val fitSide = maxOf(boardWidth * fitScale, boardHeight * fitScale).coerceAtLeast(1f)
        val cap = minOf(4.5f, 2.0f * RASTER_ZOOM_MAX_SIDE_PX / fitSide).coerceAtLeast(1.5f)
        return fitScale * cap
    }

    fun fitTo(viewportSize: IntSize, boardW: Int, boardH: Int) {
        if (viewportSize.width <= 0 || viewportSize.height <= 0 || boardW <= 0 || boardH <= 0) return
        stopSettling()
        boardWidth = boardW
        boardHeight = boardH
        val rawFit = minOf(
            (viewportSize.width * BOARD_FIT_FRACTION) / boardW,
            (viewportSize.height * BOARD_FIT_FRACTION) / boardH,
        ).coerceAtMost(4f)
        val nextFit = if (abs(rawFit - 1f) <= 0.02f) 1f else rawFit
        viewport = viewportSize
        fitScale = nextFit
        scale = nextFit
        offsetX = (viewportSize.width - boardW * nextFit) * 0.5f
        offsetY = (viewportSize.height - boardH * nextFit) * 0.5f
        initialized = true
    }

    fun animateFitTo(
        viewportSize: IntSize,
        boardW: Int,
        boardH: Int,
        scope: CoroutineScope,
        reducedMotion: Boolean = false,
        onSettled: () -> Unit = {},
    ) {
        if (viewportSize.width <= 0 || viewportSize.height <= 0 || boardW <= 0 || boardH <= 0) return
        if (reducedMotion || !initialized) {
            fitTo(viewportSize, boardW, boardH)
            onSettled()
            return
        }
        stopSettling()
        boardWidth = boardW
        boardHeight = boardH
        viewport = viewportSize
        val rawFit = minOf(
            (viewportSize.width * BOARD_FIT_FRACTION) / boardW,
            (viewportSize.height * BOARD_FIT_FRACTION) / boardH,
        ).coerceAtMost(4f)
        val nextFit = if (abs(rawFit - 1f) <= 0.02f) 1f else rawFit
        fitScale = nextFit
        val targetX = ((viewportSize.width - boardW * nextFit) * 0.5f).roundToInt().toFloat()
        val targetY = ((viewportSize.height - boardH * nextFit) * 0.5f).roundToInt().toFloat()
        val sAnim = Animatable(scale)
        val xAnim = Animatable(offsetX)
        val yAnim = Animatable(offsetY)
        val gen = ++settleGen
        isSettling = true
        settling = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val j1 = launch { sAnim.animateTo(nextFit, FolioMotion.settle) { scale = value } }
                val j2 = launch { xAnim.animateTo(targetX, FolioMotion.settle) { offsetX = value } }
                val j3 = launch { yAnim.animateTo(targetY, FolioMotion.settle) { offsetY = value } }
                j1.join(); j2.join(); j3.join()
                scale = nextFit
                offsetX = targetX
                offsetY = targetY
                onSettled()
            } finally {
                if (settleGen == gen) isSettling = false
            }
        }
    }

    /** Keep the same board point under the viewport center as the window or tile size changes. */
    internal fun resize(viewportSize: IntSize, boardW: Int, boardH: Int, isBitmap: Boolean = false) {
        if (!initialized || !isZoomed) return fitTo(viewportSize, boardW, boardH)
        if (viewportSize.width <= 0 || viewportSize.height <= 0 || boardW <= 0 || boardH <= 0) return
        val focusX = (viewport.width * 0.5f - offsetX) / (boardWidth * scale)
        val focusY = (viewport.height * 0.5f - offsetY) / (boardHeight * scale)
        val prevRelZoom = scale / fitScale
        fitTo(viewportSize, boardW, boardH)
        val maxRelZoom = maxScale(isBitmap) / fitScale
        scale = fitScale * prevRelZoom.coerceIn(1f, maxRelZoom)
        offsetX = viewport.width * 0.5f - focusX * boardWidth * scale
        offsetY = viewport.height * 0.5f - focusY * boardHeight * scale
        panBy(0f, 0f)
    }

    internal fun panBy(dx: Float, dy: Float) {
        stopSettling()
        offsetX = boundedOffset(offsetX + dx, viewport.width - boardWidth * scale)
        offsetY = boundedOffset(offsetY + dy, viewport.height - boardHeight * scale)
    }

    internal fun fling(
        velocityX: Float,
        velocityY: Float,
        scope: CoroutineScope,
        reducedMotion: Boolean = false,
        onSettled: () -> Unit = {},
    ) {
        if (reducedMotion || !isZoomed) return
        val speedSq = velocityX * velocityX + velocityY * velocityY
        if (speedSq < 140f * 140f) return
        stopSettling()
        val freeX = viewport.width - boardWidth * scale
        val freeY = viewport.height - boardHeight * scale
        // Friction 4.6 settles typical 1000-3000 px/s flings (including edge snap-back) within <= 600 ms.
        val decay = exponentialDecay<Float>(frictionMultiplier = 4.6f)
        val xAnim = Animatable(offsetX)
        val yAnim = Animatable(offsetY)
        val gen = ++settleGen
        isSettling = true
        settling = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val jx = launch {
                    var lastVelX = 0f
                    var decayJob: Job? = null
                    decayJob = launch {
                        xAnim.animateDecay(velocityX, decay) {
                            lastVelX = velocity
                            offsetX = rubberBandOffset(value, freeX)
                            if (abs(offsetX - boundedOffset(offsetX, freeX)) > 64f) {
                                decayJob?.cancel()
                            }
                        }
                    }
                    decayJob.join()
                    val edgeX = boundedOffset(offsetX, freeX).roundToInt().toFloat()
                    if (abs(offsetX - edgeX) > 0.5f) {
                        Animatable(offsetX).animateTo(edgeX, FolioMotion.snappyTile, initialVelocity = lastVelX * 0.25f) { offsetX = value }
                    } else {
                        offsetX = edgeX
                    }
                }
                val jy = launch {
                    var lastVelY = 0f
                    var decayJob: Job? = null
                    decayJob = launch {
                        yAnim.animateDecay(velocityY, decay) {
                            lastVelY = velocity
                            offsetY = rubberBandOffset(value, freeY)
                            if (abs(offsetY - boundedOffset(offsetY, freeY)) > 64f) {
                                decayJob?.cancel()
                            }
                        }
                    }
                    decayJob.join()
                    val edgeY = boundedOffset(offsetY, freeY).roundToInt().toFloat()
                    if (abs(offsetY - edgeY) > 0.5f) {
                        Animatable(offsetY).animateTo(edgeY, FolioMotion.snappyTile, initialVelocity = lastVelY * 0.25f) { offsetY = value }
                    } else {
                        offsetY = edgeY
                    }
                }
                jx.join(); jy.join()
                onSettled()
            } finally {
                if (settleGen == gen) isSettling = false
            }
        }
    }

    internal fun zoomAt(focus: Offset, factor: Float, isBitmap: Boolean = false) {
        stopSettling()
        val next = (scale * factor).coerceIn(fitScale, maxScale(isBitmap))
        val ratio = next / scale
        scale = next
        panBy((focus.x - offsetX) * (1f - ratio), (focus.y - offsetY) * (1f - ratio))
    }

    internal fun pinch(previous: Offset, focus: Offset, factor: Float, isBitmap: Boolean = false) {
        val next = (scale * factor).coerceIn(fitScale * 0.8f, maxScale(isBitmap) * 1.12f)
        val ratio = next / scale
        scale = next
        val rawX = focus.x - (previous.x - offsetX) * ratio
        val rawY = focus.y - (previous.y - offsetY) * ratio
        offsetX = rubberBandOffset(rawX, viewport.width - boardWidth * scale)
        offsetY = rubberBandOffset(rawY, viewport.height - boardHeight * scale)
    }

    internal fun stopSettling(): Boolean {
        settleGen++
        isSettling = false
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
        isBitmap: Boolean = false,
        onSettled: () -> Unit = {},
    ) {
        stopSettling()
        val targetScale = scale.coerceIn(fitScale, maxScale(isBitmap))
        val targetX = boundedOffset(offsetX, viewport.width - boardWidth * targetScale).roundToInt().toFloat()
        val targetY = boundedOffset(offsetY, viewport.height - boardHeight * targetScale).roundToInt().toFloat()
        val gen = ++settleGen
        isSettling = true
        settling = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                scaleAnim.snapTo(scale)
                oxAnim.snapTo(offsetX)
                oyAnim.snapTo(offsetY)
                val j1 = launch { scaleAnim.animateTo(targetScale, FolioMotion.snappyTile) { scale = value } }
                val j2 = launch { oxAnim.animateTo(targetX, FolioMotion.snappyTile) { offsetX = value } }
                val j3 = launch { oyAnim.animateTo(targetY, FolioMotion.snappyTile) { offsetY = value } }
                j1.join(); j2.join(); j3.join()
                onSettled()
            } finally {
                if (settleGen == gen) isSettling = false
            }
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
