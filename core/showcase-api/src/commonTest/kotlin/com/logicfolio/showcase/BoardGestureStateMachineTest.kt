package com.logicfolio.showcase

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BoardGestureStateMachineTest {

    @Test
    fun `resize leaves every pressed finger in the pinch until the last release`() {
        for (drag in listOf(false, true)) {
            val m = BoardGestureStateMachine(touchSlopPx = 8f)
            val timer = m.onEvent(GestureEvent.Down(0, 10f, 10f)).single() as GestureEffect.StartLongPressTimer
            if (drag) m.onEvent(GestureEvent.Move(0, 40f, 10f))
            val cancel = if (drag) GestureEffect.CancelStroke else GestureEffect.CancelLongPressTimer
            assertEquals(cancel, m.onResize())
            assertTrue(m.onEvent(GestureEvent.TimerElapsed(0, timer.token)).isEmpty())
            assertTrue(m.onEvent(GestureEvent.Down(1, 50f, 10f)).isEmpty())
            assertEquals(GestureState.PinchPanning(setOf(0L, 1L)), m.state)
            assertEquals(null, m.onResize())
            assertTrue(m.onEvent(GestureEvent.Up(1)).isEmpty())
            assertEquals(GestureState.LockedUntilAllUp(setOf(0L)), m.state)
            assertTrue(m.onEvent(GestureEvent.Up(0)).isEmpty())
            assertEquals(GestureState.Idle, m.state)
        }
    }

    @Test
    fun `a pending finger on an old position can still join a pinch`() {
        val m = BoardGestureStateMachine(touchSlopPx = 10f)
        val timer = m.onEvent(GestureEvent.Down(0, 10f, 10f)).single() as GestureEffect.StartLongPressTimer
        assertTrue(m.updateBoard(revision = 1, terminal = false))
        assertTrue(m.onEvent(GestureEvent.TimerElapsed(0, timer.token)).isEmpty())
        assertTrue(m.onEvent(GestureEvent.Move(0, 40f, 10f)).isEmpty())
        assertTrue(m.onEvent(GestureEvent.Down(1, 50f, 10f)).isEmpty())
        assertEquals(GestureState.PinchPanning(setOf(0L, 1L)), m.state)
        assertFalse(m.updateBoard(revision = 2, terminal = true))
        assertTrue(m.onEvent(GestureEvent.Up(1)).isEmpty())
        assertTrue(m.onEvent(GestureEvent.Up(0)).isEmpty())
        assertEquals(GestureState.Idle, m.state)
    }

    @Test
    fun `a stroke survives its own board updates`() {
        val m = BoardGestureStateMachine(touchSlopPx = 10f)
        m.updateBoard(revision = 1, terminal = false)
        m.onEvent(GestureEvent.Down(0, 10f, 10f))
        assertFalse(m.updateBoard(revision = 1, terminal = false))
        assertTrue(m.onEvent(GestureEvent.Move(0, 40f, 10f)).any { it is GestureEffect.BeginStroke })
        assertFalse(m.updateBoard(revision = 2, terminal = false))
        assertEquals(listOf(GestureEffect.CommitStroke(40f, 10f)), m.onEvent(GestureEvent.Up(0)))
    }

    @Test
    fun `normal drag commits stroke and never fires tap or long-press`() {
        val m = BoardGestureStateMachine(touchSlopPx = 10f)
        val e1 = m.onEvent(GestureEvent.Down(0L, 10f, 10f))
        val timer = e1.filterIsInstance<GestureEffect.StartLongPressTimer>().single()
        val e2 = m.onEvent(GestureEvent.Move(0L, 30f, 10f))
        assertTrue(e2.any { it is GestureEffect.CancelLongPressTimer })
        assertTrue(e2.any { it is GestureEffect.BeginStroke })
        // Stale timer firing after drag started must be ignored
        assertTrue(m.onEvent(GestureEvent.TimerElapsed(0L, timer.token)).isEmpty())
        val e3 = m.onEvent(GestureEvent.Up(0L))
        assertTrue(e3.any { it is GestureEffect.CommitStroke })
        assertTrue(e3.none { it is GestureEffect.PrimaryTap })
        assertEquals(GestureState.Idle, m.state)
    }

    @Test
    fun `pointer id 0 reuse never fires stale timer from previous gesture`() {
        val m = BoardGestureStateMachine(touchSlopPx = 10f)
        val firstToken = m.onEvent(GestureEvent.Down(0L, 10f, 10f))
            .filterIsInstance<GestureEffect.StartLongPressTimer>().single().token
        m.onEvent(GestureEvent.Up(0L))
        m.onEvent(GestureEvent.Down(0L, 50f, 50f))
        // Delayed timer from gesture #1 arrives during gesture #2 (same pointer ID 0)
        val stale = m.onEvent(GestureEvent.TimerElapsed(0L, firstToken))
        assertTrue(stale.isEmpty())
        assertTrue(m.state is GestureState.SingleFingerPending)
    }

    @Test
    fun `re-pinch from LockedUntilAllUp works without committing any moves`() {
        val m = BoardGestureStateMachine(touchSlopPx = 10f)
        m.onEvent(GestureEvent.Down(0L, 10f, 10f))
        m.onEvent(GestureEvent.Move(0L, 30f, 10f)) // enters DragPainting
        val cancelEffects = m.onEvent(GestureEvent.Down(1L, 80f, 80f))
        assertTrue(cancelEffects.any { it is GestureEffect.CancelStroke })
        assertTrue(m.state is GestureState.PinchPanning)
        m.onEvent(GestureEvent.Up(1L))
        assertTrue(m.state is GestureState.LockedUntilAllUp)
        // Re-pinch with pointer 2
        m.onEvent(GestureEvent.Down(2L, 90f, 90f))
        assertTrue(m.state is GestureState.PinchPanning)
        m.onEvent(GestureEvent.Up(0L))
        m.onEvent(GestureEvent.Up(2L))
        assertEquals(GestureState.Idle, m.state)
    }

    @Test
    fun `500-run fuzz enforces zero commits after two fingers overlap and always returns to Idle`() {
        val rng = Random(0xC0FFEE)
        repeat(500) {
            val m = BoardGestureStateMachine(touchSlopPx = 12f)
            val active = mutableSetOf<Long>()
            var twoFingersSeen = false
            var latestToken = 0L

            repeat(30) {
                val id = rng.nextInt(0, 3).toLong()
                val event = when (rng.nextInt(5)) {
                    0 -> if (active.add(id)) GestureEvent.Down(id, rng.nextFloat() * 200f, rng.nextFloat() * 200f)
                    else GestureEvent.Move(id, rng.nextFloat() * 200f, rng.nextFloat() * 200f)
                    1 -> GestureEvent.Move(id, rng.nextFloat() * 200f, rng.nextFloat() * 200f)
                    2 -> {
                        active.remove(id)
                        GestureEvent.Up(id)
                    }
                    3 -> GestureEvent.TimerElapsed(id, if (rng.nextBoolean()) latestToken else latestToken - 1)
                    else -> {
                        active.clear()
                        GestureEvent.Cancel
                    }
                }
                if (active.size >= 2) twoFingersSeen = true
                val effects = m.onEvent(event)
                effects.filterIsInstance<GestureEffect.StartLongPressTimer>().firstOrNull()?.let {
                    latestToken = it.token
                }
                if (twoFingersSeen) {
                    assertTrue(
                        effects.none {
                            it is GestureEffect.PrimaryTap ||
                                it is GestureEffect.SecondaryLongPress ||
                                it is GestureEffect.CommitStroke
                        },
                        "Committed move after 2 fingers overlapped: $effects",
                    )
                }
                if (m.state == GestureState.Idle) {
                    twoFingersSeen = false
                    active.clear()
                }
            }
            // Lift all remaining pointers
            for (id in active.toList()) m.onEvent(GestureEvent.Up(id))
            assertEquals(GestureState.Idle, m.state)
        }
    }
}
