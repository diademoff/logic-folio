package com.logicfolio.app.board

import android.os.SystemClock
import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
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

internal data class ElementAnim(
    val startMs: Long,
    val delayMs: Long = 0L,
    val durationMs: Long = 320L,
    val initialAngleDeg: Float = 0f,
)

/**
 * Per-element 120 FPS animation state tracker diffing consecutive [GameBoardSnapshot]s.
 *
 * Drives true physical animations: 90-degree spring rotations in `Net`, distance-cascaded
 * tile flips in `Mines`, ink stroke draw-in in `Loopy`/`Slant`/`Bridges`, pop-in tents in
 * `Tents`, wall rises & region blooms in `Galaxies`, and tactile touch-down press depth.
 */
class NativeBoardAnimator {

    private var prevSnapshot: GameBoardSnapshot? = null
    private var prevMinesCells: IntArray? = null
    private var prevFloodGrid: IntArray? = null
    private val cellAnims = HashMap<Int, ElementAnim>()
    private val edgeAnims = HashMap<Int, ElementAnim>()
    private var winStartMs: Long = 0L
    private var netPulseEndMs = 0L
    private var latestAnimEndMs: Long = 0L

    var pressedGamePos: Offset? = null
    var liveDragGamePos: Offset? = null
    var lastTapGamePos: Offset? = null

    private var currentRevision = -1
    var snapshotStartMs = 0L
        private set

    /** Publish the diff with its board. History positions are samples, not new moves. */
    internal fun synchronize(
        revision: Int,
        next: GameBoardSnapshot?,
        reducedMotion: Boolean,
        historyPreview: Boolean,
        tileSize: Float,
        nowMs: Long = SystemClock.uptimeMillis(),
    ) {
        if (currentRevision != revision) {
            reset()
            lastTapGamePos = null
            currentRevision = revision
        }
        if (prevSnapshot !== next) snapshotStartMs = nowMs
        onSnapshotChanged(next, reducedMotion || historyPreview, lastTapGamePos, tileSize, nowMs)
    }

    fun reset() {
        prevSnapshot = null
        prevMinesCells = null
        prevFloodGrid = null
        cellAnims.clear()
        edgeAnims.clear()
        winStartMs = 0L
        netPulseEndMs = 0L
        latestAnimEndMs = 0L
        pressedGamePos = null
        liveDragGamePos = null
    }

    fun onSnapshotChanged(
        next: GameBoardSnapshot?,
        reducedMotion: Boolean,
        tapOrigin: Offset? = null,
        tileSize: Float = 64f,
        nowMs: Long = SystemClock.uptimeMillis(),
    ) {
        val prev = prevSnapshot
        prevSnapshot = next
        if (next == null || reducedMotion) {
            cellAnims.clear()
            edgeAnims.clear()
            winStartMs = 0L
            netPulseEndMs = 0L
            latestAnimEndMs = 0L
            prevMinesCells = null
            prevFloodGrid = null
            return
        }
        if (next === prev) return
        val now = nowMs
        if (next is NetSnapshot) {
            netPulseEndMs = now + NET_PULSE_MS
        }
        if (prev == null) return

        if (next.completed && !prev.completed) {
            winStartMs = now
            extendEnd(now + 1150L)
        }

        when {
            prev is MinesSnapshot && next is MinesSnapshot && prev.cells.size == next.cells.size ->
                diffMines(prev, next, now, tapOrigin, tileSize.coerceAtLeast(16f))
            prev is NetSnapshot && next is NetSnapshot && prev.wires.size == next.wires.size ->
                diffNet(prev, next, now)
            prev is LoopySnapshot && next is LoopySnapshot && prev.edges.size == next.edges.size ->
                diffLoopy(prev, next, now)
            prev is BridgesSnapshot && next is BridgesSnapshot ->
                diffBridges(prev, next, now)
            prev is SoloSnapshot && next is SoloSnapshot && prev.grid.size == next.grid.size ->
                diffIntGrid(prev.grid, next.grid, now, 300L)
            prev is TentsSnapshot && next is TentsSnapshot && prev.cells.size == next.cells.size ->
                diffIntGrid(prev.cells, next.cells, now, 340L)
            prev is SlantSnapshot && next is SlantSnapshot && prev.cells.size == next.cells.size ->
                diffIntGrid(prev.cells, next.cells, now, 260L)
            prev is GalaxiesSnapshot && next is GalaxiesSnapshot &&
                prev.hWalls.size == next.hWalls.size && prev.vWalls.size == next.vWalls.size ->
                diffGalaxies(prev, next, now)
            prev is FloodSnapshot && next is FloodSnapshot && prev.grid.size == next.grid.size ->
                diffFlood(prev, next, now)
        }
    }

    /** Returns the previous Mines cell value while a cascade cell is still waiting for its wave delay. */
    fun effectiveMinesCell(index: Int, currentCell: Int, nowMs: Long): Int {
        val a = cellAnims[index] ?: return currentCell
        if (a.delayMs <= 0L || nowMs >= a.startMs + a.delayMs) return currentCell
        val prev = prevMinesCells ?: return currentCell
        return if (index in prev.indices) prev[index] else currentCell
    }

    /** Returns the previous Flood color while an absorbed cell waits for the liquid BFS wave to reach it. */
    fun effectiveFloodColor(index: Int, currentColor: Int, nowMs: Long): Int {
        val a = cellAnims[index] ?: return currentColor
        if (a.delayMs <= 0L || nowMs >= a.startMs + a.delayMs) return currentColor
        val prev = prevFloodGrid ?: return currentColor
        return if (index in prev.indices) prev[index] else currentColor
    }

    private fun diffFlood(prev: FloodSnapshot, next: FloodSnapshot, now: Long) {
        prevFloodGrid = prev.grid
        for (y in 0 until next.height) {
            for (x in 0 until next.width) {
                val i = y * next.width + x
                if (prev.grid[i] != next.grid[i]) {
                    val delay = ((x + y) * 14L).coerceAtMost(260L)
                    cellAnims[i] = ElementAnim(now, delay, 320L)
                    extendEnd(now + delay + 320L)
                }
            }
        }
    }

    fun hasActiveAnimations(nowMs: Long): Boolean = nowMs < netPulseEndMs || nowMs < latestAnimEndMs

    internal fun netSourcePulse(nowMs: Long): Float {
        val remaining = netPulseEndMs - nowMs
        if (remaining <= 0L || remaining >= NET_PULSE_MS) return 0.72f
        return 0.72f + 0.28f * sin(PI.toFloat() * remaining / NET_PULSE_MS)
    }

    /** Underdamped spring pop scale (0.82 -> 1.09 -> 0.98 -> 1.0) for a cell index. */
    fun cellPopScale(index: Int, nowMs: Long): Float {
        val a = cellAnims[index] ?: return 1f
        val elapsed = nowMs - a.startMs - a.delayMs
        if (elapsed < 0L) return 1f
        val t = (elapsed.toFloat() / a.durationMs).coerceIn(0f, 1f)
        if (t >= 1f) return 1f
        return (1f - 0.18f * exp(-6.8f * t) * cos(t * 2.6f * PI.toFloat())).coerceIn(0.80f, 1.15f)
    }

    /** Normalized 0..1 progress for stroke draw-in (Slant diagonals, Loopy edges, Galaxies walls). */
    fun cellStrokeProgress(index: Int, nowMs: Long): Float {
        val a = cellAnims[index] ?: return 1f
        val elapsed = nowMs - a.startMs - a.delayMs
        if (elapsed <= 0L) return 0f
        val t = (elapsed.toFloat() / a.durationMs).coerceIn(0f, 1f)
        return 1f - (1f - t) * (1f - t) * (1f - t)
    }

    fun edgeProgress(edgeIndex: Int, nowMs: Long): Float {
        val a = edgeAnims[edgeIndex] ?: return 1f
        val elapsed = nowMs - a.startMs - a.delayMs
        if (elapsed <= 0L) return 0f
        val t = (elapsed.toFloat() / a.durationMs).coerceIn(0f, 1f)
        return 1f - (1f - t) * (1f - t) * (1f - t)
    }

    /** Spring-eased residual rotation offset (degrees) for a Net tile. */
    fun netAngleOffsetDeg(index: Int, nowMs: Long): Float {
        val a = cellAnims[index] ?: return 0f
        if (a.initialAngleDeg == 0f) return 0f
        val elapsed = nowMs - a.startMs
        if (elapsed <= 0L) return a.initialAngleDeg
        val t = (elapsed.toFloat() / a.durationMs).coerceIn(0f, 1f)
        if (t >= 1f) return 0f
        return a.initialAngleDeg * exp(-8.0f * t) * cos(t * 1.9f * PI.toFloat())
    }

    /** Diagonal win cascade scale boost (1.0 -> 1.14 -> 1.0) after puzzle completion. */
    fun winWaveScale(diagIndex: Int, maxDiag: Int, nowMs: Long): Float {
        if (winStartMs == 0L) return 1f
        val delay = (diagIndex.toFloat() / maxDiag.coerceAtLeast(1) * 420f).toLong()
        val elapsed = nowMs - winStartMs - delay
        if (elapsed < 0L || elapsed > 520L) return 1f
        val t = elapsed / 520f
        return 1f + 0.14f * exp(-4.5f * t) * sin(t * 2.2f * PI.toFloat())
    }

    fun winSparkProgress(nowMs: Long): Float {
        if (winStartMs == 0L) return -1f
        val elapsed = (nowMs - winStartMs).toFloat()
        return if (elapsed in 0f..1050f) elapsed / 1050f else -1f
    }

    private fun diffMines(prev: MinesSnapshot, next: MinesSnapshot, now: Long, tapOrigin: Offset?, tileSize: Float) {
        val w = next.width
        val ox = if (tapOrigin != null) ((tapOrigin.x - 8f) / tileSize) else w * 0.5f
        val oy = if (tapOrigin != null) ((tapOrigin.y - 8f) / tileSize) else next.height * 0.5f
        var changedCount = 0
        for (i in next.cells.indices) {
            if (prev.cells[i] != next.cells[i]) changedCount++
        }
        val cascade = changedCount > 2
        prevMinesCells = if (cascade) prev.cells else null
        for (i in next.cells.indices) {
            if (prev.cells[i] != next.cells[i]) {
                val gx = i % w
                val gy = i / w
                val delay = if (cascade) (hypot(gx - ox, gy - oy) * 26f).toLong().coerceAtMost(240L) else 0L
                cellAnims[i] = ElementAnim(now, delay, 300L)
                extendEnd(now + delay + 320L)
            }
        }
    }

    private fun diffNet(prev: NetSnapshot, next: NetSnapshot, now: Long) {
        for (i in next.wires.indices) {
            val oldW = prev.wires[i]
            val newW = next.wires[i]
            if (oldW != newW) {
                val ccw = rotateMaskCcw(oldW)
                val cw = rotateMaskCw(oldW)
                val offsetDeg = when {
                    ccw == newW -> +90f // rotated -90° visually, animate from +90° back to 0°
                    cw == newW -> -90f
                    else -> +180f
                }
                // Accumulate residual angle on rapid interruptive taps so rotation stays continuous.
                val residual = netAngleOffsetDeg(i, now)
                cellAnims[i] = ElementAnim(now, 0L, 280L, initialAngleDeg = (residual + offsetDeg).coerceIn(-360f, 360f))
                extendEnd(now + 310L)
            } else if (prev.locked[i] != next.locked[i] || prev.powered[i] != next.powered[i]) {
                cellAnims[i] = ElementAnim(now, 0L, 240L)
                extendEnd(now + 260L)
            }
        }
    }

    private fun diffLoopy(prev: LoopySnapshot, next: LoopySnapshot, now: Long) {
        for (i in next.edges.indices) {
            if (prev.edges[i].state != next.edges[i].state) {
                edgeAnims[i] = ElementAnim(now, 0L, 220L)
                extendEnd(now + 250L)
            }
        }
    }

    private fun diffBridges(prev: BridgesSnapshot, next: BridgesSnapshot, now: Long) {
        val prevMap = prev.bridges.associateBy { bridgeKey(it.x1, it.y1, it.x2, it.y2) }
        for (b in next.bridges) {
            val k = bridgeKey(b.x1, b.y1, b.x2, b.y2)
            if (prevMap[k]?.count != b.count) {
                edgeAnims[k] = ElementAnim(now, 0L, 260L)
                extendEnd(now + 280L)
            }
        }
        for (idx in next.islands.indices) {
            if (idx < prev.islands.size && prev.islands[idx].current != next.islands[idx].current) {
                cellAnims[idx] = ElementAnim(now, 0L, 280L)
                extendEnd(now + 300L)
            }
        }
    }

    private fun diffIntGrid(prev: IntArray, next: IntArray, now: Long, dur: Long) {
        for (i in next.indices) {
            if (prev[i] != next[i]) {
                cellAnims[i] = ElementAnim(now, 0L, dur)
                extendEnd(now + dur + 30L)
            }
        }
    }

    private fun diffGalaxies(prev: GalaxiesSnapshot, next: GalaxiesSnapshot, now: Long) {
        for (i in next.hWalls.indices) {
            if (prev.hWalls[i] != next.hWalls[i]) {
                edgeAnims[i] = ElementAnim(now, 0L, 220L)
                extendEnd(now + 240L)
            }
        }
        val offset = next.hWalls.size + 16
        for (i in next.vWalls.indices) {
            if (prev.vWalls[i] != next.vWalls[i]) {
                edgeAnims[offset + i] = ElementAnim(now, 0L, 220L)
                extendEnd(now + 240L)
            }
        }
        for (i in next.cellColors.indices) {
            if (prev.cellColors[i] != next.cellColors[i]) {
                cellAnims[i] = ElementAnim(now, 0L, 360L)
                extendEnd(now + 380L)
            }
        }
    }

    private fun extendEnd(endMs: Long) {
        if (endMs > latestAnimEndMs) latestAnimEndMs = endMs
    }

    companion object {
        private const val NET_PULSE_MS = 900L

        // Net wire bitmask: R=1, U=2, L=4, D=8. CCW: R->U->L->D->R
        private fun rotateMaskCcw(m: Int): Int = ((m and 0x07) shl 1) or ((m and 0x08) ushr 3)
        private fun rotateMaskCw(m: Int): Int = ((m and 0x0E) ushr 1) or ((m and 0x01) shl 3)
        internal fun bridgeKey(x1: Int, y1: Int, x2: Int, y2: Int): Int =
            ((x1 * 31 + y1) * 31 + x2) * 31 + y2
    }
}
