package com.logicfolio.showcase

import kotlin.math.hypot

/**
 * Pure-Kotlin 6-state gesture disambiguation machine for interactive puzzle boards.
 *
 * Decoupled from Compose `PointerInputChange` so 500+ randomized fuzz sequences execute
 * in milliseconds on plain JVM. Uses a monotonic [gestureToken] so Android `PointerId(0)`
 * reuse across gestures can never trigger a stale long-press timer.
 */
sealed interface GestureState {
    data object Idle : GestureState
    data class SingleFingerPending(val id: Long, val token: Long, val downX: Float, val downY: Float) : GestureState
    data class LongPressFired(val id: Long) : GestureState
    data class DragPainting(val id: Long, val lastX: Float, val lastY: Float) : GestureState
    data class PinchPanning(val activeIds: Set<Long>) : GestureState
    data class LockedUntilAllUp(
        val activeIds: Set<Long>,
        // A finger left over from a pinch stays locked without a pan anchor.
        val panAnchor: GestureEvent.Move? = null,
    ) : GestureState
}

sealed interface GestureEvent {
    data class Down(val id: Long, val x: Float, val y: Float) : GestureEvent
    data class Move(val id: Long, val x: Float, val y: Float) : GestureEvent
    data class Up(val id: Long) : GestureEvent
    data class TimerElapsed(val id: Long, val token: Long) : GestureEvent
    data object Cancel : GestureEvent
}

sealed interface GestureEffect {
    data class StartLongPressTimer(val id: Long, val token: Long) : GestureEffect
    data object CancelLongPressTimer : GestureEffect
    data class PrimaryTap(val x: Float, val y: Float) : GestureEffect
    data class SecondaryLongPress(val x: Float, val y: Float) : GestureEffect
    data class BeginStroke(val downX: Float, val downY: Float, val moveX: Float, val moveY: Float) : GestureEffect
    data class DragStep(val fromX: Float, val fromY: Float, val toX: Float, val toY: Float) : GestureEffect
    data class CommitStroke(val x: Float, val y: Float) : GestureEffect
    data object CancelStroke : GestureEffect
    data class PanDelta(val dx: Float, val dy: Float) : GestureEffect
}

class BoardGestureStateMachine(
    private val touchSlopPx: Float,
    private val inputMode: BoardInputMode = BoardInputMode.MULTI_CELL_PAINT,
    var isTerminalState: Boolean = false,
) {
    var state: GestureState = GestureState.Idle
        private set

    private var tokenCounter: Long = 0L
    private var boardRevision = 0

    /** Returns true when the caller must cancel the pending press and its timer. */
    fun updateBoard(revision: Int, terminal: Boolean): Boolean {
        if (revision == boardRevision && terminal == isTerminalState) return false
        boardRevision = revision
        isTerminalState = terminal
        // A stroke updates its own board. Only a pending finger still targets the old position.
        val pending = state as? GestureState.SingleFingerPending ?: return false
        state = GestureState.LockedUntilAllUp(setOf(pending.id))
        return true
    }

    /** Resizing changes the hit areas but leaves the fingers on the screen. */
    fun onResize(): GestureEffect? = when (val current = state) {
        is GestureState.SingleFingerPending -> {
            state = GestureState.LockedUntilAllUp(setOf(current.id))
            GestureEffect.CancelLongPressTimer
        }
        is GestureState.DragPainting -> {
            state = GestureState.LockedUntilAllUp(setOf(current.id))
            GestureEffect.CancelStroke
        }
        is GestureState.LockedUntilAllUp -> {
            state = current.copy(panAnchor = null)
            null
        }
        else -> null
    }

    fun onEvent(event: GestureEvent): List<GestureEffect> {
        if (event is GestureEvent.Cancel) {
            return handleCancel()
        }
        return when (val cur = state) {
            GestureState.Idle -> handleIdle(event)
            is GestureState.SingleFingerPending -> handlePending(cur, event)
            is GestureState.LongPressFired -> handleLongPressFired(cur, event)
            is GestureState.DragPainting -> handleDragPainting(cur, event)
            is GestureState.PinchPanning -> handlePinchPanning(cur, event)
            is GestureState.LockedUntilAllUp -> handleLocked(cur, event)
        }
    }

    private fun handleCancel(): List<GestureEffect> {
        val effects = mutableListOf<GestureEffect>()
        when (state) {
            is GestureState.SingleFingerPending -> effects += GestureEffect.CancelLongPressTimer
            is GestureState.DragPainting -> effects += GestureEffect.CancelStroke
            else -> Unit
        }
        state = GestureState.Idle
        return effects
    }

    private fun handleIdle(event: GestureEvent): List<GestureEffect> {
        if (event !is GestureEvent.Down) return emptyList()
        val token = ++tokenCounter
        state = GestureState.SingleFingerPending(event.id, token, event.x, event.y)
        return listOf(GestureEffect.StartLongPressTimer(event.id, token))
    }

    private fun handlePending(
        cur: GestureState.SingleFingerPending,
        event: GestureEvent,
    ): List<GestureEffect> = when (event) {
        is GestureEvent.Down -> {
            if (event.id == cur.id) emptyList() else {
                state = GestureState.PinchPanning(setOf(cur.id, event.id))
                listOf(GestureEffect.CancelLongPressTimer)
            }
        }
        is GestureEvent.Move -> {
            if (event.id != cur.id) emptyList()
            else if (hypot(event.x - cur.downX, event.y - cur.downY) <= touchSlopPx) emptyList()
            else if (isTerminalState || inputMode == BoardInputMode.TAP_ONLY) {
                state = GestureState.LockedUntilAllUp(setOf(cur.id), panAnchor = event)
                listOf(
                    GestureEffect.CancelLongPressTimer,
                    GestureEffect.PanDelta(event.x - cur.downX, event.y - cur.downY),
                )
            } else {
                state = GestureState.DragPainting(cur.id, event.x, event.y)
                listOf(
                    GestureEffect.CancelLongPressTimer,
                    GestureEffect.BeginStroke(cur.downX, cur.downY, event.x, event.y),
                )
            }
        }
        is GestureEvent.TimerElapsed -> {
            if (event.id != cur.id || event.token != cur.token) emptyList() else {
                state = GestureState.LongPressFired(cur.id)
                if (isTerminalState) emptyList()
                else listOf(GestureEffect.SecondaryLongPress(cur.downX, cur.downY))
            }
        }
        is GestureEvent.Up -> {
            if (event.id != cur.id) emptyList() else {
                state = GestureState.Idle
                if (isTerminalState) listOf(GestureEffect.CancelLongPressTimer)
                else listOf(
                    GestureEffect.CancelLongPressTimer,
                    GestureEffect.PrimaryTap(cur.downX, cur.downY),
                )
            }
        }
        GestureEvent.Cancel -> handleCancel()
    }

    private fun handleLongPressFired(
        cur: GestureState.LongPressFired,
        event: GestureEvent,
    ): List<GestureEffect> = when (event) {
        is GestureEvent.Down -> {
            if (event.id != cur.id) {
                state = GestureState.PinchPanning(setOf(cur.id, event.id))
            }
            emptyList()
        }
        is GestureEvent.Up -> {
            if (event.id == cur.id) state = GestureState.Idle
            emptyList()
        }
        else -> emptyList()
    }

    private fun handleDragPainting(
        cur: GestureState.DragPainting,
        event: GestureEvent,
    ): List<GestureEffect> = when (event) {
        is GestureEvent.Down -> {
            if (event.id == cur.id) emptyList() else {
                state = GestureState.PinchPanning(setOf(cur.id, event.id))
                listOf(GestureEffect.CancelStroke)
            }
        }
        is GestureEvent.Move -> {
            if (event.id != cur.id) emptyList() else {
                state = GestureState.DragPainting(cur.id, event.x, event.y)
                listOf(GestureEffect.DragStep(cur.lastX, cur.lastY, event.x, event.y))
            }
        }
        is GestureEvent.Up -> {
            if (event.id != cur.id) emptyList() else {
                state = GestureState.Idle
                listOf(GestureEffect.CommitStroke(cur.lastX, cur.lastY))
            }
        }
        else -> emptyList()
    }

    private fun handlePinchPanning(
        cur: GestureState.PinchPanning,
        event: GestureEvent,
    ): List<GestureEffect> = when (event) {
        is GestureEvent.Down -> {
            state = GestureState.PinchPanning(cur.activeIds + event.id)
            emptyList()
        }
        is GestureEvent.Up -> {
            val remaining = cur.activeIds - event.id
            state = when {
                remaining.size >= 2 -> GestureState.PinchPanning(remaining)
                remaining.size == 1 -> GestureState.LockedUntilAllUp(remaining)
                else -> GestureState.Idle
            }
            emptyList()
        }
        else -> emptyList()
    }

    private fun handleLocked(
        cur: GestureState.LockedUntilAllUp,
        event: GestureEvent,
    ): List<GestureEffect> = when (event) {
        is GestureEvent.Down -> {
            if (event.id !in cur.activeIds) state = GestureState.PinchPanning(cur.activeIds + event.id)
            emptyList()
        }
        is GestureEvent.Move -> {
            val anchor = cur.panAnchor
            if (anchor == null || event.id != anchor.id) emptyList() else {
                state = cur.copy(panAnchor = event)
                listOf(GestureEffect.PanDelta(event.x - anchor.x, event.y - anchor.y))
            }
        }
        is GestureEvent.Up -> {
            val remaining = cur.activeIds - event.id
            state = if (remaining.isEmpty()) GestureState.Idle else cur.copy(activeIds = remaining)
            emptyList()
        }
        else -> emptyList()
    }
}
