package com.logicfolio.showcase

import name.boyle.chris.sgtpuzzles.engine.Game

/** Pure-JVM resource-free text identifier resolved to localized strings in Android UI modules. */
@JvmInline
value class TextKey(val value: String)

enum class PuzzleCategory {
    DEDUCTION,
    LOOPS_AND_LINKS,
    NUMBERS,
    REGIONS,
    SPATIAL,
}

/**
 * How single-finger drag past `touchSlop` behaves on this puzzle board.
 *
 * - [MULTI_CELL_PAINT]: line-stepping multi-cell swipe (e.g., Loopy, Tents, Slant).
 * - [NATIVE_ENGINE_DRAG]: continuous `DOWN -> DRAG* -> RELEASE` handled by `:engine`
 *   (e.g., Bridges, Galaxies, Net, Mines preview).
 * - [TAP_ONLY]: single taps only; dragging pans when zoomed (e.g., Solo).
 */
enum class BoardInputMode {
    MULTI_CELL_PAINT,
    NATIVE_ENGINE_DRAG,
    TAP_ONLY,
}

/**
 * Resolved ARGB palette table for a puzzle board in either Light or Dark theme.
 *
 * Stored as an immutable wrapper around ARGB ints (no Android `Color` import in pure JVM).
 */
class ResolvedBoardPalette(
    val isDark: Boolean,
    val surfaceArgb: Int,
    val inkArgb: Int,
    val accentArgb: Int,
    val errorArgb: Int,
    val spotlightScrimArgb: Int,
    private val colours: IntArray,
    private val circleFillIndex: Int = -1,
    private val circleFillArgb: Int = inkArgb,
) {
    val size: Int get() = colours.size

    fun colourAt(index: Int): Int = colours.getOrElse(index) { inkArgb }

    fun circleFillAt(index: Int): Int = if (index == circleFillIndex) circleFillArgb else colourAt(index)
}

fun interface BoardPaletteMapper {
    fun resolve(game: Game, isDark: Boolean): ResolvedBoardPalette
}

data class ShowcaseGame(
    val game: Game,
    val displayTitleKey: TextKey,
    val taglineKey: TextKey,
    val category: PuzzleCategory,
    val inputMode: BoardInputMode,
    val paletteMapper: BoardPaletteMapper,
    val tutorial: TutorialLesson,
    val primaryActionLabelKey: TextKey,
    val secondaryActionLabelKey: TextKey,
    val hasSecondaryAction: Boolean = true,
) {
    val backendName: String get() = game.backendName
    val supportsDragPaint: Boolean get() = inputMode == BoardInputMode.MULTI_CELL_PAINT
}

/**
 * Deterministic daily seed generator using FNV-1a 64-bit (stable across JVM/Kotlin versions).
 */
object DailySeed {
    private const val FNV_OFFSET_BASIS: Long = -3750763034362895579L // 0xcbf29ce484222325
    private const val FNV_PRIME: Long = 1099511628211L

    fun forDate(backendName: String, isoDate: String): String {
        val input = "logic-folio:daily:$backendName:$isoDate"
        var hash = FNV_OFFSET_BASIS
        for (ch in input) {
            hash = hash xor (ch.code.toLong() and 0xFFL)
            hash *= FNV_PRIME
        }
        return hash.toULong().toString(16).padStart(16, '0')
    }
}
