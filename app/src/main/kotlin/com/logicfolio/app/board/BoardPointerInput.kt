package com.logicfolio.app.board

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.util.VelocityTracker
import com.logicfolio.showcase.BoardGestureStateMachine
import com.logicfolio.showcase.GestureEvent
import com.logicfolio.showcase.GestureState
import kotlin.math.hypot

/** Translate pointer changes before notifying the board about a tap or committed stroke. */
internal suspend fun PointerInputScope.handleBoardPointers(
    machine: BoardGestureStateMachine,
    camera: BoardCameraState,
    isBitmap: Boolean = false,
    onDown: (position: Offset, mouse: Boolean, secondary: Boolean) -> Unit,
    send: (GestureEvent) -> Unit,
    onPinchEnd: () -> Unit,
    onPanFling: (vx: Float, vy: Float) -> Unit = { _, _ -> },
    onScrollZoomEnd: () -> Unit = {},
) {
    var previousCentroid = Offset.Zero
    var previousSpan = 0f
    var firstId = 0L
    var secondId = 0L
    var secondary = false
    var blocked = false
    var interruptedReturn = false
    val panVelocity = VelocityTracker()
    var trackingPan = false

    fun finishPinch(allReleased: Boolean = true) {
        if (previousSpan == 0f && !(interruptedReturn && allReleased)) return
        previousSpan = 0f
        interruptedReturn = false
        onPinchEnd()
    }

    try {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                val changes = event.changes
                val primaryDown = event.buttons.isPrimaryPressed
                val secondaryDown = event.buttons.isSecondaryPressed
                val mouseDown = changes.any { it.pressed && it.type == PointerType.Mouse }
                val singleMouseButton = primaryDown xor secondaryDown
                // Compose reports ACTION_CANCEL as consumed releases. An interrupted
                // mouse chord must also stay inert until every button is up.
                if (blocked || changes.any { it.isConsumed && (it.pressed || it.previousPressed) } ||
                    (mouseDown && !singleMouseButton)
                ) {
                    if (!blocked) send(GestureEvent.Cancel)
                    blocked = changes.any { it.pressed }
                    trackingPan = false
                    panVelocity.resetTracking()
                    finishPinch()
                    continue
                }
                if (event.type == PointerEventType.Scroll) {
                    val change = changes.firstOrNull() ?: continue
                    if (machine.state == GestureState.Idle && change.scrollDelta.y != 0f) {
                        camera.zoomAt(change.position, if (change.scrollDelta.y < 0f) 1.15f else 1f / 1.15f, isBitmap)
                        onScrollZoomEnd()
                        change.consume()
                    }
                    continue
                }

                // Register all new fingers first. A move in the same frame as the
                // second down must never start painting or finish a previous tap.
                for (ch in changes) {
                    if (ch.pressed && !ch.previousPressed) {
                        // Keep the visible cell under the pointer until the gesture is dispatched.
                        if (camera.stopSettling()) interruptedReturn = true
                        if (machine.state == GestureState.Idle) {
                            secondary = secondaryDown
                            onDown(ch.position, ch.type == PointerType.Mouse || secondary, secondary)
                            panVelocity.resetTracking()
                            trackingPan = false
                        }
                        send(GestureEvent.Down(ch.id.value, ch.position.x, ch.position.y))
                    }
                }

                for (ch in changes) {
                    if (ch.previousPressed && ch.position != ch.previousPosition) {
                        val pending = machine.state as? GestureState.SingleFingerPending
                        if (secondary && pending != null &&
                            hypot(ch.position.x - pending.downX, ch.position.y - pending.downY) > viewConfiguration.touchSlop
                        ) {
                            // A right drag cannot be represented by the primary stroke callbacks.
                            send(GestureEvent.Cancel)
                            blocked = ch.pressed
                        } else {
                            send(GestureEvent.Move(ch.id.value, ch.position.x, ch.position.y))
                            val locked = machine.state as? GestureState.LockedUntilAllUp
                            if (locked?.panAnchor != null) {
                                trackingPan = true
                                camera.isInteracting = true
                                panVelocity.addPosition(ch.uptimeMillis, ch.position)
                            }
                        }
                    }
                    if (!ch.pressed && ch.previousPressed) {
                        val wasPanning = trackingPan &&
                            (machine.state as? GestureState.LockedUntilAllUp)?.panAnchor != null
                        send(GestureEvent.Up(ch.id.value))
                        if (wasPanning) {
                            trackingPan = false
                            camera.isInteracting = false
                            val v = panVelocity.calculateVelocity()
                            panVelocity.resetTracking()
                            onPanFling(v.x, v.y)
                        }
                    }
                    if (ch.pressed || ch.previousPressed) ch.consume()
                }

                val first = changes.firstOrNull { it.pressed }
                val second = changes.firstOrNull { it.pressed && it !== first }
                if (first == null || second == null) {
                    if (first == null) camera.isInteracting = false
                    finishPinch(allReleased = first == null)
                    continue
                }
                camera.isInteracting = true
                trackingPan = false
                panVelocity.resetTracking()
                val centroid = (first.position + second.position) * 0.5f
                val span = (first.position - second.position).getDistance().coerceAtLeast(1f)
                if (previousSpan > 0f && first.id.value == firstId && second.id.value == secondId) {
                    camera.pinch(previousCentroid, centroid, span / previousSpan, isBitmap)
                }
                firstId = first.id.value
                secondId = second.id.value
                previousCentroid = centroid
                previousSpan = span
            }
        }
    } finally {
        // A modifier can disappear or restart without another pointer event.
        camera.isInteracting = false
        send(GestureEvent.Cancel)
        finishPinch()
    }
}
