package com.logicfolio.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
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
import com.logicfolio.app.theme.FolioMotion
import com.logicfolio.showcase.ShowcaseGame
import name.boyle.chris.sgtpuzzles.engine.ConfigItem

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
    var showPresets by remember { mutableStateOf(false) }
    var customConfigItems by remember { mutableStateOf<List<ConfigItem>?>(null) }
    var showShareDialog by remember { mutableStateOf(false) }
    var showSolveConfirm by remember { mutableStateOf(false) }

    val hud = controller.hud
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

    BackHandler(enabled = isActive) {
        when {
            hud.isGenerating -> cancelOrLeave()
            hud.hintMessage != null -> controller.dismissHint()
            else -> leave()
        }
    }

    PuzzleScaffold(
        topBar = {
            PlayTopBar(
                title = stringResource(TextKeyResolver.resolve(showcase.displayTitleKey)),
                presetLabel = if (hud.isDaily) stringResource(R.string.daily_title) else hud.presetTitle,
                elapsedSeconds = hud.elapsedSeconds,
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
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .navigationBarsPadding(),
            ) {
                val keys = hud.keyRequest?.labels.orEmpty().filter { !it.needsArrows }
                if (keys.isNotEmpty() && hud.status == 0 && !hud.isGenerating) {
                    KeyStripRow(keys = keys, onPress = { btn -> controller.onKeyInput(btn, view) })
                }
                PlayBottomBar(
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
                )
            }
        },
        aboveBoard = { sideHeight ->
            val animatedProgress by animateFloatAsState(
                targetValue = hud.progress.coerceIn(0f, 1f),
                animationSpec = FolioMotion.snappyTile,
                label = "solveProgress",
            )
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            )
            if (hud.statusText.isNotBlank() || hud.hintMessage != null || hud.errorBanner != null) {
                Text(
                    text = hud.errorBanner ?: hud.hintMessage?.let {
                        LocalResources.current.hintLabel(it, showcase.backendName)
                    } ?: hud.statusText,
                    style = MaterialTheme.typography.labelLarge,
                    color = when {
                        hud.errorBanner != null -> MaterialTheme.colorScheme.error
                        hud.hintMessage != null -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = if (sideHeight == null) 2 else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }
        },
        belowBoard = {
            AnimatedVisibility(
                visible = hud.status != 0 && !hud.isGenerating,
                enter = slideInVertically(spring(dampingRatio = 0.62f, stiffness = 360f)) { it / 2 } + fadeIn(),
                exit = slideOutVertically { it / 2 } + fadeOut(),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                TerminalBanner(
                    won = hud.status == 1,
                    mineTriggered = hud.mineTriggered,
                    solutionShown = hud.solutionShown,
                    canUndo = hud.canUndo,
                    elapsedSeconds = hud.elapsedSeconds,
                    onNewGame = controller::newWithCurrentRules,
                    onUndo = { controller.undo(view) },
                )
            }
        },
        sideScrollKey = if (hud.hintMessage != null || hud.errorBanner != null) 2 else hud.status,
    ) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            PuzzleBoardCanvas(
                snapshot = controller.boardSnapshot,
                backingBitmap = controller.backingBitmap,
                frameVersion = { controller.frameVersion },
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
            )

            androidx.compose.animation.AnimatedVisibility(
                visible = camera.isZoomed && !hud.isGenerating,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(14.dp),
            ) {
                TactileGlyphKey3D(
                    glyph = FolioGlyph.FIT_ZOOM,
                    accessibilityLabel = stringResource(R.string.cd_reset_zoom),
                    onClick = {
                        camera.fitTo(camera.viewport, controller.boardGeometry.width, controller.boardGeometry.height)
                    },
                )
            }

            if (hud.isGenerating) {
                Surface(
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(14.dp))
                        Text(stringResource(R.string.generating_board), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = ::cancelOrLeave) { Text(stringResource(R.string.btn_cancel)) }
                    }
                }
            }

            VictoryConfettiOverlay(triggerKey = hud.winTrigger)
        }
    }

    if (showPresets) {
        PresetPickerSheet(
            presets = controller.presets,
            activeTitle = hud.presetTitle,
            onSelect = { controller.startNewGame(it.params) },
            onDismiss = { showPresets = false },
        )
    }

    customConfigItems?.let { items ->
        CustomConfigDialog(
            initialItems = items,
            onApply = controller::applyCustomConfig,
            onDismiss = { customConfigItems = null },
        )
    }

    if (showShareDialog) {
        ShareImportDialog(
            currentGameId = hud.gameId,
            exportSave = controller::exportSgtp,
            onImport = controller::importGame,
            onDismiss = { showShareDialog = false },
        )
    }

    if (showSolveConfirm) {
        SolveConfirmDialog(
            onConfirm = { controller.solveFull(view) },
            guided = hud.guidedSolution,
            onDismiss = { showSolveConfirm = false },
        )
    }
}
