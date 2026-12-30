package name.boyle.chris.sgtpuzzles.engine

import kotlin.math.abs

/**
 * Typed, immutable, pure-JVM snapshot of the live board state for each of the 8 flagship
 * puzzles. Used by native vector renderers to animate every tile, wire, bridge, tent,
 * diagonal, and galaxy region at 120 FPS while `:engine` remains the single source of truth.
 */
sealed interface GameBoardSnapshot {
    val completed: Boolean
    val progress: Float
}

data class MinesSnapshot(
    val width: Int,
    val height: Int,
    val mineCount: Int,
    /** Raw cell values: -2 unknown, -1 flag, -3 query, -4 start, 0..8 clue, 64 mine, 65 boom, 66 wrong flag. */
    val cells: IntArray,
    /** True when an opened numbered cell already has matching flag count around it. */
    val satisfied: BooleanArray,
    /** True when an opened numbered cell has too many flags around it. */
    val wrongNumber: BooleanArray,
    val dead: Boolean,
    override val completed: Boolean,
    override val progress: Float,
) : GameBoardSnapshot

data class LoopyEdgeSnap(
    val index: Int,
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    /** 0 = LINE_YES, 1 = LINE_UNKNOWN, 2 = LINE_NO */
    val state: Int,
    val isError: Boolean,
)

data class LoopyFaceSnap(
    val cx: Float,
    val cy: Float,
    val clue: Int,
    val satisfied: Boolean,
    val isError: Boolean,
    val vertices: FloatArray,
)

data class LoopySnapshot(
    val edges: List<LoopyEdgeSnap>,
    val faces: List<LoopyFaceSnap>,
    val dotCoords: FloatArray,
    override val completed: Boolean,
    override val progress: Float,
) : GameBoardSnapshot

data class BridgeIslandSnap(
    val x: Int,
    val y: Int,
    val target: Int,
    val current: Int,
    val marked: Boolean,
    val isError: Boolean,
)

data class BridgeSegmentSnap(
    val x1: Int,
    val y1: Int,
    val x2: Int,
    val y2: Int,
    /** Zero marks a blocked route. Positive values count parallel bridges. */
    val count: Int,
    val isError: Boolean,
)

data class BridgesSnapshot(
    val width: Int,
    val height: Int,
    val islands: List<BridgeIslandSnap>,
    val bridges: List<BridgeSegmentSnap>,
    val dragging: Boolean,
    val dragSrcX: Int,
    val dragSrcY: Int,
    val dragDstX: Int,
    val dragDstY: Int,
    val dragIsNoLine: Boolean,
    override val completed: Boolean,
    override val progress: Float,
) : GameBoardSnapshot

data class NetSnapshot(
    val width: Int,
    val height: Int,
    val wrapping: Boolean,
    val sourceX: Int,
    val sourceY: Int,
    val orgX: Int,
    val orgY: Int,
    /** Per-cell wire bitmask (R=1, U=2, L=4, D=8). */
    val wires: IntArray,
    val barriers: IntArray,
    val powered: BooleanArray,
    val locked: BooleanArray,
    val hasError: BooleanArray,
    override val completed: Boolean,
    override val progress: Float,
    /** Direction masks use the same bits as wires. */
    val errorWires: IntArray = IntArray(wires.size) { if (hasError[it]) wires[it] else 0 },
    val cursorIndex: Int = -1,
) : GameBoardSnapshot

data class SoloSnapshot(
    val cr: Int,
    val xtype: Boolean,
    val grid: IntArray,
    val immutable: BooleanArray,
    val pencilMasks: IntArray,
    val blockOf: IntArray,
    val errors: BooleanArray,
    val selectedX: Int,
    val selectedY: Int,
    val showSelection: Boolean,
    val pencilMode: Boolean,
    override val completed: Boolean,
    override val progress: Float,
) : GameBoardSnapshot

data class TentsSnapshot(
    val width: Int,
    val height: Int,
    /** 0 blank, 1 tree, 2 tent, 3 grass/nontent */
    val cells: IntArray,
    val cellErrors: BooleanArray,
    val rowClues: IntArray,
    val rowDone: BooleanArray,
    val rowError: BooleanArray,
    val colClues: IntArray,
    val colDone: BooleanArray,
    val colError: BooleanArray,
    override val completed: Boolean,
    override val progress: Float,
) : GameBoardSnapshot

data class SlantSnapshot(
    val width: Int,
    val height: Int,
    /** 0 empty, +1 backslash (\), -1 slash (/) */
    val cells: IntArray,
    val cellLoopError: BooleanArray,
    /** (width+1)*(height+1), -1 if no clue */
    val clues: IntArray,
    val clueDone: BooleanArray,
    val clueError: BooleanArray,
    override val completed: Boolean,
    override val progress: Float,
) : GameBoardSnapshot

data class GalaxyDotSnap(
    /** Half-grid coords (1..2*w-1, 1..2*h-1). */
    val sx: Int,
    val sy: Int,
    val isBlack: Boolean,
)

/** Half-grid coordinates. The two preview arrows move between cell centers. */
data class GalaxyArrowSnap(
    val sx: Float,
    val sy: Float,
    val dotX: Int,
    val dotY: Int,
    val dragging: Boolean = false,
)

data class GalaxiesSnapshot(
    val width: Int,
    val height: Int,
    val sx: Int,
    val sy: Int,
    val dots: List<GalaxyDotSnap>,
    /** Horizontal walls: (width) x (height + 1). */
    val hWalls: BooleanArray,
    /** Vertical walls: (width + 1) x (height). */
    val vWalls: BooleanArray,
    /** Per-cell region fill: 0 unset, 1 white/completed, 2 black/completed. */
    val cellColors: IntArray,
    val arrows: List<GalaxyArrowSnap>,
    override val completed: Boolean,
    override val progress: Float,
) : GameBoardSnapshot

data class FloodSnapshot(
    val width: Int,
    val height: Int,
    val colours: Int,
    val grid: IntArray,
    /** BFS-connected flooded region starting at (0, 0). */
    val flooded: BooleanArray,
    val moves: Int,
    val movelimit: Int,
    val solnNextColour: Int,
    val cursorX: Int,
    val cursorY: Int,
    val cursorVisible: Boolean,
    override val completed: Boolean,
    override val progress: Float,
) : GameBoardSnapshot

object BoardSnapshotFactory {

    fun capture(game: Game, state: Game.State, ui: Game.Ui, tileSize: Int): GameBoardSnapshot? =
        when (state) {
            is Mines.State -> captureMines(state)
            is Loopy.State -> captureLoopy(state, tileSize)
            is Bridges.State -> captureBridges(state, ui as Bridges.Ui)
            is Net.State -> captureNet(state, ui as Net.Ui)
            // Killer needs the cage outlines and sums drawn by the engine.
            is Solo.State -> if (state.hasKillerCages()) null else captureSolo(state, ui as Solo.Ui)
            is Tents.State -> captureTents(state)
            is Slant.State -> captureSlant(state)
            is Galaxies.State -> captureGalaxies(state, ui as Galaxies.Ui, tileSize)
            is Flood.State -> captureFlood(state, ui as Flood.Ui)
            else -> null
        }

    private fun captureFlood(s: Flood.State, ui: Flood.Ui): FloodSnapshot {
        val w = s.width
        val h = s.height
        val grid = s.grid.copyOf()
        // BFS from (0,0) to compute active flooded region coverage for accurate progress.
        val rootCol = if (grid.isNotEmpty()) grid[0] else 0
        val seen = BooleanArray(grid.size)
        val queue = IntArray(grid.size)
        var head = 0
        var tail = 0
        if (grid.isNotEmpty()) {
            seen[0] = true
            queue[tail++] = 0
        }
        while (head < tail) {
            val cur = queue[head++]
            val cx = cur % w
            val cy = cur / w
            fun visit(nx: Int, ny: Int) {
                if (nx !in 0 until w || ny !in 0 until h) return
                val ni = ny * w + nx
                if (!seen[ni] && grid[ni] == rootCol) {
                    seen[ni] = true
                    queue[tail++] = ni
                }
            }
            visit(cx - 1, cy); visit(cx + 1, cy); visit(cx, cy - 1); visit(cx, cy + 1)
        }
        val prog = if (s.complete) 1f else (tail.toFloat() / grid.size.coerceAtLeast(1)).coerceIn(0f, 0.99f)
        val nextCol = s.soln?.moves?.getOrNull(s.solnpos) ?: -1
        return FloodSnapshot(
            width = w,
            height = h,
            colours = s.colours,
            grid = grid,
            flooded = seen,
            moves = s.moves,
            movelimit = s.movelimit,
            solnNextColour = nextCol,
            cursorX = ui.cx,
            cursorY = ui.cy,
            cursorVisible = ui.cursorVisible,
            completed = s.complete,
            progress = prog,
        )
    }

    private fun captureMines(s: Mines.State): MinesSnapshot {
        val w = s.width
        val h = s.height
        val n = w * h
        val cells = s.grid.copyOf()
        val sat = BooleanArray(n)
        val wrong = BooleanArray(n)
        var openedSafe = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                val v = cells[i]
                if (v in 0..8) {
                    openedSafe++
                    if (v > 0) {
                        var flags = 0
                        for (dy in -1..1) {
                            for (dx in -1..1) {
                                if (dx == 0 && dy == 0) continue
                                val nx = x + dx
                                val ny = y + dy
                                if (nx in 0 until w && ny in 0 until h) {
                                    val nv = cells[ny * w + nx]
                                    if (nv == Mines.MARKED || nv == 64 || nv == 65) flags++
                                }
                            }
                        }
                        if (flags == v) sat[i] = true
                        if (flags > v) wrong[i] = true
                    }
                }
            }
        }
        val totalSafe = (n - s.n).coerceAtLeast(1)
        val prog = if (s.won) 1f else (openedSafe.toFloat() / totalSafe).coerceIn(0f, 0.99f)
        return MinesSnapshot(w, h, s.n, cells, sat, wrong, s.dead, s.won, prog)
    }

    private fun captureLoopy(s: Loopy.State, ts: Int): LoopySnapshot {
        val g = s.grid
        val border = ts / 2
        fun sx(x: Int): Float = (x - g.lowestX).toFloat() * ts / g.tileSize + border
        fun sy(y: Int): Float = (y - g.lowestY).toFloat() * ts / g.tileSize + border

        val edges = g.edges.map { e ->
            LoopyEdgeSnap(
                index = e.index,
                x1 = sx(e.dot1.x),
                y1 = sy(e.dot1.y),
                x2 = sx(e.dot2.x),
                y2 = sy(e.dot2.y),
                state = s.lines[e.index],
                isError = s.lineErrors[e.index],
            )
        }
        var totalClues = 0
        var satClues = 0
        val faces = g.faces.mapIndexed { idx, f ->
            val clue = s.clues[idx]
            var yes = 0
            var unknown = 0
            for (e in f.edges) {
                val edge = e ?: continue
                when (s.lines[edge.index]) {
                    0 -> yes++
                    1 -> unknown++
                }
            }
            val isErr = clue >= 0 && (yes > clue || yes + unknown < clue)
            val isSat = clue >= 0 && yes == clue && !isErr
            if (clue >= 0) {
                totalClues++
                if (isSat) satClues++
            }
            var sumX = 0f
            var sumY = 0f
            var dotCnt = 0
            val verts = FloatArray(f.dots.size * 2)
            for (di in f.dots.indices) {
                val dot = f.dots[di] ?: continue
                val px = sx(dot.x)
                val py = sy(dot.y)
                verts[di * 2] = px
                verts[di * 2 + 1] = py
                sumX += px
                sumY += py
                dotCnt++
            }
            val cnt = dotCnt.coerceAtLeast(1)
            LoopyFaceSnap(sumX / cnt, sumY / cnt, clue, isSat, isErr, verts)
        }
        val dotCoords = FloatArray(g.dots.size * 2)
        for (i in g.dots.indices) {
            dotCoords[i * 2] = sx(g.dots[i].x)
            dotCoords[i * 2 + 1] = sy(g.dots[i].y)
        }
        val prog = if (s.solved) 1f else if (totalClues > 0) (satClues.toFloat() / totalClues).coerceIn(0f, 0.98f) else 0f
        return LoopySnapshot(edges, faces, dotCoords, s.solved, prog)
    }

    private fun captureBridges(s: Bridges.State, u: Bridges.Ui): BridgesSnapshot {
        val w = s.width
        val h = s.height

        val bridges = ArrayList<BridgeSegmentSnap>()
        val islands = ArrayList<BridgeIslandSnap>(s.islands.size)
        var targetSum = 0
        var curSum = 0

        for (isl in s.islands) {
            var count = 0
            for (pt in isl.points) {
                if (pt.off == 0) continue
                val line = if (pt.dx != 0) Bridges.G_LINEH else Bridges.G_LINEV
                val idx = pt.y * w + pt.x
                val flags = s.grid[idx]
                val n = if (flags and line != 0) s.lines[idx] else 0
                count += n
                if (pt.dx < 0 || pt.dy < 0) continue
                val blocked = if (pt.dx != 0) Bridges.G_NOLINEH else Bridges.G_NOLINEV
                if (n > 0 || flags and blocked != 0) {
                    val tx = isl.x + pt.dx * pt.off
                    val ty = isl.y + pt.dy * pt.off
                    val warn = n > 0 && flags and Bridges.G_WARN != 0
                    bridges += BridgeSegmentSnap(isl.x, isl.y, tx, ty, n, warn)
                }
            }
            val iIdx = isl.y * w + isl.x
            val marked = s.grid[iIdx] and Bridges.G_MARK != 0
            val err = Bridges.islandHasError(s, isl)
            islands += BridgeIslandSnap(isl.x, isl.y, isl.count, count, marked, err)
            targetSum += isl.count
            curSum += minOf(count, isl.count)
        }
        val prog = if (s.completed) 1f else if (targetSum > 0) (curSum.toFloat() / targetSum).coerceIn(0f, 0.98f) else 0f
        return BridgesSnapshot(
            width = w,
            height = h,
            islands = islands,
            bridges = bridges,
            dragging = u.dragging,
            dragSrcX = u.dragxSrc,
            dragSrcY = u.dragySrc,
            dragDstX = u.dragxDst,
            dragDstY = u.dragyDst,
            dragIsNoLine = u.dragging && u.dragIsNoline,
            completed = s.completed,
            progress = prog,
        )
    }

    private fun captureNet(s: Net.State, u: Net.Ui): NetSnapshot {
        val n = s.width * s.height
        val feedback = u.feedback(s)
        val wires = IntArray(n)
        val barriers = IntArray(n)
        val powered = BooleanArray(n)
        val locked = BooleanArray(n)
        val hasError = BooleanArray(n)
        val errorWires = IntArray(n)
        for (i in 0 until n) {
            val t = s.tiles[i]
            wires[i] = t and 0x0F
            barriers[i] = s.shared.barriers[i] and 0x0F
            powered[i] = feedback.powered(i)
            locked[i] = (t and 0x10) != 0
            errorWires[i] = feedback.errorWires(i)
            hasError[i] = errorWires[i] != 0
        }
        val fraction = feedback.activeCount.toFloat() / feedback.wireCount.coerceAtLeast(1)
        return NetSnapshot(
            width = s.width,
            height = s.height,
            wrapping = s.wrapping,
            sourceX = u.cx,
            sourceY = u.cy,
            orgX = u.orgX,
            orgY = u.orgY,
            wires = wires,
            barriers = barriers,
            powered = powered,
            locked = locked,
            hasError = hasError,
            completed = s.completed,
            progress = if (s.completed) 1f else fraction.coerceAtMost(0.98f),
            errorWires = errorWires,
            cursorIndex = if (u.curVisible) u.curY * s.width + u.curX else -1,
        )
    }

    private fun captureSolo(s: Solo.State, u: Solo.Ui): SoloSnapshot {
        val cr = s.cr
        val n = cr * cr
        val grid = s.grid.copyOf()
        val imm = s.immutable.copyOf()
        val blockOf = s.blocks.whichBlock.copyOf()
        val pencilMasks = IntArray(n)
        val counts = Solo.digitCounts(s)
        val errors = BooleanArray(n) { Solo.errorFlags(s, counts, it) != 0 }

        for (y in 0 until cr) {
            for (x in 0 until cr) {
                val i = y * cr + x
                var mask = 0
                for (d in 1..cr) {
                    if (s.pencilAt(x, y, d) && d <= 31) mask = mask or (1 shl d)
                }
                pencilMasks[i] = mask
            }
        }
        return SoloSnapshot(
            cr = cr,
            xtype = s.xtype,
            grid = grid,
            immutable = imm,
            pencilMasks = pencilMasks,
            blockOf = blockOf,
            errors = errors,
            selectedX = u.hx,
            selectedY = u.hy,
            showSelection = u.hshow,
            pencilMode = u.hpencil,
            completed = s.completed,
            progress = s.progress(),
        )
    }

    private fun captureTents(s: Tents.State): TentsSnapshot {
        val w = s.width
        val h = s.height
        val cells = s.grid.copyOf()
        val errors = Tents.findErrors(w, h, s.shared.numbers, cells)
        val cellErr = BooleanArray(w * h) { Tents.hasCellError(cells[it], errors[it]) }
        val colClues = IntArray(w) { s.clue(it) }
        val rowClues = IntArray(h) { s.clue(w + it) }
        val colCounts = IntArray(w)
        val rowCounts = IntArray(h)
        var totalTentsNeeded = 0
        for (c in rowClues) totalTentsNeeded += c

        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                if (cells[i] == Tents.TENT) {
                    colCounts[x]++
                    rowCounts[y]++
                }
            }
        }
        val rowDone = BooleanArray(h) { rowCounts[it] == rowClues[it] }
        val rowErr = BooleanArray(h) { errors[w * h + w + it] != 0 }
        val colDone = BooleanArray(w) { colCounts[it] == colClues[it] }
        val colErr = BooleanArray(w) { errors[w * h + it] != 0 }
        val placed = rowCounts.sum()
        val prog = if (s.completed) 1f else if (totalTentsNeeded > 0) (placed.toFloat() / totalTentsNeeded).coerceIn(0f, 0.98f) else 0f
        return TentsSnapshot(w, h, cells, cellErr, rowClues, rowDone, rowErr, colClues, colDone, colErr, s.completed, prog)
    }

    private fun captureSlant(s: Slant.State): SlantSnapshot {
        val w = s.params.width
        val h = s.params.height
        val W = w + 1
        val H = h + 1
        // The engine encodes a backslash as -1. The canvas uses +1.
        val cells = IntArray(s.soln.size) { -s.soln[it] }
        val cellLoopErr = BooleanArray(w * h) { i ->
            val x = i % w
            val y = i / w
            (s.errors[y * W + x] and 2) != 0
        }
        val clues = s.clues.copyOf()
        val clueDone = BooleanArray(W * H)
        val clueErr = BooleanArray(W * H)
        var filled = 0
        for (c in cells) if (c != 0) filled++

        for (cy in 0 until H) {
            for (cx in 0 until W) {
                val idx = cy * W + cx
                val clue = clues[idx]
                if (clue < 0) continue
                var touching = 0
                var empty = 0
                fun checkCell(gx: Int, gy: Int, matchVal: Int) {
                    if (gx !in 0 until w || gy !in 0 until h) return
                    val v = cells[gy * w + gx]
                    if (v == matchVal) touching++ else if (v == 0) empty++
                }
                checkCell(cx - 1, cy - 1, +1) // \ hits bottom-right
                checkCell(cx, cy, +1)         // \ hits top-left
                checkCell(cx, cy - 1, -1)     // / hits bottom-left
                checkCell(cx - 1, cy, -1)     // / hits top-right
                clueErr[idx] = (s.errors[idx] and 1) != 0 || touching > clue || touching + empty < clue
                clueDone[idx] = touching == clue && !clueErr[idx]
            }
        }
        val prog = if (s.completed) 1f else (filled.toFloat() / (w * h).coerceAtLeast(1)).coerceIn(0f, 0.98f)
        return SlantSnapshot(w, h, cells, cellLoopErr, clues, clueDone, clueErr, s.completed, prog)
    }

    private fun captureGalaxies(s: Galaxies.State, ui: Galaxies.Ui, tileSize: Int): GalaxiesSnapshot {
        val w = s.w
        val h = s.h
        val b = s.board
        val fEdgeSet = 2
        val fDotBlack = 8
        val colours = IntArray(w * h)
        Galaxies.checkComplete(s, null, colours)

        val hWalls = BooleanArray(w * (h + 1))
        for (gy in 0..h) {
            for (gx in 0 until w) {
                val ex = 2 * gx + 1
                val ey = 2 * gy
                hWalls[gy * w + gx] = (b.flags[b.index(ex, ey)] and fEdgeSet) != 0
            }
        }
        val vWalls = BooleanArray((w + 1) * h)
        for (gy in 0 until h) {
            for (gx in 0..w) {
                val ex = 2 * gx
                val ey = 2 * gy + 1
                vWalls[gy * (w + 1) + gx] = (b.flags[b.index(ex, ey)] and fEdgeSet) != 0
            }
        }
        val dots = s.dotPositions().map { (dx, dy) ->
            GalaxyDotSnap(dx, dy, (b.flags[b.index(dx, dy)] and fDotBlack) != 0)
        }
        val arrows = buildList {
            for (y in 0 until h) {
                for (x in 0 until w) {
                    if (colours[y * w + x] != 0) continue
                    val sx = 2 * x + 1
                    val sy = 2 * y + 1
                    if (!s.isAssociated(sx, sy)) continue
                    val cell = b.index(sx, sy)
                    val dx = b.dotX[cell]
                    val dy = b.dotY[cell]
                    if (sx == dx && sy == dy) continue
                    if (ui.dragging && ((sx == ui.srcX && sy == ui.srcY) ||
                            (2 * dx - sx == ui.srcX && 2 * dy - sy == ui.srcY))
                    ) continue
                    add(GalaxyArrowSnap(sx.toFloat(), sy.toFloat(), dx, dy))
                }
            }
            if (ui.dragging && tileSize > 0) {
                // Match the engine's integer dot center even for odd tile sizes.
                val dx = (ui.dragX - tileSize - ui.dotX * tileSize / 2) * 2f / tileSize
                val dy = (ui.dragY - tileSize - ui.dotY * tileSize / 2) * 2f / tileSize
                if (dx != 0f || dy != 0f) {
                    add(GalaxyArrowSnap(ui.dotX + dx, ui.dotY + dy, ui.dotX, ui.dotY, dragging = true))
                    add(GalaxyArrowSnap(ui.dotX - dx, ui.dotY - dy, ui.dotX, ui.dotY, dragging = true))
                }
            }
        }
        val solvedCells = colours.count { it > 0 }
        val prog = if (s.completed) 1f else (solvedCells.toFloat() / (w * h).coerceAtLeast(1)).coerceIn(0f, 0.98f)
        return GalaxiesSnapshot(w, h, s.sx, s.sy, dots, hWalls, vWalls, colours, arrows, s.completed, prog)
    }
}
