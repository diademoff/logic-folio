package com.logicfolio.app.board

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.CustomAccessibilityAction
import com.logicfolio.app.R
import name.boyle.chris.sgtpuzzles.engine.ArrowMode
import name.boyle.chris.sgtpuzzles.engine.BoardColour
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.KeyRequest
import name.boyle.chris.sgtpuzzles.engine.SPOKEN_WRONG
import name.boyle.chris.sgtpuzzles.engine.SpokenBoard
import name.boyle.chris.sgtpuzzles.engine.SpokenUnit

internal fun SpokenUnit.spokenLabel(resources: Resources): String =
    if (row > 0 && column > 0) resources.getString(R.string.board_cell, row, column, text) else text

/** Button codes vary by game. Use the command the engine offers in the current state. */
@StringRes
internal fun boardActionLabelResource(label: String, backendName: String? = null): Int? = when (label) {
    "Anticlockwise" -> R.string.board_counterclockwise
    "Clockwise" -> R.string.board_clockwise
    "Lock" -> R.string.board_lock
    "Unlock" -> R.string.board_unlock
    "Flip" -> R.string.action_flip
    "Rotate" -> R.string.board_rotate
    "Turn left" -> R.string.board_turn_left
    "Turn right" -> R.string.board_turn_right
    "Clear" -> if (backendName == "mines") R.string.board_clear_neighbors else R.string.action_clear
    "Select" -> R.string.board_select
    "Unselect" -> R.string.board_unselect
    "Mark" -> R.string.board_mark
    "Unmark", "Clear mark" -> R.string.board_unmark
    "Uncover" -> R.string.board_uncover
    "Reveal" -> R.string.action_reveal
    "Ball" -> R.string.action_ball
    "Fire" -> R.string.board_fire
    "Hold" -> R.string.board_hold
    "Unhold" -> R.string.board_unhold
    "Submit" -> R.string.board_submit
    "Remove" -> R.string.board_remove
    "Restore" -> R.string.board_restore
    "Circle" -> R.string.board_circle
    "Line" -> R.string.action_line
    "Cross" -> R.string.action_cross
    "Track" -> R.string.action_track
    "No track" -> R.string.board_no_track
    "Light" -> R.string.action_light
    "No light" -> R.string.board_no_light
    "Tent" -> R.string.action_tent
    "Green" -> R.string.action_grass
    "Fill" -> R.string.board_fill
    "White" -> R.string.action_white
    "Black" -> R.string.action_black
    "Grey" -> R.string.board_gray
    "Empty" -> R.string.board_empty
    "Ink" -> R.string.board_ink
    "Pencil" -> R.string.action_pencil
    "Done" -> R.string.board_done
    "Not done" -> R.string.board_not_done
    "Plus" -> R.string.board_plus
    "Minus" -> R.string.board_minus
    "Neutral" -> R.string.board_neutral
    "Not neutral" -> R.string.board_not_neutral
    "Slide" -> R.string.action_slide
    "Slide left" -> R.string.board_slide_left
    "Slide right" -> R.string.board_slide_right
    "Slide up" -> R.string.board_slide_up
    "Slide down" -> R.string.board_slide_down
    // Palisade targets an edge. Cube and Inertia move in a direction.
    "Left" -> R.string.board_edge_left
    "Right" -> R.string.board_edge_right
    "Top" -> R.string.board_edge_top
    "Bottom" -> R.string.board_edge_bottom
    "left" -> R.string.board_left
    "right" -> R.string.board_right
    "up" -> R.string.board_up
    "down" -> R.string.board_down
    "up and left" -> R.string.board_up_left
    "up and right" -> R.string.board_up_right
    "down and left" -> R.string.board_down_left
    "down and right" -> R.string.board_down_right
    else -> null
}

internal fun Resources.hintLabel(text: String, backendName: String): String {
    if (SPOKEN_WRONG in text) return getString(R.string.hint_conflict)
    when (backendName) {
        "filling", "solo", "towers", "keen", "unequal" -> return getString(R.string.hint_enter_digit, text)
    }
    val color = BoardColour.entries.firstOrNull { it.spokenName == text }
    if (color != null) return getStringArray(R.array.board_colors)[color.ordinal]
    val id = when (text) {
        "Drag" -> R.string.board_drag_drop
        "ghost" -> R.string.key_ghost
        "vampire" -> R.string.key_vampire
        "zombie" -> R.string.key_zombie
        "tent" -> R.string.action_tent
        "light" -> R.string.action_light
        "black" -> R.string.action_black
        "white" -> R.string.action_white
        "minus" -> R.string.board_minus
        "plus" -> R.string.board_plus
        "neutral" -> R.string.board_neutral
        "marked" -> if (backendName == "mines") R.string.action_flag else R.string.action_mark
        else -> boardActionLabelResource(text, backendName)
    }
    return id?.let { getString(it) } ?: text
}

internal fun Resources.boardActionLabel(label: String, backendName: String? = null): String =
    boardActionLabelResource(label, backendName)?.let { getString(it) } ?: label

/** Some boards expose only the cursor cell. Their keyboard remains available on the board node. */
internal fun cursorActions(
    resources: Resources,
    keys: KeyRequest?,
    onKey: ((Int) -> Unit)?,
    backendName: String,
    cursor: SpokenUnit?,
): List<CustomAccessibilityAction> {
    if (keys == null || onKey == null || keys.arrowMode == ArrowMode.NONE) return emptyList()
    return buildList {
        fun key(label: String, button: Int) {
            add(CustomAccessibilityAction(label) {
                onKey(button)
                true
            })
        }
        key(resources.getString(R.string.board_up), Buttons.CURSOR_UP)
        key(resources.getString(R.string.board_down), Buttons.CURSOR_DOWN)
        key(resources.getString(R.string.board_left), Buttons.CURSOR_LEFT)
        key(resources.getString(R.string.board_right), Buttons.CURSOR_RIGHT)
        when (keys.arrowMode) {
            ArrowMode.ARROWS_LEFT_RIGHT, ArrowMode.ARROWS_LEFT -> {
                key(resources.getString(R.string.board_select), Buttons.CURSOR_SELECT)
                if (keys.arrowMode == ArrowMode.ARROWS_LEFT_RIGHT) {
                    key(resources.getString(R.string.board_alternate), Buttons.CURSOR_SELECT2)
                }
            }
            ArrowMode.ARROWS_DIAGONALS -> {
                key(resources.getString(R.string.board_up_left), Buttons.MOD_NUM_KEYPAD or '7'.code)
                key(resources.getString(R.string.board_up_right), Buttons.MOD_NUM_KEYPAD or '9'.code)
                key(resources.getString(R.string.board_down_left), Buttons.MOD_NUM_KEYPAD or '1'.code)
                key(resources.getString(R.string.board_down_right), Buttons.MOD_NUM_KEYPAD or '3'.code)
            }
            ArrowMode.ARROWS_ONLY, ArrowMode.NONE -> Unit
        }
        // Net uses the same key for both lock states and ignores rotations on locked tiles.
        val unlock = if (backendName == "net") cursor?.actions?.find { it.label == "Unlock" } else null
        for (extra in keys.labels) {
            if (!extra.needsArrows || (unlock != null && extra.name != "Lock")) continue
            key(resources.boardActionLabel(unlock?.label ?: extra.name), extra.button)
        }
    }
}

/** An edge or a drag needs coordinates that a single engine button cannot describe. */
internal fun MutableList<CustomAccessibilityAction>.addSpatialActions(
    resources: Resources,
    backendName: String,
    board: SpokenBoard,
    unit: SpokenUnit,
    source: SpokenUnit?,
    selectSource: (SpokenUnit?) -> Unit,
    tap: (Float, Float, Boolean) -> Unit,
    begin: (Float, Float, Float, Float) -> Unit,
    commit: (Float, Float) -> Unit,
) {
    if (unit.row <= 0 || unit.column <= 0) return
    val x = unit.left + unit.width * 0.5f
    val y = unit.top + unit.height * 0.5f
    fun action(labelId: Int, dispatch: () -> Unit) {
        add(CustomAccessibilityAction(resources.getString(labelId)) {
            dispatch()
            true
        })
    }
    when (backendName) {
        "galaxies", "dominosa", "pearl", "tracks" -> {
            if (unit.column < board.columns) action(R.string.board_edge_right) { tap(x + unit.width * 0.5f, y, false) }
            if (unit.row < board.rows) action(R.string.board_edge_bottom) { tap(x, y + unit.height * 0.5f, false) }
            if (unit.column > 1) action(R.string.board_edge_left) { tap(unit.left.toFloat(), y, false) }
            if (unit.row > 1) action(R.string.board_edge_top) { tap(x, unit.top.toFloat(), false) }
        }
        "sixteen" -> {
            // The arrows sit one tile outside the perimeter.
            if (unit.column == board.columns) action(R.string.board_edge_right) { tap(x + unit.width, y, false) }
            if (unit.row == board.rows) action(R.string.board_edge_bottom) { tap(x, y + unit.height, false) }
            if (unit.column == 1) action(R.string.board_edge_left) { tap(x - unit.width, y, false) }
            if (unit.row == 1) action(R.string.board_edge_top) { tap(x, y - unit.height, false) }
        }
        "bridges", "pegs", "rect", "map", "signpost" -> {
            val available = when (backendName) {
                "bridges" -> unit.actions.isNotEmpty()
                "pegs" -> unit.text.substringBefore(',') == if (source == null) "peg" else "hole"
                else -> true
            }
            if (source == null) {
                if (available) action(R.string.board_drag_start) { selectSource(unit) }
            } else {
                if (available && source != unit) {
                    action(R.string.board_drag_drop) {
                        // Keep the engine untouched until both endpoints are known.
                        selectSource(null)
                        begin(source.left + source.width * 0.5f, source.top + source.height * 0.5f, x, y)
                        commit(x, y)
                    }
                }
                action(R.string.board_drag_cancel) { selectSource(null) }
            }
        }
    }
}
