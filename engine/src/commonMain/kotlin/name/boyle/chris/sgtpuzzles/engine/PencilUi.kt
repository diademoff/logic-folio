package name.boyle.chris.sgtpuzzles.engine

/** Selection shared by boards where a key writes either a value or a candidate. */
sealed class PencilUi : Game.Ui {
    var hx = 0
    var hy = 0
    var hshow = false
    var hpencil = false
    var hcursor = false
    var pencilKeepHighlight = true

    protected abstract fun isEmpty(state: Game.State): Boolean

    val selectedPencil: Boolean? get() = if (hshow) hpencil else null

    fun clearSelection() {
        hshow = false
        hpencil = false
        hcursor = false
    }

    /** Apply a pointer action after the game has resolved its own hit area. */
    internal fun selectCell(state: Game.State, x: Int, y: Int, button: Int, editable: Boolean = true): MoveResult {
        val same = hshow && hx == x && hy == y
        val pencil = button == Buttons.RIGHT_BUTTON
        val toggle = same && isEmpty(state)
        if (!editable || (same && !toggle && !hpencil && pencil)) {
            clearSelection()
            return MoveResult.UiUpdate
        }
        hx = x
        hy = y
        hshow = true
        hcursor = false
        // A second tap toggles the tool on an empty cell. On a filled cell the
        // pencil keeps the target but cannot change the value until ink is selected.
        hpencil = if (toggle) !hpencil else pencil
        return MoveResult.UiUpdate
    }

    /** Change the selected tool without a synthetic click or a history entry. */
    fun selectPencil(enabled: Boolean): Boolean {
        if (!hshow || hpencil == enabled) return false
        hpencil = enabled
        return true
    }

    /** The named actions use the same pointer buttons, independent of the mode switch. */
    internal fun cellActions(x: Int, y: Int, empty: Boolean): List<SpokenAction> {
        val selected = hshow && hx == x && hy == y
        return when {
            !selected -> if (empty) SELECT_OR_MARK else SELECT
            hpencil -> INK
            empty -> PENCIL
            else -> UNSELECT
        }
    }

    private companion object {
        val SELECT = listOf(SpokenAction("Select", Buttons.LEFT_BUTTON))
        val SELECT_OR_MARK = SELECT + SpokenAction("Mark", Buttons.RIGHT_BUTTON)
        val INK = listOf(SpokenAction("Ink", Buttons.LEFT_BUTTON))
        val PENCIL = listOf(SpokenAction("Pencil", Buttons.LEFT_BUTTON))
        val UNSELECT = listOf(SpokenAction("Unselect", Buttons.RIGHT_BUTTON))
    }

    /** Arrow navigation keeps the chosen tool, including across given cells. */
    fun moveWithPencil(enabled: Boolean) {
        if (hshow && hcursor) hpencil = enabled
    }
}

/** Keep the error visible even when the digit and the ink have similar brightness. */
internal fun DrawSink.underlineConflict(left: Int, y: Int, tile: Int, colour: Int) {
    val width = (tile / 3).coerceAtLeast(1)
    rect(left + (tile - width) / 2, y, width, (tile / 24).coerceAtLeast(1), colour)
}
