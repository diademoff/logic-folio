package com.logicfolio.app.board

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.logicfolio.app.board.render.BoardTextPainter
import com.logicfolio.app.board.render.drawNativeBoard
import com.logicfolio.app.theme.BoardVisualThemes
import com.logicfolio.app.theme.LocalBoardTypefaces
import com.logicfolio.app.theme.LocalDarkFraction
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

/** 120 FPS Canvas board with spring physics, pinch/fling camera, and TalkBack overlay. */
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
    onViewportBoundsChanged: ((Int, Int) -> Unit)? = null,
    onCameraSettled: ((Float) -> Unit)? = null,
    boardRevision: Int = 0,
    backendName: String = "",
    keyRequest: KeyRequest? = null,
    onKeyInput: ((Int) -> Unit)? = null,
    spokenInputEnabled: Boolean = !isTerminalState,
    onSpokenAction: (Float, Float, Int) -> Unit = { x, y, button -> onTap(x, y, button == Buttons.RIGHT_BUTTON) },
    hintSource: SpokenUnit? = null,
    previousThemeBitmap: ImageBitmap? = null,
    vectorSink: VectorDrawSink? = null,
    lightPalette: ResolvedBoardPalette = palette,
    darkPalette: ResolvedBoardPalette = palette,
    historyPreview: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val viewConfig = LocalViewConfiguration.current
    val density = LocalDensity.current
    val reducedMotion = LocalReducedMotion.current
    val darkFractionState = LocalDarkFraction.current
    val snapshotState = rememberUpdatedState(snapshot)
    val bitmapState = rememberUpdatedState(backingBitmap)
    val vectorState = rememberUpdatedState(vectorSink)
    val lightPalState = rememberUpdatedState(lightPalette)
    val darkPalState = rememberUpdatedState(darkPalette)
    val prevBitmapState = rememberUpdatedState(previousThemeBitmap)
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
    val onViewportBoundsState = rememberUpdatedState(onViewportBoundsChanged)
    val onCameraSettledState = rememberUpdatedState(onCameraSettled)

    val animator = remember { NativeBoardAnimator() }
    val textPainter = remember { BoardTextPainter() }
    val boardTypefaces = LocalBoardTypefaces.current
    SideEffect {
        if (boardTypefaces != null) textPainter.setTypefaces(boardTypefaces.first, boardTypefaces.second)
    }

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

    // Install the diff synchronously before both the first draw and the clock's first idle check.
    DisposableEffect(boardRevision, snapshot, reducedMotion, historyPreview) {
        animator.synchronize(boardRevision, snapshot, reducedMotion, historyPreview, boardGeometry.tileSize.toFloat())
        onDispose { /* Keep the previous position for the next diff. */ }
    }

    val pulseStart = remember(hintHighlight, gestureCoach) { SystemClock.uptimeMillis() }
    var animating by remember { mutableStateOf(false) }
    LaunchedEffect(boardRevision, snapshot, reducedMotion, historyPreview, unitEffects, ripples,
        longPressPos, pressActive, hintHighlight, gestureCoach) {
        animClockMs = SystemClock.uptimeMillis()
        val effectsEnd = if (snapshot == null) unitEffects.maxOfOrNull { it.endTimeMs } ?: 0L else 0L
        val pulseEnd = pulseStart + when {
            gestureCoach != null -> 3000L
            hintHighlight != null -> 2400L
            else -> 0L
        }
        var baseFrameNs = -1L
        var baseUptimeMs = animClockMs
        while (isActive && !reducedMotion && (
            animClockMs < pulseEnd || pressActive || longPressPos != null || ripples.isNotEmpty() ||
                animator.hasActiveAnimations(animClockMs) || animClockMs < effectsEnd)) {
            if (baseFrameNs < 0L) animating = true
            withFrameNanos { frameNs ->
                if (baseFrameNs < 0L) {
                    baseFrameNs = frameNs
                    baseUptimeMs = SystemClock.uptimeMillis()
                }
                val now = maxOf(
                    baseUptimeMs + (frameNs - baseFrameNs) / 1_000_000L,
                    SystemClock.uptimeMillis(),
                )
                animClockMs = now
                if (ripples.isNotEmpty() && ripples.all { now - it.createdAtMs > 360L }) {
                    ripples = emptyList()
                }
            }
        }
        animating = false
    }

    val scaleAnim = remember { Animatable(1f) }
    val offsetXAnim = remember { Animatable(0f) }
    val offsetYAnim = remember { Animatable(0f) }
    val shakeXAnim = remember { Animatable(0f) }
    LaunchedEffect(unitEffects, reducedMotion) {
        shakeXAnim.snapTo(0f)
        val now = SystemClock.uptimeMillis()
        if (!reducedMotion && unitEffects.any { it.kind == UnitEffectKind.CONFLICT && it.endTimeMs > now }) {
            shakeXAnim.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 920f), initialVelocity = with(density) { 260.dp.toPx() })
        }
    }
    LaunchedEffect(boardGeometry.width, boardGeometry.height) {
        if (camera.viewport.width > 0 && boardGeometry.width > 0) {
            camera.resize(camera.viewport, boardGeometry.width, boardGeometry.height, isBitmap = false)
            scaleAnim.snapTo(camera.scale); offsetXAnim.snapTo(camera.offsetX); offsetYAnim.snapTo(camera.offsetY)
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .preferredFrameRate(
                if (animating || camera.isInteracting || camera.isSettling || shakeXAnim.isRunning)
                    FrameRateCategory.High else FrameRateCategory.Normal,
            )
            .graphicsLayer {
                translationX = shakeXAnim.value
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
                if (minSide > 0) {
                    val boundsCb = onViewportBoundsState.value
                    if (boundsCb != null) boundsCb(newSize.width, newSize.height)
                    else onViewportState.value(minSide)
                }
                val geom = geometryState.value
                if (!camera.initialized || camera.viewport != newSize) {
                    camera.resize(newSize, geom.width, geom.height, isBitmap = snapshotState.value == null && vectorState.value == null)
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
                    isBitmap = snapshotState.value == null && vectorState.value == null,
                    onDown = { position, mouse, secondary ->
                        lastDownPos = position
                        mouseClick = mouse
                        secondaryClick = secondary
                    },
                    send = ::send,
                    onPinchEnd = {
                        camera.settle(scaleAnim, offsetXAnim, offsetYAnim, scope, isBitmap = snapshotState.value == null && vectorState.value == null) {
                            onCameraSettledState.value?.invoke(camera.scale / camera.fitScale)
                        }
                    },
                    onPanFling = { vx, vy ->
                        camera.fling(vx, vy, scope, reducedMotion) {
                            onCameraSettledState.value?.invoke(camera.scale / camera.fitScale)
                        }
                    },
                    onScrollZoomEnd = {
                        onCameraSettledState.value?.invoke(camera.scale / camera.fitScale)
                    },
                )
            }
            .drawWithCache {
                val tray = boardTray(backendName, geometryState.value)
                val reusablePath = Path()
                val dragSource = hintSourceState.value
                val cachedTs = geometryState.value.tileSize.toFloat().coerceAtLeast(36f)
                val cachedStrokeW = (cachedTs * 0.055f).coerceIn(2.5f, 8f)
                val cachedCornerR = (cachedTs * 0.14f).coerceIn(6f, 18f)
                val overlayCache = OverlayDrawCache(cachedStrokeW, cachedCornerR)
                val ringStroke = Stroke(width = cachedStrokeW)
                val corner = CornerRadius(cachedCornerR, cachedCornerR)
                val hintDashes = if (dragSource == null) null else {
                    val dash = cachedTs * 0.16f
                    PathEffect.dashPathEffect(floatArrayOf(dash, dash * 0.65f), 0f)
                }
                onDrawBehind {
                    versionState.value()
                    val snap = snapshotState.value
                    val vec = vectorState.value
                    val bmp = bitmapState.value
                    if (snap == null && vec == null && bmp == null) return@onDrawBehind
                    val now = maxOf(animClockMs, animator.snapshotStartMs)
                    val visualTheme = BoardVisualThemes.lerp(darkFractionState.value)
                    val accent = visualTheme.accent
                    val error = visualTheme.error
                    val scrim = visualTheme.scrim
                    val geom = geometryState.value
                    val ts = cachedTs
                    val snapToPixel = !camera.isInteracting && !camera.isSettling
                    val contentScale = if (camera.contentWidth > 0 && geom.width > 0 && camera.contentWidth != geom.width) {
                        camera.scale * (camera.contentWidth.toFloat() / geom.width.toFloat())
                    } else camera.scale
                    withTransform({
                        translate(
                            left = if (snapToPixel) kotlin.math.round(camera.offsetX) else camera.offsetX,
                            top = if (snapToPixel) kotlin.math.round(camera.offsetY) else camera.offsetY,
                        )
                        scale(scaleX = contentScale, scaleY = contentScale, pivot = Offset.Zero)
                    }) {
                        if (snap != null) {
                            drawNativeBoard(snap, geom, visualTheme, animator, textPainter, now)
                        } else if (vec != null) {
                            drawGrid(backendName, tray) { vec.drawTo(this, lightPalState.value, darkPalState.value, darkFractionState.value, textPainter) }
                            val pressed = animator.pressedGamePos
                            val sb = spokenState.value
                            if (pressed != null && sb != null) {
                                sb.units.firstOrNull { pressed.x >= it.left && pressed.x < it.left + it.width && pressed.y >= it.top && pressed.y < it.top + it.height }?.let { hit ->
                                    drawRoundRect(accent.copy(alpha = 0.16f), Offset(hit.left.toFloat(), hit.top.toFloat()), Size(hit.width.toFloat(), hit.height.toFloat()), corner)
                                }
                            }
                            drawUnitEffects(null, geom.width, geom.height, effectsState.value, now, accent, error, overlayCache)
                        } else if (bmp != null) {
                            val prevBmp = prevBitmapState.value
                            val blend = if (paletteState.value.isDark) darkFractionState.value else 1f - darkFractionState.value
                            if (prevBmp != null && blend < 0.999f && prevBmp.width == bmp.width && prevBmp.height == bmp.height) {
                                drawImage(image = prevBmp, filterQuality = FilterQuality.High, alpha = (1f - blend).coerceIn(0f, 1f))
                                drawImage(image = bmp, filterQuality = FilterQuality.High, alpha = blend.coerceIn(0f, 1f))
                            } else {
                                drawImage(image = bmp, filterQuality = FilterQuality.High)
                            }
                            drawUnitEffects(bmp, bmp.width, bmp.height, effectsState.value, now, accent, error, overlayCache)
                        }

                        val lpProgress = if (longPressPos != null) {
                            ((now - longPressStartMs).toFloat() / viewConfig.longPressTimeoutMillis.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        drawTouchFeedback(ripples, longPressPos, lpProgress, now, accent, overlayCache)

                        val elapsed = if (reducedMotion) 3000L else (now - pulseStart).coerceAtLeast(0L)
                        hintState.value?.let { h ->
                            if (dragSource != null && hintDashes != null) {
                                drawHintArrow(dragSource, h, accent, visualTheme.boardCard, ringStroke, hintDashes)
                            }
                            val pulse = 0.55f + 0.35f * sin((elapsed.coerceAtMost(2400L) / 1200f) * 2f * PI.toFloat())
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
                            drawSpotlights(spots, tray, ts, floodTarget, guide, accent, scrim, ringStroke, reusablePath)
                        }
                        val coach = coachState.value
                        val spoken = spokenState.value
                        if (coach != null && spoken != null) drawGestureCoach(coach, spoken, elapsed.coerceAtMost(2999L), guide, overlayCache)
                    }
                }
            },
    ) {
        if (spokenBoard != null && touchExplorationEnabled()) {
            TalkBackSpokenOverlay(spokenBoard, camera, spokenInputEnabled && !isTerminalState, onSpokenAction, backendName, keyRequest, onKeyInput, onTap, onBeginStroke, onCommitStroke)
        }
    }
    }
}
