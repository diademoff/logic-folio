package com.logicfolio.app.board

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.LayoutDirection
import com.logicfolio.app.board.render.BoardTextPainter
import com.logicfolio.app.board.render.drawNativeBoard
import com.logicfolio.app.theme.BoardVisualThemes
import com.logicfolio.app.theme.LocalReducedMotion
import com.logicfolio.showcase.BoardGestureStateMachine
import com.logicfolio.showcase.BoardInputMode
import com.logicfolio.showcase.GestureCoach
import com.logicfolio.showcase.GestureEffect
import com.logicfolio.showcase.GestureEvent
import com.logicfolio.showcase.GestureState
import com.logicfolio.showcase.ResolvedBoardPalette
import com.logicfolio.showcase.ShowcaseRegistry
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import name.boyle.chris.sgtpuzzles.engine.BoardGeometry
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.Flood
import name.boyle.chris.sgtpuzzles.engine.GameBoardSnapshot
import name.boyle.chris.sgtpuzzles.engine.KeyRequest
import name.boyle.chris.sgtpuzzles.engine.SpokenBoard
import name.boyle.chris.sgtpuzzles.engine.SpokenUnit

/**
 * 120 FPS pure-vector Compose Canvas board with per-element spring physics, touch-down press
 * depth, pinch-to-zoom, rubber-band pan, touch ripples, long-press arc, tutorial gesture
 * coach, and TalkBack semantic overlay.
 */
@Composable
fun PuzzleBoardCanvas(
    snapshot: GameBoardSnapshot?,
    backingBitmap: ImageBitmap?,
    frameVersion: () -> Int,
    boardGeometry: BoardGeometry,
    palette: ResolvedBoardPalette,
    inputMode: BoardInputMode,
    isTerminalState: Boolean,
    spokenBoard: SpokenBoard?,
    unitEffects: List<UnitVisualEffect>,
    spotlightUnits: List<SpokenUnit>,
    hintHighlight: SpokenUnit?,
    camera: BoardCameraState,
    onTap: (Float, Float, Boolean) -> Unit,
    onBeginStroke: (Float, Float, Float, Float) -> Unit,
    onDragStep: (Float, Float, Float, Float) -> Unit,
    onCommitStroke: (Float, Float) -> Unit,
    onCancelStroke: () -> Unit,
    modifier: Modifier = Modifier,
    gestureCoach: GestureCoach? = null,
    onViewportChanged: (Int) -> Unit = {},
    backendName: String = "",
    keyRequest: KeyRequest? = null,
    onKeyInput: ((Int) -> Unit)? = null,
    spokenInputEnabled: Boolean = !isTerminalState,
    onSpokenAction: (Float, Float, Int) -> Unit = { x, y, button -> onTap(x, y, button == Buttons.RIGHT_BUTTON) },
    hintSource: SpokenUnit? = null,
) {
    val scope = rememberCoroutineScope()
    val viewConfig = LocalViewConfiguration.current
    val reducedMotion = LocalReducedMotion.current

    val snapshotState = rememberUpdatedState(snapshot)
    val bitmapState = rememberUpdatedState(backingBitmap)
    val versionState = rememberUpdatedState(frameVersion)
    val terminalState = rememberUpdatedState(isTerminalState)
    val paletteState = rememberUpdatedState(palette)
    val effectsState = rememberUpdatedState(unitEffects)
    val spotlightState = rememberUpdatedState(spotlightUnits)
    val hintState = rememberUpdatedState(hintHighlight)
    val hintSourceState = rememberUpdatedState(hintSource)
    val coachState = rememberUpdatedState(gestureCoach)
    val spokenState = rememberUpdatedState(spokenBoard)
    val geometryState = rememberUpdatedState(boardGeometry)
    val onTapState = rememberUpdatedState(onTap)
    val onButtonState = rememberUpdatedState(onSpokenAction)
    val onBeginState = rememberUpdatedState(onBeginStroke)
    val onDragState = rememberUpdatedState(onDragStep)
    val onCommitState = rememberUpdatedState(onCommitStroke)
    val onCancelState = rememberUpdatedState(onCancelStroke)
    val onViewportState = rememberUpdatedState(onViewportChanged)

    val animator = remember { NativeBoardAnimator() }
    val textPainter = remember { BoardTextPainter() }
    val visualTheme = BoardVisualThemes.of(palette.isDark)

    val hasSecondaryAction = remember(backendName) {
        ShowcaseRegistry.byBackend(backendName)?.hasSecondaryAction ?: true
    }
    val machine = remember(backendName, inputMode, viewConfig.touchSlop) {
        BoardGestureStateMachine(touchSlopPx = viewConfig.touchSlop, inputMode = inputMode)
    }

    var timerJob by remember(machine) { mutableStateOf<Job?>(null) }
    var ripples by remember { mutableStateOf<List<TouchRipple>>(emptyList()) }
    var longPressPos by remember { mutableStateOf<Offset?>(null) }
    var longPressStartMs by remember { mutableLongStateOf(0L) }
    var pressActive by remember { mutableStateOf(false) }
    var animClockMs by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }

    fun cancelPendingPress() {
        timerJob?.cancel()
        timerJob = null
        longPressPos = null
        animator.pressedGamePos = null
        pressActive = false
    }

    fun cancelStroke() {
        cancelPendingPress()
        animator.liveDragGamePos = null
        onCancelState.value()
    }

    fun syncBoard() {
        if (machine.updateBoard(versionState.value(), terminalState.value)) cancelPendingPress()
    }

    SideEffect { syncBoard() }

    LaunchedEffect(snapshot, reducedMotion, unitEffects, ripples, longPressPos, pressActive, hintHighlight, gestureCoach) {
        // A keyboard move can start a native animation without a touch ripple.
        animator.onSnapshotChanged(snapshot, reducedMotion, animator.lastTapGamePos)
        animClockMs = SystemClock.uptimeMillis()
        if (reducedMotion) return@LaunchedEffect

        val effectsEnd = if (snapshot == null) unitEffects.maxOfOrNull { it.endTimeMs } ?: 0L else 0L
        val continuousPulse = hintHighlight != null || gestureCoach != null
        while (isActive && (
            continuousPulse || pressActive || longPressPos != null || ripples.isNotEmpty() ||
                animator.hasActiveAnimations(animClockMs) || animClockMs < effectsEnd
            )
        ) {
            withFrameNanos {
                val now = SystemClock.uptimeMillis()
                animClockMs = now
                if (ripples.isNotEmpty() && ripples.all { now - it.createdAtMs > 360L }) {
                    ripples = emptyList()
                }
            }
        }
    }

    val scaleAnim = remember { Animatable(1f) }
    val offsetXAnim = remember { Animatable(0f) }
    val offsetYAnim = remember { Animatable(0f) }
    val tiltXAnim = remember { Animatable(0f) }
    val tiltYAnim = remember { Animatable(0f) }
    val shakeXAnim = remember { Animatable(0f) }

    LaunchedEffect(unitEffects) {
        if (!reducedMotion && unitEffects.any { it.kind == UnitEffectKind.CONFLICT }) {
            shakeXAnim.snapTo(10f)
            shakeXAnim.animateTo(0f, spring(dampingRatio = 0.25f, stiffness = 950f))
        }
    }

    LaunchedEffect(boardGeometry.width, boardGeometry.height) {
        if (camera.viewport.width > 0 && boardGeometry.width > 0) {
            camera.resize(camera.viewport, boardGeometry.width, boardGeometry.height)
            scaleAnim.snapTo(camera.scale)
            offsetXAnim.snapTo(camera.offsetX)
            offsetYAnim.snapTo(camera.offsetY)
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                rotationX = tiltXAnim.value
                rotationY = tiltYAnim.value
                translationX = shakeXAnim.value
                cameraDistance = 16f * density
            }
            .clipToBounds()
            .onSizeChanged { newSize ->
                // Centering can shift a cell even when the tile size is unchanged.
                if (camera.initialized && camera.viewport != newSize) {
                    when (machine.onResize()) {
                        GestureEffect.CancelStroke -> cancelStroke()
                        GestureEffect.CancelLongPressTimer -> cancelPendingPress()
                        else -> Unit
                    }
                }
                val minSide = minOf(newSize.width, newSize.height)
                if (minSide > 0) onViewportState.value(minSide)
                val geom = geometryState.value
                if (!camera.initialized || camera.viewport != newSize) {
                    camera.resize(newSize, geom.width, geom.height)
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        scaleAnim.snapTo(camera.scale)
                        offsetXAnim.snapTo(camera.offsetX)
                        offsetYAnim.snapTo(camera.offsetY)
                    }
                }
            }
            // Leaving a screen must also cancel a drag already past the touch slop.
            .pointerInput(machine, camera, reducedMotion, viewConfig.longPressTimeoutMillis, isTerminalState) {
                var lastDownPos = Offset.Zero
                var mouseClick = false
                var secondaryClick = false

                fun triggerBoardTilt(screenPos: Offset) {
                    if (reducedMotion || camera.viewport.width <= 0 || camera.viewport.height <= 0) return
                    val nx = ((screenPos.x / camera.viewport.width) - 0.5f) * 2f
                    val ny = ((screenPos.y / camera.viewport.height) - 0.5f) * 2f
                    scope.launch {
                        launch {
                            tiltYAnim.snapTo((nx * 2.4f).coerceIn(-2.8f, 2.8f))
                            tiltYAnim.animateTo(0f, spring(dampingRatio = 0.54f, stiffness = 360f))
                        }
                        launch {
                            tiltXAnim.snapTo((-ny * 2.4f).coerceIn(-2.8f, 2.8f))
                            tiltXAnim.animateTo(0f, spring(dampingRatio = 0.54f, stiffness = 360f))
                        }
                    }
                }

                fun spawnRipple(gamePos: Offset) {
                    if (reducedMotion) return
                    val now = SystemClock.uptimeMillis()
                    val r = (geometryState.value.tileSize * 0.62f).coerceIn(28f, 120f)
                    ripples = (ripples.filter { now - it.createdAtMs < 340L } + TouchRipple(gamePos.x, gamePos.y, now, r))
                        .takeLast(6)
                }

                fun send(event: GestureEvent) {
                    // A second tap can start before Compose draws the first move.
                    if (event is GestureEvent.Down || machine.state is GestureState.SingleFingerPending) syncBoard()
                    for (eff in machine.onEvent(event)) {
                        when (eff) {
                            is GestureEffect.StartLongPressTimer -> {
                                timerJob?.cancel()
                                if (secondaryClick && !hasSecondaryAction) continue
                                val gPos = camera.screenToGame(lastDownPos)
                                animator.pressedGamePos = gPos
                                pressActive = true
                                if (mouseClick) continue
                                // Even without a second action, a long hold must suppress the tap on release.
                                longPressPos = if (hasSecondaryAction) gPos else null
                                longPressStartMs = SystemClock.uptimeMillis()
                                timerJob = scope.launch {
                                    delay(viewConfig.longPressTimeoutMillis)
                                    longPressPos = null
                                    animator.pressedGamePos = null
                                    pressActive = false
                                    send(GestureEvent.TimerElapsed(eff.id, eff.token))
                                }
                            }
                            GestureEffect.CancelLongPressTimer -> cancelPendingPress()
                            is GestureEffect.PrimaryTap -> {
                                longPressPos = null
                                animator.pressedGamePos = null
                                pressActive = false
                                if (secondaryClick && !hasSecondaryAction) continue
                                val g = camera.screenToGame(Offset(eff.x, eff.y))
                                animator.lastTapGamePos = g
                                spawnRipple(g)
                                if (secondaryClick) onButtonState.value(g.x, g.y, Buttons.RIGHT_BUTTON)
                                else onTapState.value(g.x, g.y, false)
                            }
                            is GestureEffect.SecondaryLongPress -> {
                                longPressPos = null
                                animator.pressedGamePos = null
                                pressActive = false
                                if (!hasSecondaryAction) continue
                                val g = camera.screenToGame(Offset(eff.x, eff.y))
                                animator.lastTapGamePos = g
                                spawnRipple(g)
                                onTapState.value(g.x, g.y, true)
                            }
                            is GestureEffect.BeginStroke -> {
                                longPressPos = null
                                animator.pressedGamePos = null
                                pressActive = true
                                val d = camera.screenToGame(Offset(eff.downX, eff.downY))
                                val m = camera.screenToGame(Offset(eff.moveX, eff.moveY))
                                animator.liveDragGamePos = m
                                animator.lastTapGamePos = m
                                spawnRipple(d)
                                onBeginState.value(d.x, d.y, m.x, m.y)
                            }
                            is GestureEffect.DragStep -> {
                                val f = camera.screenToGame(Offset(eff.fromX, eff.fromY))
                                val t = camera.screenToGame(Offset(eff.toX, eff.toY))
                                animator.liveDragGamePos = t
                                animator.lastTapGamePos = t
                                onDragState.value(f.x, f.y, t.x, t.y)
                            }
                            is GestureEffect.CommitStroke -> {
                                animator.liveDragGamePos = null
                                pressActive = false
                                val g = camera.screenToGame(Offset(eff.x, eff.y))
                                animator.lastTapGamePos = g
                                spawnRipple(g)
                                onCommitState.value(g.x, g.y)
                            }
                            GestureEffect.CancelStroke -> cancelStroke()
                            is GestureEffect.PanDelta -> {
                                longPressPos = null
                                animator.pressedGamePos = null
                                pressActive = false
                                camera.panBy(eff.dx, eff.dy)
                            }
                        }
                    }
                }

                handleBoardPointers(
                    machine = machine,
                    camera = camera,
                    onDown = { position, mouse, secondary ->
                        lastDownPos = position
                        mouseClick = mouse
                        secondaryClick = secondary
                        if (!secondary || hasSecondaryAction) triggerBoardTilt(position)
                    },
                    send = ::send,
                    onPinchEnd = { camera.settle(scaleAnim, offsetXAnim, offsetYAnim, scope) },
                )
            }
            .drawWithCache {
                val reusablePath = Path()
                val dragSource = hintSourceState.value
                val hintDashes = if (dragSource == null) null else {
                    val dash = geometryState.value.tileSize * 0.16f
                    PathEffect.dashPathEffect(floatArrayOf(dash, dash * 0.65f), 0f)
                }
                onDrawBehind {
                    @Suppress("UNUSED_VARIABLE")
                    val ver = versionState.value()
                    val snap = snapshotState.value
                    val bmp = bitmapState.value
                    if (snap == null && bmp == null) return@onDrawBehind
                    val now = maxOf(animClockMs, SystemClock.uptimeMillis())
                    val accent = visualTheme.accent
                    val error = visualTheme.error
                    val scrim = visualTheme.scrim
                    val geom = geometryState.value
                    val ts = geom.tileSize.toFloat().coerceAtLeast(36f)
                    val strokeW = (ts * 0.055f).coerceIn(2.5f, 8f)
                    val cornerR = (ts * 0.14f).coerceIn(6f, 18f)
                    val ringStroke = Stroke(width = strokeW)
                    val corner = CornerRadius(cornerR, cornerR)

                    withTransform({
                        translate(left = camera.offsetX, top = camera.offsetY)
                        scale(scaleX = camera.scale, scaleY = camera.scale, pivot = Offset.Zero)
                    }) {
                        if (snap != null) {
                            drawNativeBoard(snap, geom, visualTheme, animator, textPainter, now)
                        } else if (bmp != null) {
                            drawImage(image = bmp, filterQuality = FilterQuality.High)
                            drawUnitEffects(bmp, effectsState.value, now, accent, error, strokeW, cornerR)
                        }

                        val lpProgress = if (longPressPos != null) {
                            ((now - longPressStartMs).toFloat() / viewConfig.longPressTimeoutMillis.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        drawTouchFeedback(ripples, longPressPos, lpProgress, now, accent, strokeW)

                        hintState.value?.let { h ->
                            if (dragSource != null && hintDashes != null) {
                                drawHintArrow(dragSource, h, accent, visualTheme.boardCard, ringStroke, hintDashes)
                            }
                            val pulse = 0.55f + 0.35f * sin(((now % 1200L) / 1200f) * 2f * PI.toFloat())
                            drawRoundRect(
                                color = accent.copy(alpha = pulse),
                                topLeft = Offset(h.left.toFloat(), h.top.toFloat()),
                                size = Size(h.width.toFloat(), h.height.toFloat()),
                                cornerRadius = corner,
                                style = ringStroke,
                            )
                        }
                        val spots = spotlightState.value
                        val floodTarget = spots.isNotEmpty() && backendName == Flood.backendName
                        val guide = if (floodTarget) Color(paletteState.value.colourAt(Flood.MARK_INK)) else accent
                        if (spots.isNotEmpty()) {
                            // Leave a visible strip of yellow between the target and the region border.
                            val spotGap = (ts * if (floodTarget) 0.085f else 0.055f).coerceAtLeast(2f)
                            val outline = if (floodTarget) guide else accent.copy(alpha = 0.88f)
                            val spotR = CornerRadius(ts * 0.18f, ts * 0.18f)
                            val trayR = CornerRadius(ts * 0.24f, ts * 0.24f)
                            reusablePath.rewind()
                            reusablePath.fillType = PathFillType.EvenOdd
                            reusablePath.addRoundRect(RoundRect(0f, 0f, geom.width.toFloat(), geom.height.toFloat(), trayR))
                            for (u in spots) {
                                reusablePath.addRoundRect(RoundRect(u.left + spotGap, u.top + spotGap, u.left + u.width - spotGap, u.top + u.height - spotGap, spotR))
                            }
                            drawPath(path = reusablePath, color = scrim)
                            for (u in spots) {
                                drawRoundRect(outline, Offset(u.left + spotGap, u.top + spotGap), Size(u.width - spotGap * 2f, u.height - spotGap * 2f), spotR, ringStroke)
                            }
                        }
                        val coach = coachState.value
                        val spoken = spokenState.value
                        if (coach != null && spoken != null) {
                            drawGestureCoach(coach, spoken, now, guide, strokeW)
                        }
                    }
                }
            },
    ) {
        if (spokenBoard != null && touchExplorationEnabled()) {
            TalkBackSpokenOverlay(
                spokenBoard, camera, spokenInputEnabled && !isTerminalState, onSpokenAction,
                backendName, keyRequest, onKeyInput, onTap, onBeginStroke, onCommitStroke,
            )
        }
    }
    }
}

/** A static arrow also shows the direction of the drag with reduced motion enabled. */
private fun DrawScope.drawHintArrow(
    source: SpokenUnit,
    target: SpokenUnit,
    accent: Color,
    paper: Color,
    ring: Stroke,
    dashes: PathEffect,
) {
    val start = Offset(source.left + source.width * 0.5f, source.top + source.height * 0.5f)
    val end = Offset(target.left + target.width * 0.5f, target.top + target.height * 0.5f)
    val distance = (end - start).getDistance()
    if (distance < 1f) return
    val width = ring.width
    val head = (end - start) * (minOf(width * 3.5f, distance * 0.35f) / distance)
    val wing = Offset(-head.y, head.x) * 0.65f
    // Keep the shaft legible over every peg color and over existing graph edges.
    fun arrow(color: Color, stroke: Float) {
        drawLine(color, start, end, stroke, StrokeCap.Round, dashes)
        drawLine(color, end, end - head + wing, stroke, StrokeCap.Round)
        drawLine(color, end, end - head - wing, stroke, StrokeCap.Round)
    }
    arrow(paper, width * 1.9f)
    arrow(accent, width)
    drawCircle(accent, source.width * 0.36f, start, style = ring)
}
