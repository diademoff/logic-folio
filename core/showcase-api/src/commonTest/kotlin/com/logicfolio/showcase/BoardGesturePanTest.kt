package com.logicfolio.showcase

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BoardGesturePanTest {
    @Test
    fun singleFingerPanFollowsEveryMoveOnTapOnlyAndFinishedBoards() {
        for (mode in BoardInputMode.entries) {
            val machine = BoardGestureStateMachine(
                touchSlopPx = 8f,
                inputMode = mode,
                isTerminalState = mode != BoardInputMode.TAP_ONLY,
            )
            val timer = machine.onEvent(GestureEvent.Down(1, 50f, 50f)).single() as GestureEffect.StartLongPressTimer
            assertTrue(machine.onEvent(GestureEvent.Move(1, 54f, 50f)).isEmpty())
            assertEquals(
                listOf(GestureEffect.CancelLongPressTimer, GestureEffect.PanDelta(10f, 1f)),
                machine.onEvent(GestureEvent.Move(1, 60f, 51f)),
            )
            assertTrue(machine.onEvent(GestureEvent.TimerElapsed(1, timer.token)).isEmpty())
            assertTrue(machine.onEvent(GestureEvent.Move(2, 400f, 50f)).isEmpty())
            assertEquals(
                listOf<GestureEffect>(GestureEffect.PanDelta(190f, -21f)),
                machine.onEvent(GestureEvent.Move(1, 250f, 30f)),
            )
            assertTrue(machine.onEvent(GestureEvent.Up(1)).isEmpty())
            assertEquals(GestureState.Idle, machine.state)
        }
    }

    @Test
    fun pinchAndCancelForgetThePanAnchor() {
        val machine = BoardGestureStateMachine(8f, BoardInputMode.TAP_ONLY)
        machine.onEvent(GestureEvent.Down(0, 0f, 0f))
        machine.onEvent(GestureEvent.Move(0, 15f, 10f))
        machine.onEvent(GestureEvent.Down(1, 40f, 15f))
        assertTrue(machine.state is GestureState.PinchPanning)
        assertTrue(machine.onEvent(GestureEvent.Move(0, 16f, 10f)).isEmpty())
        machine.onEvent(GestureEvent.Up(1))
        assertTrue(machine.onEvent(GestureEvent.Move(0, 17f, 10f)).isEmpty())
        machine.onEvent(GestureEvent.Up(0))
        assertEquals(GestureState.Idle, machine.state)

        machine.onEvent(GestureEvent.Down(0, 10f, 10f))
        machine.onEvent(GestureEvent.Move(0, 22f, 10f))
        assertTrue(machine.onEvent(GestureEvent.Cancel).isEmpty())
        assertEquals(GestureState.Idle, machine.state)
        machine.onEvent(GestureEvent.Down(0, 80f, 70f))
        assertEquals(
            listOf(GestureEffect.CancelLongPressTimer, GestureEffect.PrimaryTap(80f, 70f)),
            machine.onEvent(GestureEvent.Up(0)),
        )
    }
}
