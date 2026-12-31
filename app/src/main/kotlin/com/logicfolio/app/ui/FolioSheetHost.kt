package com.logicfolio.app.ui

import android.view.HapticFeedbackConstants
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.graphics.CompositingStrategy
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
import androidx.compose.ui.platform.LocalDensity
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
import com.logicfolio.app.motion.LocalLightRig
import com.logicfolio.app.theme.FolioMotion
import com.logicfolio.app.theme.rememberBackdropCorners
import com.logicfolio.app.theme.FolioShapes
import com.logicfolio.app.theme.GlassRole
import com.logicfolio.app.theme.LocalFolioFeedback
import com.logicfolio.app.theme.LocalReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

private const val BackdropRecede = 0.08f
private const val BackdropDim = 0.50f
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
        val dismissEnabled: () -> Boolean,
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

        fun requestDismiss(): Boolean {
            if (closing || !dismissEnabled()) return false
            closing = true
            return true
        }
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
    fun dismissFromOutside(): Boolean = frames.lastOrNull()?.requestDismiss() == true
}

internal val LocalSheetFrame = staticCompositionLocalOf<FolioSheetState.Frame?> { null }
internal val LocalFolioSheetReady = staticCompositionLocalOf<State<Boolean>> { mutableStateOf(true) }
internal val LocalFolioSheetState = staticCompositionLocalOf<FolioSheetState?> { null }

/**
 * Root host wrapping app content so any [FolioSheet] slides inside the same window while
 * synchronously receding the app backdrop (`scale 1.0 -> 0.92`, corners `display -> 28 dp`) and hiding
 * obscured background semantics from TalkBack.
 */
@Composable
internal fun FolioSheetHost(
    state: FolioSheetState = remember { FolioSheetState() },
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    val corners = rememberBackdropCorners()
    val light = LocalLightRig.current
    LaunchedEffect(light, state) {
        // A different top sheet also changes which controls may request sensor samples.
        snapshotFlow { state.frames.lastOrNull() }.collect { light.onUnused?.invoke() }
    }
    CompositionLocalProvider(LocalFolioSheetState provides state) {
        Box(modifier = modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("folioSheetBackdrop")
                    .then(if (state.isVisible) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        val active = !reducedMotion && state.isVisible
                        val p = if (active) state.presence else 0f
                        compositingStrategy = if (active) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                        if (active) {
                            val s = 1f - BackdropRecede * p
                            scaleX = s
                            scaleY = s
                            shape = corners.at(p)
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
    dismissEnabled: () -> Boolean = { true },
    content: @Composable ColumnScope.(requestDismiss: () -> Unit) -> Unit,
) {
    val hostState = LocalFolioSheetState.current
    val callerLocals = currentCompositionLocalContext
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val canDismiss by rememberUpdatedState(dismissEnabled)
    val effectiveState = hostState ?: remember { FolioSheetState() }
    val frame = remember(effectiveState) {
        FolioSheetState.Frame(
            onDismiss = { currentOnDismiss() },
            dismissEnabled = { canDismiss() },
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
    val top = state.frames.last()
    val enabled = !top.closing && top.dismissEnabled()
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("folioSheetScrim")
                .semantics {
                    if (enabled) {
                        contentDescription = dismissLabel
                        onClick(label = dismissLabel) { state.dismissFromOutside() }
                        dismiss(label = dismissLabel) { state.dismissFromOutside() }
                    }
                }
                .drawBehind {
                    val a = BackdropDim * state.presence
                    if (a > 0.001f) drawRect(Color.Black.copy(alpha = a))
                }
                .pointerInput(state) { detectTapGestures { state.dismissFromOutside() } },
        )
        BoxWithConstraints(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            val maxSheetHeight = minOf(
                maxHeight * MaxSheetHeightFraction,
                (maxHeight - 16.dp).coerceAtLeast(160.dp),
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
    val onTop = state.frames.lastOrNull() === frame
    val isFront = onTop && !frame.closing
    val ready = remember(frame) {
        derivedStateOf { motion.opened && !frame.closing && state.frames.lastOrNull() === frame }
    }
    val draggable = isFront && frame.dismissEnabled()
    val canPull by remember(frame) { derivedStateOf { ready.value && frame.dismissEnabled() } }
    val reachPx by rememberUpdatedState(with(LocalDensity.current) { 36.dp.toPx() })
    var pulling by remember(frame) { mutableStateOf(false) }
    var touching by remember(frame) { mutableStateOf(false) }
    var backInProgress by remember(frame) { mutableStateOf(false) }

    fun travelPx(): Float = frame.heightPx.coerceAtLeast(1f)
    fun pull(delta: Float) {
        if (!canPull || !frame.dismissEnabled() || frame.closing) return
        motion.stop()
        pulling = true
        frame.offset = dragSheet(frame.offset, delta / travelPx(), if (currentReduced) 0f else reachPx / travelPx())
    }
    fun close(landing: SheetLanding? = null) {
        if (motion.exiting) return
        if (feedback.hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        motion.exit(landing) { state.finishClose(frame) }
    }
    fun settle(velocityPx: Float) {
        if (!pulling || frame.closing) return
        pulling = false
        val landing = sheetLanding(frame.offset, velocityPx / travelPx())
        if (canPull && landing.dismiss && frame.requestDismiss()) close(landing)
        else motion.open(landing.takeUnless { it.dismiss })
    }

    LaunchedEffect(frame) {
        snapshotFlow { frame.heightPx }.first { it > 0f }
        withFrameNanos { }
        if (!frame.closing && !backInProgress) {
            if (!currentReduced && feedback.hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            motion.open()
        }
    }
    LaunchedEffect(frame) {
        snapshotFlow { frame.closing }.first { it }
        close()
    }
    // A nested scroll may be cancelled without a fling, including when its child disappears.
    LaunchedEffect(frame) {
        snapshotFlow {
            !frame.closing && !motion.running && !touching && !backInProgress &&
                motion.opened && (frame.offset != 0f || pulling)
        }.collectLatest { stranded ->
            if (stranded) {
                delay(250)
                pulling = false
                motion.open()
            }
        }
    }
    PredictiveBackHandler(enabled = onTop) { backFlow ->
        val startOffset = frame.offset
        val allowed = !frame.closing && frame.dismissEnabled()
        backInProgress = true
        try {
            backFlow.collect { event ->
                if (allowed && !currentReduced && !frame.closing && frame.dismissEnabled()) {
                    motion.stop()
                    frame.offset = lerp(startOffset, 1f, event.progress * 0.45f)
                }
            }
            if (allowed) frame.requestDismiss()
        } finally {
            backInProgress = false
            if (!frame.closing && !motion.running && frame.offset != 0f) motion.open()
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
        state = rememberDraggableState { pull(it) },
        orientation = Orientation.Vertical,
        enabled = draggable,
        onDragStopped = { vel -> settle(vel) },
    )
    val nestedScrollConnection = remember(frame) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!canPull || source != NestedScrollSource.UserInput || available.y >= 0f || frame.offset <= 0f)
                    return Offset.Zero
                val remaining = frame.offset * travelPx()
                val take = (-available.y).coerceAtMost(remaining)
                pull(-take)
                if (take == remaining) {
                    frame.offset = 0f
                    pulling = false
                }
                return Offset(0f, -take)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!canPull || source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                pull(available.y)
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!pulling || frame.offset == 0f) return Velocity.Zero
                settle(available.y)
                return Velocity(0f, available.y)
            }
        }
    }

    val sheetSurfaceColor = modalGlassContainerColor(GlassRole.SHEET)
    val sheetContentColor = MaterialTheme.colorScheme.onSurface
    val grabberColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val sheetPaneTitle = stringResource(R.string.app_name)
    val requestDismiss: () -> Unit = remember(frame) { { frame.requestDismiss(); Unit } }

    Box(
        modifier = modifier
            .preferredFrameRate(
                if (!reducedMotion && (motion.running || pulling || backInProgress || bendAnim.isRunning))
                    FrameRateCategory.High else FrameRateCategory.Normal,
            )
            .imePadding()
            .graphicsLayer {
                translationY = frame.offset * size.height
            }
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
            .pointerInput(frame) {
                try {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            touching = event.changes.any { it.pressed }
                        }
                    }
                } finally {
                    touching = false
                }
            }
            .nestedScroll(nestedScrollConnection),
    ) {
        CompositionLocalProvider(frame.locals) {
            CompositionLocalProvider(
                LocalContentColor provides sheetContentColor,
                LocalFolioSheetReady provides ready,
                LocalSheetFrame provides frame,
            ) {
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
        if (!isFront) {
            SheetShield(frame, state, Modifier.matchParentSize())
        }
    }
}
