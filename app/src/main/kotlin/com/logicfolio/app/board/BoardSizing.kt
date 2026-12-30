package com.logicfolio.app.board

import kotlin.math.max
import name.boyle.chris.sgtpuzzles.engine.Cube
import name.boyle.chris.sgtpuzzles.engine.Flip
import name.boyle.chris.sgtpuzzles.engine.Game
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.Mosaic
import name.boyle.chris.sgtpuzzles.engine.Pattern
import name.boyle.chris.sgtpuzzles.engine.SgtpSave

private const val MIN_TILE_PX = 24
private const val MAX_SIDE_PX = 2048
// Eight million grid positions use 32 MiB at one Int per position, before object overhead.
private const val MAX_IMPORTED_TILE_STATES = 8L * 1024 * 1024

internal class BoardSizeException : IllegalArgumentException()

/** One ARGB_8888 surface occupies at most 16 MiB. Check each side before any multiplication. */
internal fun requireSurfaceFits(width: Int, height: Int) {
    if (width !in 1..MAX_SIDE_PX || height !in 1..MAX_SIDE_PX) throw BoardSizeException()
}

/** Check the dimensions before the engine builds a grid, generates a puzzle, or replays moves. */
internal fun requireBoardFits(game: Game, params: Game.Params, full: Boolean = true) {
    // Cube enumerates every square even during validation. Its widest row spans at least
    // the larger dimension, or its height does for a rectangular grid.
    if (params is Cube.Params && max(params.d1, params.d2) > MAX_SIDE_PX / MIN_TILE_PX) {
        throw BoardSizeException()
    }
    game.validateParams(params, full)?.let { throw IllegalArgumentException(it) }
    if (full && params is Flip.Params) {
        // Flip packs the click matrix and the grid separately, four bits per hex digit.
        // A board can fit the surface but exceed the save reader's DESC limit.
        val cells = params.width.toLong() * params.height
        val descLength = (cells * cells + 3) / 4 + 1 + (cells + 3) / 4
        if (descLength > SgtpSave.MAX_VALUE_LENGTH) throw BoardSizeException()
    }
    val size = game.computeSize(params, MIN_TILE_PX)
    requireSurfaceFits(size.width, size.height)
    // The engine reports Int dimensions. A very long row can wrap back into range at
    // 24 px. Probe again with a coprime scale large enough for Tracks' six-pixel grid.
    if (params !is Cube.Params) {
        val probe = game.computeSize(params, 7)
        requireSurfaceFits(probe.width, probe.height)
    }
}

internal fun requireBoardFits(game: Game, paramsText: String, full: Boolean) =
    requireBoardFits(game, game.decodeParams(paramsText), full)

internal fun requireBoardFits(game: Game, save: SgtpSave, imported: Boolean = true) {
    require(save.value("GAME") == game.name) { "Save belongs to a different game" }
    // Older PARAMS records can omit generation options. Midend checks and restores
    // those options. Only the dimensions of an existing puzzle matter here.
    requireBoardFits(game, requireNotNull(save.value("PARAMS")), full = false)
    val current = game.decodeParams(requireNotNull(save.value("CPARAMS")))
    requireBoardFits(game, current, full = false)
    val moves = save.records.count { it.key == "MOVE" || it.key == "SOLVE" || it.key == "RESTART" }
    require(save.value("NSTATES")?.toIntOrNull() == moves + 1) { "Invalid save history length" }
    // Imported moves can expand a short text into thousands of retained board copies.
    // Use the board footprint as an estimate. Local games already fit while being played.
    if (imported) {
        val size = game.computeSize(current, MIN_TILE_PX)
        val columns = (size.width + MIN_TILE_PX - 1) / MIN_TILE_PX
        val rows = (size.height + MIN_TILE_PX - 1) / MIN_TILE_PX
        if (columns.toLong() * rows * (moves + 1L) > MAX_IMPORTED_TILE_STATES) throw BoardSizeException()
        if (current is Flip.Params && !flipMatricesFit(current, 1 + save.records.count { it.key == "RESTART" })) {
            throw BoardSizeException()
        }
    }
}

// Flip shares its byte matrix across moves. Each restart decodes a separate copy.
private fun flipMatricesFit(params: Flip.Params, count: Int): Boolean {
    val cells = params.width.toLong() * params.height
    return cells * cells * count <= MAX_IMPORTED_TILE_STATES * Int.SIZE_BYTES
}

internal fun Midend.canAllocateRestart(): Boolean {
    val params = currentParams as? Flip.Params ?: return true
    if (flipMatricesFit(params, stateCount + 1)) return true
    // The redo branch remains live until the replacement state has been created.
    return flipMatricesFit(params, 2 + serialise().records.count { it.key == "RESTART" })
}

/**
 * Match the fitted board in physical pixels. Several games leave a single pixel
 * between cells, which the camera can skip when shrinking a larger bitmap.
 */
internal fun computeCrispTileSize(
    game: Game,
    params: Game.Params,
    ui: Game.Ui,
    viewportWidthPx: Int,
    viewportHeightPx: Int = viewportWidthPx,
): Int {
    val targetW = (viewportWidthPx * BOARD_FIT_FRACTION).toInt().coerceIn(1, 1850)
    val targetH = (viewportHeightPx * BOARD_FIT_FRACTION).toInt().coerceIn(1, 1850)
    val probeTs = 32
    val probeSize = game.computeSize(params, ui, probeTs)
    val scaleW = targetW.toFloat() / probeSize.width.coerceAtLeast(1)
    val scaleH = targetH.toFloat() / probeSize.height.coerceAtLeast(1)

    // The largest Pattern and Mosaic presets need smaller cells on narrow screens.
    // Keep the 24 px estimate for validation and save history limits.
    val minTile = if (game === Pattern || game === Mosaic) 8 else MIN_TILE_PX
    var ts = (probeTs * minOf(scaleW, scaleH)).toInt().coerceIn(minTile, 360)

    while (true) {
        val actual = game.computeSize(params, ui, ts)
        if ((actual.width <= targetW && actual.height <= targetH) || ts == minTile) {
            requireSurfaceFits(actual.width, actual.height)
            return ts
        }
        val shrink = minOf(targetW.toFloat() / actual.width, targetH.toFloat() / actual.height)
        ts = (ts * shrink).toInt().coerceAtMost(ts - 1).coerceAtLeast(minTile)
    }
}

/**
 * Computes a crisp HiDPI tile size for a zoomed bitmap board, capped strictly at
 * [RASTER_ZOOM_MAX_SIDE_PX] without ever throwing [BoardSizeException].
 */
internal fun computeZoomTileSize(
    game: Game,
    params: Game.Params,
    ui: Game.Ui,
    baseTileSize: Int,
    zoomMultiplier: Float,
    maxSidePx: Int = RASTER_ZOOM_MAX_SIDE_PX,
): Int {
    val safeBase = baseTileSize.coerceAtLeast(8)
    var ts = (safeBase * zoomMultiplier.coerceAtLeast(1f)).toInt().coerceIn(safeBase, 320)
    while (ts > safeBase) {
        val actual = game.computeSize(params, ui, ts)
        if (actual.width <= maxSidePx && actual.height <= maxSidePx) return ts
        val shrink = minOf(maxSidePx.toFloat() / actual.width, maxSidePx.toFloat() / actual.height)
        ts = (ts * shrink).toInt().coerceAtMost(ts - 1).coerceAtLeast(safeBase)
    }
    return safeBase
}
