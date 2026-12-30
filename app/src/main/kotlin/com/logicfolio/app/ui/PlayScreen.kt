package com.logicfolio.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import java.util.Locale
import kotlinx.coroutines.delay
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.logicfolio.app.R
import com.logicfolio.app.audio.PuzzleSoundEngine
import com.logicfolio.app.board.BoardCameraState
import com.logicfolio.app.board.PuzzleBoardCanvas
import com.logicfolio.app.board.hintLabel
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.session.PuzzleSessionController
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.theme.FolioShapes
import com.logicfolio.app.theme.GlassRole
import com.logicfolio.app.theme.LocalBoardTypefaces
import com.logicfolio.app.theme.LocalReducedMotion
import com.logicfolio.showcase.ShowcaseGame
import name.boyle.chris.sgtpuzzles.engine.ConfigItem

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun PlayScreen(
    showcase: ShowcaseGame,
    startDailyDate: String?,
    isDark: Boolean,
    storage: FolioStorage,
    haptics: PuzzleHapticsEngine,
    sound: PuzzleSoundEngine,
    onBack: () -> Unit,
    onOpenTutorial: (String?) -> Unit,
    isCurrent: () -> Boolean = { true },
) {
    val sharedTransitionScope = LocalSharedTransitionScope.current
    val animatedVisibilityScope = LocalAnimatedVisibilityScope.current
    val probe = LocalRecomposeProbe.current
    SideEffect { probe?.invoke("play") }
    val isActive = isCurrent()
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val palette = remember(showcase.backendName, isDark) {
        showcase.paletteMapper.resolve(showcase.game, isDark)
    }
    var resumeDate by rememberSaveable(showcase.backendName, startDailyDate) { mutableStateOf(startDailyDate) }
    val sizeError = stringResource(R.string.board_too_large)
    val routeError = stringResource(R.string.route_too_long)
    val controller = remember(showcase.backendName, startDailyDate) {
        PuzzleSessionController(
            showcase, palette, storage, haptics, sound, scope, sizeError = sizeError, routeError = routeError,
            isCurrent = isCurrent,
        )
    }
    val camera = remember(showcase.backendName) { BoardCameraState() }

    val boardTypefaces = LocalBoardTypefaces.current
    LaunchedEffect(boardTypefaces) {
        if (boardTypefaces != null) controller.updateBoardTypeface(boardTypefaces.first)
    }

    LaunchedEffect(palette) {
        controller.updatePalette(palette)
    }

    LaunchedEffect(controller, isActive) {
        // A reversed transition may reuse a session whose first load was canceled.
        if (!isActive || controller.hud.gameId.isNotEmpty()) return@LaunchedEffect
        val date = resumeDate
        if (date != null) controller.startDailyChallenge(date) else controller.startOrResume()
    }

    LaunchedEffect(controller.boardRevision) {
        if (controller.boardRevision > 0) {
            resumeDate = controller.activeDailyDate
            camera.fitTo(camera.viewport, controller.boardGeometry.width, controller.boardGeometry.height)
        }
    }

    DisposableEffect(controller, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> controller.onPauseOrStop()
                Lifecycle.Event.ON_STOP -> if ((lifecycleOwner as? android.app.Activity)?.isChangingConfigurations != true) {
                    controller.onStop()
                }
                Lifecycle.Event.ON_RESUME -> controller.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.dispose()
        }
    }

    var menuExpanded by remember { mutableStateOf(false) }
    var menuAnchor by remember { mutableStateOf(Rect.Zero) }
    var menuProgress by remember { mutableFloatStateOf(0f) }
    var showPresets by remember { mutableStateOf(false) }
    var customConfigItems by remember { mutableStateOf<List<ConfigItem>?>(null) }
    var showShareDialog by remember { mutableStateOf(false) }
    var showSolveConfirm by remember { mutableStateOf(false) }
    var showTimeMachine by remember { mutableStateOf(false) }

    val hud = controller.hud
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val reducedMotion = LocalReducedMotion.current
    LaunchedEffect(hud.status, hud.isGenerating, hud.historyCount) {
        if (hud.status != 0 || hud.isGenerating || hud.historyCount <= 2) {
            showTimeMachine = false
        }
    }
    var showGeneratingOverlay by remember { mutableStateOf(false) }
    LaunchedEffect(hud.isGenerating, hud.gameId.isEmpty()) {
        if (!hud.isGenerating) {
            showGeneratingOverlay = false
        } else if (hud.gameId.isEmpty()) {
            // Initial empty board can show the indicator after a short debounce to avoid flashes.
            delay(150L)
            showGeneratingOverlay = true
        } else {
            // Active board (such as first-tap Mines uncover) only shows overlay on slow generation.
            delay(180L)
            showGeneratingOverlay = true
        }
    }
    val hasCustomSettings = remember(controller, controller.boardRevision) {
        controller.configureItems() != null
    }

    fun cancelOrLeave() {
        controller.cancelGeneration()
        if (hud.gameId.isEmpty()) onBack()
    }

    fun leave() {
        controller.saveBeforeNavigation()
        onBack()
    }

    LaunchedEffect(isActive) {
        if (!isActive) controller.saveBeforeNavigation()
    }

    BackHandler(enabled = isActive && (hud.isGenerating || hud.hintMessage != null || showTimeMachine)) {
        when {
            showTimeMachine -> showTimeMachine = false
            hud.isGenerating -> cancelOrLeave()
            else -> controller.dismissHint()
        }
    }

    val localizedStatus = remember(hud.statusText, locale) {
        EngineTextLocalizer.localizeStatus(hud.statusText, locale)
    }
    val hintText = hud.hintMessage?.let { LocalResources.current.hintLabel(it, showcase.backendName) }
    val islandState = remember(hud.statusText, localizedStatus, hud.errorBanner, hintText) {
        resolveIslandState(hud.statusText, localizedStatus, hud.errorBanner, hintText)
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                if (!reducedMotion && menuProgress > 0.001f) {
                    val s = 1f - 0.02f * menuProgress.coerceIn(0f, 1f)
                    scaleX = s
                    scaleY = s
                }
            },
    ) {
    PuzzleScaffold(
        topBar = {
            val localizedPreset = remember(hud.presetTitle, locale) {
                EngineTextLocalizer.localizePreset(hud.presetTitle, locale)
            }
            PlayTopBar(
                title = stringResource(TextKeyResolver.resolve(showcase.displayTitleKey)),
                presetLabel = if (hud.isDaily) stringResource(R.string.daily_title) else localizedPreset,
                elapsedSecondsProvider = { controller.elapsedSeconds },
                menuExpanded = menuExpanded,
                canConfigure = !hud.isGenerating && hasCustomSettings,
                canSolve = isActive && !hud.isGenerating && hud.canSolve,
                canRestart = isActive && !hud.isGenerating && hud.canRestart,
                onBack = ::leave,
                onPresetClick = { showPresets = true },
                onOpenTutorial = {
                    controller.saveBeforeNavigation()
                    onOpenTutorial(if (hud.gameId.isEmpty()) resumeDate else controller.activeDailyDate)
                },
                onToggleMenu = { menuExpanded = !menuExpanded },
                onDismissMenu = { menuExpanded = false },
                onNewGame = controller::newWithCurrentRules,
                onRestart = { controller.restart(view) },
                onOpenPresets = { showPresets = true },
                onOpenCustom = { customConfigItems = controller.configureItems() },
                onOpenShare = { showShareDialog = true },
                onOpenSolve = { showSolveConfirm = true },
                onMenuAnchorChanged = { if (!menuExpanded) menuAnchor = it },
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .folioCompositeChrome(
                        role = GlassRole.SHEET,
                        backgroundColor = MaterialTheme.colorScheme.background,
                        outlineVariant = MaterialTheme.colorScheme.outlineVariant,
                        drawTopDivider = true,
                    )
                    .navigationBarsPadding(),
            ) {
                val keys = hud.keyRequest?.labels.orEmpty().filter { !it.needsArrows }
                val showTerminal = hud.status != 0 && !hud.isGenerating
                if (keys.isNotEmpty()) {
                    KeyStripRow(
                        keys = keys,
                        enabled = isActive && !showTerminal && !hud.isGenerating,
                        onPress = { btn -> controller.onKeyInput(btn, view) },
                    )
                }
                val bottomMode = when {
                    showTerminal -> 2
                    showTimeMachine && hud.historyCount > 2 -> 1
                    else -> 0
                }
                AnimatedContent(
                    targetState = bottomMode,
                    transitionSpec = {
                        if (reducedMotion) fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                        else fadeIn(tween(160)) togetherWith fadeOut(tween(110))
                    },
                    label = "bottomBarTerminal",
                    modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
                ) { mode ->
                    when (mode) {
                        2 -> Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            TerminalBanner(
                                won = hud.status == 1,
                                mineTriggered = hud.mineTriggered,
                                solutionShown = hud.solutionShown,
                                canUndo = hud.canUndo,
                                elapsedSeconds = hud.elapsedSeconds,
                                category = showcase.category,
                                onNewGame = controller::newWithCurrentRules,
                                onUndo = { controller.undo(view) },
                            )
                        }
                        1 -> UndoTimeMachineBar(
                            historyPos = hud.historyPos,
                            historyCount = hud.historyCount,
                            onSeek = { target -> controller.seekHistory(target, view) },
                            onDone = { showTimeMachine = false },
                        )
                        else -> PlayBottomBar(
                            hasSecondaryAction = showcase.hasSecondaryAction,
                            canUndo = isActive && hud.canUndo && !hud.isGenerating,
                            canRedo = isActive && hud.canRedo && !hud.isGenerating,
                            secondaryMode = controller.secondaryMode,
                            primaryLabel = stringResource(TextKeyResolver.resolve(showcase.primaryActionLabelKey)),
                            secondaryLabel = stringResource(TextKeyResolver.resolve(showcase.secondaryActionLabelKey)),
                            onUndo = { controller.undo(view) },
                            onRedo = { controller.redo(view) },
                            onToggleMode = { controller.secondaryMode = it },
                            onHint = { controller.requestHint(view) },
                            canHint = isActive && hud.canHint,
                            isTerminalState = !isActive || hud.status != 0 || hud.isGenerating,
                            onUndoLongPress = if (isActive && !hud.isGenerating && hud.historyCount > 2) {
                                { showTimeMachine = true }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        },
        aboveBoard = { sideHeight ->
            if (sideHeight != null && islandState !is IslandState.Hidden) {
                StatusIsland(
                    state = islandState,
                    allowMultiLine = true,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
        },
        belowBoard = {},
        sideScrollKey = if (hud.hintMessage != null || hud.errorBanner != null) 2 else hud.status,
    ) { sideBySide ->
        val boardBackdrop = rememberGraphicsLayer()
        var boardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
        val tierOverride = LocalGlassTierOverride.current
        val captureBackdrop = resolveGlassTier(
            isHardwareAccelerated = view.isHardwareAccelerated,
            override = tierOverride,
        ) != GlassTier.T_C || tierOverride == GlassTierOverride.NO_BLUR
        val resetZoomVisible = remember { MutableTransitionState(false) }
        resetZoomVisible.targetState = camera.isZoomed && !hud.isGenerating
        val sharedKey = if (startDailyDate != null) "board_daily_${showcase.backendName}" else "board_${showcase.backendName}"
        val sharedBoardMod = if (sharedTransitionScope != null && animatedVisibilityScope != null && !reducedMotion) {
            with(sharedTransitionScope) {
                Modifier.sharedBounds(
                    sharedContentState = rememberSharedContentState(key = sharedKey),
                    animatedVisibilityScope = animatedVisibilityScope,
                    enter = fadeIn(spring(dampingRatio = 1.0f, stiffness = 750f)),
                    exit = fadeOut(spring(dampingRatio = 1.0f, stiffness = 750f)),
                    boundsTransform = { _, _ ->
                        spring(dampingRatio = 0.95f, stiffness = 950f, visibilityThreshold = Rect(1.5f, 1.5f, 1.5f, 1.5f))
                    },
                    resizeMode = SharedTransitionScope.ResizeMode.ScaleToBounds(),
                )
            }
        } else {
            Modifier
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth().testTag("playBoardContainer")) {
            EventDrivenBoardAura(
                category = showcase.category,
                eventPulseKey = controller.frameVersion,
                solved = hud.status == 1 && !hud.solutionShown,
            )
            PuzzleBoardCanvas(
                snapshot = controller.boardSnapshot,
                backingBitmap = controller.backingBitmap,
                previousThemeBitmap = controller.previousThemeBitmap,
                vectorSink = controller.vectorSink,
                lightPalette = controller.lightPalette,
                darkPalette = controller.darkPalette,
                frameVersion = { controller.frameVersion },
                boardRevision = controller.boardRevision,
                boardGeometry = controller.boardGeometry,
                palette = controller.palette,
                inputMode = showcase.inputMode,
                isTerminalState = !isActive || hud.status != 0 || hud.isGenerating,
                backendName = showcase.backendName,
                keyRequest = hud.keyRequest,
                onKeyInput = { controller.onKeyInput(it, view) },
                onSpokenAction = { x, y, button -> controller.onSpokenAction(x, y, button, view) },
                spokenBoard = controller.spokenBoard,
                unitEffects = controller.unitEffects,
                spotlightUnits = emptyList(),
                hintHighlight = controller.hintHighlight,
                hintSource = controller.hintSource,
                camera = camera,
                onTap = { gx, gy, sec -> controller.onTap(gx, gy, sec, view) },
                onBeginStroke = { dx, dy, mx, my -> controller.onBeginStroke(dx, dy, mx, my, view) },
                onDragStep = { fx, fy, tx, ty -> controller.onDragStep(fx, fy, tx, ty, view) },
                onCommitStroke = { x, y -> controller.onCommitStroke(x, y, view) },
                onCancelStroke = { controller.onCancelStroke() },
                onViewportChanged = controller::updateViewportSize,
                onViewportBoundsChanged = controller::updateViewportBounds,
                onCameraSettled = controller::reRasterizeForZoom,
                modifier = sharedBoardMod.folioBackdropSource(
                    backdropLayer = boardBackdrop,
                    enabled = { !hud.isGenerating && captureBackdrop && (resetZoomVisible.currentState || resetZoomVisible.targetState) },
                    onCoordinatesChanged = { boardCoords = it },
                ),
            )

            PlayResetZoomFab(
                visibleState = resetZoomVisible,
                backdropLayer = boardBackdrop,
                backdropCoords = { boardCoords },
                onReset = {
                    camera.animateFitTo(
                        camera.viewport,
                        controller.boardGeometry.width,
                        controller.boardGeometry.height,
                        scope,
                        reducedMotion = reducedMotion,
                        onSettled = { controller.reRasterizeForZoom(1f) },
                    )
                },
                modifier = Modifier.align(Alignment.BottomEnd),
            )

            PlayGeneratingOverlay(
                visible = showGeneratingOverlay && hud.isGenerating,
                onCancel = ::cancelOrLeave,
            )

            if (!sideBySide) {
                StatusIsland(
                    state = islandState,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp, start = 16.dp, end = 16.dp),
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = hud.status == 1 && !hud.solutionShown && !hud.isGenerating,
                enter = fadeIn(tween(if (reducedMotion) 1 else 220)),
                exit = fadeOut(tween(if (reducedMotion) 1 else 120)),
                modifier = Modifier.align(Alignment.TopEnd).padding(18.dp),
            ) {
                HankoSealStamp(
                    category = showcase.category,
                    primaryText = "✓",
                    secondaryText = TextKeyResolver.formatElapsed(hud.elapsedSeconds),
                    compact = false,
                    animateEntry = true,
                )
            }
        }
    }
    }

    val menuSections = remember(hud.isGenerating, hasCustomSettings, isActive, hud.canRestart, hud.canSolve) {
        buildPlayMenuSections(
            canConfigure = !hud.isGenerating && hasCustomSettings,
            canRestart = isActive && !hud.isGenerating && hud.canRestart,
            canSolve = isActive && !hud.isGenerating && hud.canSolve,
            onNewGame = controller::newWithCurrentRules,
            onRestart = { controller.restart(view) },
            onOpenPresets = { showPresets = true },
            onOpenCustom = { customConfigItems = controller.configureItems() },
            onOpenShare = { showShareDialog = true },
            onOpenTutorial = {
                controller.saveBeforeNavigation()
                onOpenTutorial(if (hud.gameId.isEmpty()) resumeDate else controller.activeDailyDate)
            },
            onOpenSolve = { showSolveConfirm = true },
        )
    }

    MorphPanel(
        visible = menuExpanded,
        anchor = menuAnchor,
        sections = menuSections,
        onDismiss = { menuExpanded = false },
        onProgressChanged = { menuProgress = it },
    )
    }

    PlayModalsHost(
        showPresets = showPresets, presets = controller.presets, activePresetTitle = hud.presetTitle,
        onSelectPreset = { controller.startNewGame(it.params) }, onDismissPresets = { showPresets = false },
        customConfigItems = customConfigItems, onApplyCustom = controller::applyCustomConfig,
        onDismissCustom = { customConfigItems = null }, showShareDialog = showShareDialog,
        currentGameId = hud.gameId, exportSave = controller::exportSgtp, onImport = controller::importGame,
        onDismissShare = { showShareDialog = false }, showSolveConfirm = showSolveConfirm,
        guidedSolution = hud.guidedSolution, onConfirmSolve = { controller.solveFull(view) },
        onDismissSolve = { showSolveConfirm = false },
    )
}
