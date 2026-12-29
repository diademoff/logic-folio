package com.logicfolio.app.board

import androidx.compose.runtime.Immutable
import name.boyle.chris.sgtpuzzles.engine.BOARD_UNIT_CAP
import name.boyle.chris.sgtpuzzles.engine.SPOKEN_WRONG
import name.boyle.chris.sgtpuzzles.engine.SpokenBoard
import name.boyle.chris.sgtpuzzles.engine.SpokenUnit

enum class UnitEffectKind { POP, CONFLICT, WIN_WAVE }

@Immutable
data class UnitVisualEffect(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
    val kind: UnitEffectKind,
    val startDelayMs: Long = 0L,
    val createdAtMs: Long = 0L,
)

@Immutable
data class SpokenDiffResult(
    val changedUnits: List<SpokenUnit>,
    val newConflicts: List<SpokenUnit>,
)

/**
 * Computes semantic board diffs from `:engine`'s [SpokenBoard] snapshots.
 *
 * Uses 1-based [GridKey] for grid cells and [RectKey] for non-grid units (`Loopy` edges,
 * `Tents` outer clues), strips `, cursor` before diffing, and uses `SPOKEN_WRONG in text`
 * (never `endsWith`) so `Mines` and `Net` conflicts are always detected accurately.
 */
object SpokenBoardDiff {

    private sealed interface UnitKey {
        data class GridKey(val row: Int, val col: Int) : UnitKey
        data class RectKey(val l: Int, val t: Int, val w: Int, val h: Int) : UnitKey
    }

    private fun SpokenUnit.stableKey(): UnitKey =
        if (row > 0 && column > 0) UnitKey.GridKey(row, column)
        else UnitKey.RectKey(left, top, width, height)

    private fun normalize(text: String): String = text.replace(", cursor", "")

    fun diff(previous: SpokenBoard?, next: SpokenBoard?): SpokenDiffResult {
        if (previous == null || next == null) return SpokenDiffResult(emptyList(), emptyList())
        if (previous.units.size <= 1 || next.units.size <= 1) {
            return SpokenDiffResult(emptyList(), emptyList())
        }
        if (next.units.size > BOARD_UNIT_CAP) return SpokenDiffResult(emptyList(), emptyList())

        val prevByKey = HashMap<UnitKey, String>(previous.units.size)
        for (u in previous.units) {
            prevByKey[u.stableKey()] = normalize(u.text)
        }

        val changed = ArrayList<SpokenUnit>()
        val conflicts = ArrayList<SpokenUnit>()
        for (u in next.units) {
            val prevText = prevByKey[u.stableKey()] ?: continue
            val nextText = normalize(u.text)
            if (prevText != nextText) {
                changed += u
                if (SPOKEN_WRONG !in prevText && SPOKEN_WRONG in nextText) {
                    conflicts += u
                }
            }
        }
        return SpokenDiffResult(changed, conflicts)
    }

    fun buildWinWaveEffects(board: SpokenBoard?, nowMs: Long): List<UnitVisualEffect> {
        val units = board?.units ?: return emptyList()
        if (units.isEmpty() || units.size > BOARD_UNIT_CAP) return emptyList()
        val maxDiag = units.maxOfOrNull { it.row + it.column }.coerceAtLeast(1)
        return units.map { u ->
            val diag = (u.row + u.column).coerceAtLeast(0)
            val delay = (diag.toFloat() / maxDiag.toFloat() * 480f).toLong()
            UnitVisualEffect(
                left = u.left,
                top = u.top,
                width = u.width,
                height = u.height,
                kind = UnitEffectKind.WIN_WAVE,
                startDelayMs = delay,
                createdAtMs = nowMs,
            )
        }
    }

    private fun Int?.coerceAtLeast(min: Int): Int = if (this == null || this < min) min else this
}
