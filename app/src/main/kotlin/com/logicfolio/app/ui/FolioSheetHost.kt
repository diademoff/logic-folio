package com.logicfolio.app.ui

import android.view.HapticFeedbackConstants
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.logicfolio.app.R
import com.logicfolio.app.theme.FolioMotion
import com.logicfolio.app.theme.FolioShapes
import com.logicfolio.app.theme.GlassRole
import com.logicfolio.app.theme.LocalFolioFeedback
import com.logicfolio.app.theme.LocalReducedMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val BackdropRecede = 0.08f
private const val BackdropDim = 0.50f
private const val FlingCloseThreshold = 1200f
private const val DragCloseThreshold = 0.35f
private const val ArrowAfterPull = 0.015f
private const val MaxSheetHeightFraction = 0.86f

/**
 * In-tree bottom sheet stack state replacing stock Material Dialog-based bottom sheets.
 * Live [presence] is read strictly inside `graphicsLayer` / `drawBehind` (zero drag recomposes).
 */
@Stable
internal class FolioSheetState {
    internal val frames: SnapshotStateList<Frame> = mutableStateListOf()
    val isVisible: Boolean get() = frames.isNotEmpty()
    val presence: Float
        get() {
            var max = 0f
            for (i in frames.indices) {
                val p = frames[i].presence
                if (p > max) max = p
            }
            return max
        }

    internal class Frame(
        val onDismiss: () -> Unit,
        initialLocals: CompositionLocalContext,
        initialContent: @Composable ColumnScope.(requestDismiss: () -> Unit) -> Unit,
    ) {
        var locals by mutableStateOf(initialLocals)
        var content by mutableStateOf(initialContent)
        var offset by mutableFloatStateOf(1f)
        val presence: Float get() = (1f - offset).coerceIn(0f, 1f)
        var heightPx by mutableFloatStateOf(0f)
        var closing by mutableStateOf(false)
        var detachedFromCaller = false
    }

    internal fun attach(frame: Frame) { if (frame !in frames) frames.add(frame) }
    internal fun detachSilently(frame: Frame) { frames.remove(frame) }
    internal fun detachWithExit(frame: Frame) {
        frame.detachedFromCaller = true
        if (!frame.closing) frame.closing = true
    }
    internal fun finishClose(frame: Frame) {
        if (frames.remove(frame) && !frame.detachedFromCaller) frame.onDismiss()
    }
    fun dismissFromOutside() {
        frames.lastOrNull { !it.closing }?.closing = true
    }
}

internal val LocalFolioSheetState = staticCompositionLocalOf<FolioSheetState?> { null }

/**
 * Root host wrapping app content so any [FolioSheet] slides inside the same window while
 * synchronously receding the app backdrop (`scale 1.0 -> 0.92`, corners `0 -> 28 dp`) and hiding
 * obscured background semantics from TalkBack.
 */
@Composable
internal fun FolioSheetHost(
    state: FolioSheetState = remember { FolioSheetState() },
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    CompositionLocalProvider(LocalFolioSheetState provides state) {
        Box(modifier = modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("folioSheetBackdrop")
                    .then(if (state.isVisible) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        val p = if (reducedMotion) 0f else state.presence
                        if (p > 0.001f) {
                            val s = 1f - BackdropRecede * p
                            scaleX = s
                            scaleY = s
                            shape = FolioShapes.backdropStep(p)
                            clip = true
                        }
                    },
            ) {
                content()
            }
            if (state.isVisible) FolioSheetOverlay(state = state)
        }
    }
}

/**
 * Declarative physical bottom sheet. Attaches to [FolioSheetHost] when present (preserving the
 * caller's [CompositionLocalContext]) or falls back to an inline in-tree overlay in standalone
 * test hosts. Zero Material Dialog/Popup windows.
 */
@Composable
internal fun FolioSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.(requestDismiss: () -> Unit) -> Unit,
) {
    val hostState = LocalFolioSheetState.current
    val callerLocals = currentCompositionLocalContext
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val effectiveState = hostState ?: remember { FolioSheetState() }
    val frame = remember(effectiveState) {
        FolioSheetState.Frame(
            onDismiss = { currentOnDismiss() },
            initialLocals = callerLocals,
            initialContent = content,
        )
    }
    SideEffect {
        frame.locals = callerLocals
        frame.content = content
    }
    DisposableEffect(effectiveState, frame) {
        effectiveState.attach(frame)
        onDispose {
            if (hostState != null) effectiveState.detachWithExit(frame)
            else effectiveState.detachSilently(frame)
        }
    }
    if (hostState == null && effectiveState.isVisible) FolioSheetOverlay(state = effectiveState)
}

@Composable
private fun FolioSheetOverlay(state: FolioSheetState) {
    val dismissLabel = stringResource(R.string.btn_close)
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("folioSheetScrim")
                .semantics {
                    contentDescription = dismissLabel
                    onClick(label = dismissLabel) { state.dismissFromOutside(); true }
                    dismiss(label = dismissLabel) { state.dismissFromOutside(); true }
                }
                .drawBehind {
                    val a = BackdropDim * state.presence
                    if (a > 0.001f) drawRect(Color.Black.copy(alpha = a))
                }
                .pointerInput(state) { detectTapGestures { state.dismissFromOutside() } },
        )
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val maxSheetHeight = minOf(
                maxHeight * MaxSheetHeightFraction,
                (maxHeight - statusTop - 16.dp).coerceAtLeast(160.dp),
            )
            for (frame in state.frames.toList()) {
                key(frame) {
                    FolioSheetFrame(
                        state = state,
                        frame = frame,
                        maxSheetHeight = maxSheetHeight,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
    }
}

private class FolioSheetMotion(
    private val frame: FolioSheetState.Frame,
    private val scope: CoroutineScope,
    private val reducedMotion: () -> Boolean,
) {
    private var job: Job? = null
    var exiting = false
        private set
    val isRunning: Boolean get() = job?.isActive == true

    fun stop() { if (!exiting) job?.cancel() }
    fun animateTo(target: Float, velocity: Float = 0f) { if (!exiting) run(target, velocity) {} }
    fun exit(velocity: Float = 0f, onGone: () -> Unit) {
        if (exiting) return
        exiting = true
        frame.closing = true
        if (reducedMotion()) {
            job?.cancel()
            frame.offset = 1f
            onGone()
            return
        }
        run(1f, velocity, onGone)
    }

    private fun run(target: Float, velocity: Float, onEnd: () -> Unit) {
        job?.cancel()
        val spec = if (exiting) FolioMotion.sheetClose else FolioMotion.sheetOpen
        job = scope.launch {
            animate(frame.offset, target, velocity, spec) { value, _ -> frame.offset = value }
            onEnd()
        }
    }
}

@Composable
private fun FolioSheetFrame(
    state: FolioSheetState,
    frame: FolioSheetState.Frame,
    maxSheetHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val feedback = LocalFolioFeedback.current
    val reducedMotion = LocalReducedMotion.current
    val currentReduced by rememberUpdatedState(reducedMotion)
    val motion = remember(frame) { FolioSheetMotion(frame, scope) { currentReduced } }
    val isFront = state.frames.lastOrNull { !it.closing } === frame
    val currentIsFront by rememberUpdatedState(isFront)
    var pulling by remember(frame) { mutableStateOf(false) }
    var sheetDragged by remember(frame) { mutableStateOf(false) }

    fun travelPx(): Float = frame.heightPx.coerceAtLeast(1f)
    fun close(velocity: Float = 0f) {
        if (motion.exiting) return
        if (feedback.hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        motion.exit(velocity) { state.finishClose(frame) }
    }
    fun settle(velocityPx: Float) {
        pulling = false
        sheetDragged = false
        val shouldClose = when {
            velocityPx > FlingCloseThreshold -> true
            velocityPx < -FlingCloseThreshold -> false
            else -> frame.offset > DragCloseThreshold
        }
        val vel = velocityPx / travelPx()
        if (shouldClose) close(vel) else motion.animateTo(0f, vel)
    }

    // Warm-start: wait until measured and painted one frame off-screen so spring frame 1 never drops.
    LaunchedEffect(frame) {
        snapshotFlow { frame.heightPx }.first { it > 0f }
        withFrameNanos { }
        if (!frame.closing) {
            if (currentReduced) {
                frame.offset = 0f
            } else {
                if (feedback.hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                motion.animateTo(0f)
            }
        }
    }
    LaunchedEffect(frame) {
        snapshotFlow { frame.closing }.first { it }
        close()
    }
    PredictiveBackHandler(enabled = isFront) { backFlow ->
        val startOffset = frame.offset.coerceIn(0f, 1f)
        try {
            backFlow.collect { event ->
                motion.stop()
                if (!currentReduced) {
                    pulling = true
                    frame.offset = lerp(startOffset, 1f, event.progress * 0.45f).coerceIn(0f, 1f)
                }
            }
            close()
        } catch (cancel: CancellationException) {
            pulling = false
            if (!frame.closing) motion.animateTo(0f)
            throw cancel
        }
    }

    val bendAnim = remember(frame) { Animatable(0f) }
    LaunchedEffect(frame, reducedMotion) {
        snapshotFlow { frame.closing || (pulling && frame.offset > ArrowAfterPull) }
            .collectLatest { bent ->
                val target = if (bent) 1f else 0f
                if (reducedMotion) bendAnim.animateTo(target, snap())
                else bendAnim.animateTo(target, FolioMotion.handleBend)
            }
    }

    val dragMod = Modifier.draggable(
        state = rememberDraggableState { delta ->
            frame.offset = (frame.offset + delta / travelPx()).coerceIn(0f, 1f)
            if (delta > 0f) pulling = true
        },
        orientation = Orientation.Vertical,
        enabled = isFront,
        onDragStarted = { motion.stop() },
        onDragStopped = { vel -> settle(vel) },
    )
    val nestedScrollConnection = remember(frame) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!currentIsFront || available.y >= 0f || frame.offset <= 0f) return Offset.Zero
                motion.stop()
                sheetDragged = true
                val travel = travelPx()
                val take = (-available.y).coerceAtMost(frame.offset * travel)
                frame.offset = (frame.offset - take / travel).coerceAtLeast(0f)
                return Offset(0f, -take)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!currentIsFront || available.y <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                motion.stop()
                sheetDragged = true
                frame.offset = (frame.offset + available.y / travelPx()).coerceAtMost(1f)
                pulling = true
                return available
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!currentIsFront || !sheetDragged || frame.offset <= 0f) return Velocity.Zero
                settle(available.y)
                return available
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (!currentIsFront || !sheetDragged || frame.offset <= 0f || motion.isRunning) return Velocity.Zero
                settle(available.y)
                return available
            }
        }
    }

    val sheetSurfaceColor = modalGlassContainerColor(GlassRole.SHEET)
    val sheetContentColor = MaterialTheme.colorScheme.onSurface
    val grabberColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val sheetPaneTitle = stringResource(R.string.app_name)
    val requestDismiss = remember(frame) { { if (!frame.closing) frame.closing = true } }

    Box(
        modifier = modifier
            .imePadding()
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .heightIn(max = maxSheetHeight)
            .onSizeChanged { frame.heightPx = it.height.toFloat() }
            .testTag("folioSheet")
            .then(
                if (isFront) {
                    Modifier.semantics {
                        paneTitle = sheetPaneTitle
                        isTraversalGroup = true
                    }
                } else {
                    Modifier.clearAndSetSemantics {}
                },
            )
            .graphicsLayer {
                translationY = frame.offset * size.height.coerceAtLeast(1f)
            }
            // Paint a seamless bottom apron if the soft opening spring slightly overshoots < 0,
            // preventing a bottom gap without distorting text via scaleY or double-painting overlap.
            .drawBehind {
                val overshoot = (-frame.offset * size.height).coerceAtLeast(0f)
                if (overshoot > 0.5f) {
                    drawRect(
                        color = sheetSurfaceColor,
                        topLeft = Offset(0f, size.height),
                        size = Size(size.width, overshoot),
                    )
                }
            }
            .clip(FolioShapes.sheetTop)
            .drawBehind { drawRect(sheetSurfaceColor) }
            .pointerInput(Unit) {}
            .nestedScroll(nestedScrollConnection),
    ) {
        CompositionLocalProvider(frame.locals) {
            CompositionLocalProvider(LocalContentColor provides sheetContentColor) {
                Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
                    FolioSheetHandleRow(
                        bend = { bendAnim.value },
                        surfaceColor = sheetSurfaceColor,
                        grabberColor = grabberColor,
                        modifier = dragMod,
                    )
                    frame.content(this, requestDismiss)
                }
            }
        }
        // Obscured stacked frames and closing frames become inert so double-taps and taps behind
        // the active front sheet cannot reach their content; tapping a covered open sheet dims & dismisses front.
        if (!isFront) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        if (!frame.closing) drawRect(Color.Black.copy(alpha = 0.24f))
                    }
                    .pointerInput(frame, frame.closing) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val down = event.changes.any { it.pressed && !it.previousPressed }
                                event.changes.forEach { it.consume() }
                                if (down && !frame.closing) state.dismissFromOutside()
                            }
                        }
                    },
            )
        }
    }
}
