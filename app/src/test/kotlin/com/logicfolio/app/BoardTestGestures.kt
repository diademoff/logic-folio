package com.logicfolio.app

import androidx.compose.ui.geometry.Offset
import com.logicfolio.showcase.BoardGestureStateMachine
import com.logicfolio.showcase.BoardInputMode
import com.logicfolio.showcase.ExpectedTutorialAction
import com.logicfolio.showcase.GestureEffect
import com.logicfolio.showcase.GestureEvent
import com.logicfolio.showcase.UnitSelector
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.SpokenBoard

/** Drive the same pointer state machine in lessons and ordinary sessions. */
internal fun ExpectedTutorialAction.effectsFor(
    mode: BoardInputMode,
    board: SpokenBoard,
    hold: Boolean = button == Buttons.RIGHT_BUTTON,
): List<GestureEffect> {
    fun center(selector: UnitSelector): Offset {
        val unit = requireNotNull(selector.resolve(board)) { selector }
        return Offset((unit.left + unit.width / 2).toFloat(), (unit.top + unit.height / 2).toFloat())
    }
    val start = center(target)
    val end = dragTo?.let(::center)
    val down = if (clickEdgeMidpoint) (start + requireNotNull(end)) / 2f else start
    val machine = BoardGestureStateMachine(8f, mode)
    val timer = machine.onEvent(GestureEvent.Down(0L, down.x, down.y))
        .filterIsInstance<GestureEffect.StartLongPressTimer>().single()
    return buildList {
        if (end != null && !clickEdgeMidpoint) {
            for (i in 1..4) {
                val point = start + (end - start) * (i / 4f)
                addAll(machine.onEvent(GestureEvent.Move(0L, point.x, point.y)))
            }
        } else if (hold) {
            addAll(machine.onEvent(GestureEvent.TimerElapsed(0L, timer.token)))
        }
        addAll(machine.onEvent(GestureEvent.Up(0L)))
    }
}
