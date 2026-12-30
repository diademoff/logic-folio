package com.logicfolio.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.logicfolio.app.R
import com.logicfolio.app.audio.PuzzleSoundEngine
import com.logicfolio.app.board.BoardCameraState
import com.logicfolio.app.board.PuzzleBoardCanvas
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.tutorial.TutorialPhase
import com.logicfolio.app.tutorial.TutorialSessionController
import com.logicfolio.showcase.ShowcaseGame
import com.logicfolio.showcase.TutorialStep

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TutorialScreen(
    showcase: ShowcaseGame,
    isDark: Boolean,
    storage: FolioStorage,
    haptics: PuzzleHapticsEngine,
    sound: PuzzleSoundEngine,
    onBack: () -> Unit,
    onStartPlaying: () -> Unit,
    isCurrent: () -> Boolean = { true },
) {
    val isActive = isCurrent()
    val view = LocalView.current
    val palette = remember(showcase.backendName, isDark) {
        showcase.paletteMapper.resolve(showcase.game, isDark)
    }
    val controller = remember(showcase.backendName) {
        TutorialSessionController(showcase, palette, storage, haptics, sound, isCurrent)
    }
    val camera = remember(showcase.backendName) { BoardCameraState() }

    LaunchedEffect(palette) {
        controller.updatePalette(palette)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(controller, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> controller.onPause()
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

    val step = controller.currentStep
    val keys = remember(controller) {
        controller.keyRequest.labels.filter { !it.needsArrows }
    }
    val inputEnabled = isActive && (controller.phase == TutorialPhase.ASK || controller.phase == TutorialPhase.FREE_FINISH)
    val progress = when (controller.phase) {
        TutorialPhase.COMPLETED -> 1f
        TutorialPhase.EXPLAIN -> (controller.stepIndex + 0.75f) / (controller.totalSteps + 0.25f)
        else -> (controller.stepIndex + 1f) / (controller.totalSteps + 0.25f)
    }

    PuzzleScaffold(
        sideScrollKey = if (controller.phase == TutorialPhase.COMPLETED) controller.totalSteps else controller.stepIndex,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                TutorialHeader(
                    title = stringResource(TextKeyResolver.resolve(showcase.displayTitleKey)),
                    counter = stringResource(
                        R.string.tut_step_counter, controller.stepIndex + 1, controller.totalSteps,
                    ),
                    onBack = onBack,
                    onSkip = onStartPlaying,
                )
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(4.dp)),
                )
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .navigationBarsPadding(),
            ) {
                if (keys.isNotEmpty() && inputEnabled) {
                    KeyStripRow(keys = keys, onPress = { controller.onKeyInput(it, view) })
                }
                if (showcase.hasSecondaryAction || controller.phase == TutorialPhase.FREE_FINISH) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (controller.phase == TutorialPhase.FREE_FINISH) {
                            TactileKey3D(
                                onClick = { controller.undoInFreeFinish(view) },
                                modifier = Modifier.align(Alignment.CenterVertically),
                                enabled = isActive && controller.canUndoFreeFinish,
                                cornerRadius = 13.dp,
                                depth = 3.dp,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Text(stringResource(R.string.btn_undo), style = MaterialTheme.typography.labelLarge)
                            }
                            TactileKey3D(
                                onClick = { controller.resetFreeFinish(view) },
                                enabled = isActive,
                                modifier = Modifier.align(Alignment.CenterVertically),
                                cornerRadius = 13.dp,
                                depth = 3.dp,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Text(stringResource(R.string.btn_reset), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        if (showcase.hasSecondaryAction) {
                            DualSpringModePill(
                                secondarySelected = controller.secondaryMode,
                                primaryLabel = stringResource(TextKeyResolver.resolve(showcase.primaryActionLabelKey)),
                                secondaryLabel = stringResource(TextKeyResolver.resolve(showcase.secondaryActionLabelKey)),
                                onSelect = { controller.secondaryMode = it },
                                enabled = inputEnabled,
                                modifier = Modifier.weight(1f).align(Alignment.CenterVertically),
                            )
                        }
                    }
                }
            }
        },
        aboveBoard = { sideHeight ->
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val hasButton = controller.phase == TutorialPhase.EXPLAIN || controller.phase == TutorialPhase.COMPLETED
                // Grow the 320 dp board target with the text until it fills the width.
                // Budget five lines for the badge, title and instructions, plus padding and gaps.
                val density = LocalDensity.current
                val boardSize = minOf(maxWidth, 320.dp * density.fontScale)
                val lineHeight = MaterialTheme.typography.bodyMedium.lineHeight
                val collapsible = sideHeight == null && controller.phase == TutorialPhase.FREE_FINISH &&
                    maxHeight - boardSize < 68.dp + with(density) { lineHeight.toDp() * 5 }
                // In the side panel, the question scrolls with the keys. Keep the rule button in view.
                val cardHeight = when {
                    collapsible -> maxHeight * 0.85f
                    sideHeight == null -> maxHeight * (if (hasButton) 0.65f else 0.55f)
                    hasButton -> sideHeight
                    else -> null
                }
                SocraticDialogueCard(
                    phase = controller.phase,
                    step = step,
                    nudgeKey = controller.nudgeKey,
                    onAcknowledgeExplain = { controller.acknowledgeExplain(view) },
                    onStartPlaying = onStartPlaying,
                    maxHeight = cardHeight,
                    collapsible = collapsible,
                )
            }
        },
        board = {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                PuzzleBoardCanvas(
                    snapshot = controller.boardSnapshot,
                    backingBitmap = controller.backingBitmap,
                    frameVersion = { controller.frameVersion },
                    boardGeometry = controller.boardGeometry,
                    palette = palette,
                    inputMode = showcase.inputMode,
                    isTerminalState = !isActive || controller.phase == TutorialPhase.COMPLETED,
                    spokenBoard = controller.spokenBoard,
                    unitEffects = controller.unitEffects,
                    spotlightUnits = controller.spotlightUnits,
                    hintHighlight = null,
                    camera = camera,
                    onTap = { gx, gy, sec -> controller.onTap(gx, gy, sec, view) },
                    backendName = showcase.backendName,
                    keyRequest = controller.keyRequest,
                    onKeyInput = { controller.onKeyInput(it, view) },
                    spokenInputEnabled = inputEnabled,
                    onSpokenAction = { x, y, button -> controller.onSpokenAction(x, y, button, view) },
                    onBeginStroke = { dx, dy, mx, my -> controller.onBeginStroke(dx, dy, mx, my, view) },
                    onDragStep = { _, _, tx, ty -> controller.onDragStep(tx, ty) },
                    onCommitStroke = { x, y -> controller.onCommitStroke(x, y, view) },
                    onCancelStroke = { controller.onCancelStroke() },
                    gestureCoach = controller.activeGestureCoach,
                    onViewportChanged = controller::updateViewportSize,
                )
                VictoryConfettiOverlay(triggerKey = if (controller.phase == TutorialPhase.COMPLETED) 1 else 0)
            }
        },
    )
}

@Composable
private fun TutorialHeader(title: String, counter: String, onBack: () -> Unit, onSkip: () -> Unit) {
    Layout(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
        content = {
            QuietGlyphButton(
                glyph = FolioGlyph.BACK,
                accessibilityLabel = stringResource(R.string.cd_back),
                onClick = onBack,
            )
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(counter, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            TextButton(onClick = onSkip) { Text(stringResource(R.string.btn_skip)) }
        },
    ) { (backButton, titleText, counterText, skipButton), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val back = backButton.measure(loose)
        val skip = skipButton.measure(loose)
        val width = constraints.maxWidth
        val gap = 14.dp.roundToPx()
        val start = back.width + gap
        val inline = (width - start - skip.width - gap).coerceAtLeast(0)
        val nameWidth = titleText.maxIntrinsicWidth(Constraints.Infinity)
        val fullTitle = nameWidth > width - start
        val stacked = nameWidth > inline || counterText.maxIntrinsicWidth(Constraints.Infinity) > inline
        val titleWidth = when {
            fullTitle -> width
            stacked -> width - start
            else -> inline
        }
        val counterWidth = when {
            fullTitle -> (width - back.width - skip.width).coerceAtLeast(0)
            stacked -> (width - skip.width - gap).coerceAtLeast(0)
            else -> inline
        }
        val name = titleText.measure(loose.copy(maxWidth = titleWidth))
        val step = counterText.measure(loose.copy(maxWidth = counterWidth))
        if (fullTitle) {
            // Keep the controls together and give a long game name the full row below them.
            val row = maxOf(back.height, step.height, skip.height)
            layout(width, row + name.height) {
                back.placeRelative(0, (row - back.height) / 2)
                step.placeRelative(back.width + (counterWidth - step.width) / 2, (row - step.height) / 2)
                skip.placeRelative(width - skip.width, (row - skip.height) / 2)
                name.placeRelative(0, row)
            }
        } else if (stacked) {
            val top = maxOf(back.height, name.height)
            val bottom = maxOf(skip.height, step.height)
            layout(width, top + bottom) {
                back.placeRelative(0, (top - back.height) / 2)
                name.placeRelative(start, (top - name.height) / 2)
                step.placeRelative(minOf(start, counterWidth - step.width), top + (bottom - step.height) / 2)
                skip.placeRelative(width - skip.width, top + (bottom - skip.height) / 2)
            }
        } else {
            val height = maxOf(back.height, name.height + step.height, skip.height)
            val textTop = (height - name.height - step.height) / 2
            layout(width, height) {
                back.placeRelative(0, (height - back.height) / 2)
                name.placeRelative(start, textTop)
                step.placeRelative(start, textTop + name.height)
                skip.placeRelative(width - skip.width, (height - skip.height) / 2)
            }
        }
    }
}

@Composable
private fun SocraticDialogueCard(
    phase: TutorialPhase,
    step: TutorialStep,
    nudgeKey: com.logicfolio.showcase.TextKey?,
    onAcknowledgeExplain: () -> Unit,
    onStartPlaying: () -> Unit,
    maxHeight: Dp?,
    collapsible: Boolean,
) {
    val cardColor = when (phase) {
        TutorialPhase.COMPLETED -> MaterialTheme.colorScheme.tertiaryContainer
        TutorialPhase.EXPLAIN -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val frame = if (maxHeight == null) Modifier else Modifier.heightIn(max = maxHeight)
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cardColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = frame.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        AnimatedContent(
            targetState = Triple(phase, step.titleKey, nudgeKey),
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
            label = "socraticCard",
        ) { (curPhase, _, curNudge) ->
            if (collapsible && curPhase == TutorialPhase.FREE_FINISH) {
                FreeFinishInstructions(step)
                return@AnimatedContent
            }
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val textModifier = if (maxHeight == null) Modifier else {
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                }
                Column(
                    modifier = textModifier,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (curPhase) {
                        TutorialPhase.COMPLETED -> {
                            Text(
                                text = stringResource(R.string.tut_done_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                            Text(
                                text = stringResource(R.string.tut_done_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                        TutorialPhase.EXPLAIN -> {
                            Text(
                                text = stringResource(R.string.tut_badge_rule),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            val ruleKey = step.explainKey ?: step.bodyKey
                            Text(
                                text = stringResource(TextKeyResolver.resolve(ruleKey)),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                        TutorialPhase.ASK, TutorialPhase.FREE_FINISH -> {
                            Text(
                                text = if (curPhase == TutorialPhase.FREE_FINISH) {
                                    stringResource(R.string.tut_free_finish_badge)
                                } else {
                                    stringResource(R.string.tut_badge_question)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = stringResource(TextKeyResolver.resolve(step.titleKey)),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(TextKeyResolver.resolve(step.bodyKey)),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            curNudge?.let { key ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        text = stringResource(TextKeyResolver.resolve(key)),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (curPhase == TutorialPhase.EXPLAIN || curPhase == TutorialPhase.COMPLETED) {
                    val explain = curPhase == TutorialPhase.EXPLAIN
                    TactileKey3D(
                        onClick = if (explain) onAcknowledgeExplain else onStartPlaying,
                        faceColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        cornerRadius = 14.dp,
                        depth = 3.5.dp,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = stringResource(if (explain) R.string.tut_btn_got_it else R.string.btn_start_playing),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FreeFinishInstructions(step: TutorialStep) {
    var reading by remember(step) { mutableStateOf(false) }
    val title = stringResource(TextKeyResolver.resolve(step.titleKey))
    Row(
        modifier = Modifier.fillMaxWidth()
            .clickable(role = Role.Button) { reading = true }
            .semantics {
                expand {
                    reading = true
                    true
                }
            }
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.tut_free_finish_badge),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
        ExposedDropdownMenuDefaults.TrailingIcon(expanded = reading)
    }
    if (reading) {
        AlertDialog(
            onDismissRequest = { reading = false },
            title = { Text(title, style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    stringResource(TextKeyResolver.resolve(step.bodyKey)),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = { reading = false }) { Text(stringResource(R.string.btn_close)) }
            },
        )
    }
}
