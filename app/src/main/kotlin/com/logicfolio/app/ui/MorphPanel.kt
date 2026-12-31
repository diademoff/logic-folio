package com.logicfolio.app.ui

import android.graphics.Path
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.activity.compose.PredictiveBackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.logicfolio.app.R
import com.logicfolio.app.theme.FolioMotion
import com.logicfolio.app.theme.FolioShapes
import com.logicfolio.app.theme.LocalFolioFeedback
import com.logicfolio.app.theme.LocalReducedMotion
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt

internal fun buildPlayMenuSections(
    canConfigure: Boolean,
    canRestart: Boolean,
    canSolve: Boolean,
    onNewGame: () -> Unit,
    onRestart: () -> Unit,
    onOpenPresets: () -> Unit,
    onOpenCustom: () -> Unit,
    onOpenShare: () -> Unit,
    onOpenTutorial: () -> Unit,
    onOpenSolve: () -> Unit,
    hasProgress: Boolean = canRestart,
    guided: Boolean = false,
): List<MorphMenuSection> {
    val gameItems = buildList {
        add(
            MorphMenuItem(
                R.string.menu_new_game, FolioGlyph.NEW_GAME,
                confirm = if (hasProgress) Confirmation(R.string.confirm_new_game, R.string.btn_new_puzzle) else null,
                onClick = onNewGame,
            ),
        )
        add(
            MorphMenuItem(
                R.string.menu_restart, FolioGlyph.RESTART, enabled = canRestart,
                confirm = if (hasProgress) Confirmation(R.string.confirm_restart, R.string.btn_reset) else null,
                onClick = onRestart,
            ),
        )
        add(MorphMenuItem(R.string.menu_presets, FolioGlyph.PRESETS, onClick = onOpenPresets))
        if (canConfigure) {
            add(MorphMenuItem(R.string.menu_custom, FolioGlyph.CUSTOM, onClick = onOpenCustom))
        }
    }
    val toolItems = buildList {
        add(MorphMenuItem(R.string.menu_share_import, FolioGlyph.SHARE, onClick = onOpenShare))
        add(MorphMenuItem(R.string.menu_tutorial, FolioGlyph.TUTORIAL, onClick = onOpenTutorial))
        if (canSolve) {
            val message = if (guided) R.string.dialog_solve_guide else R.string.dialog_solve_body
            add(
                MorphMenuItem(
                    R.string.menu_solve, FolioGlyph.SOLVE, accent = true,
                    confirm = Confirmation(message, R.string.btn_reveal_solution),
                    onClick = onOpenSolve,
                ),
            )
        }
    }
    return listOf(
        MorphMenuSection(R.string.daily_play, gameItems),
        MorphMenuSection(R.string.badge_learn, toolItems),
    )
}

internal data class MorphMenuSection(
    @param:StringRes val headerRes: Int,
    val items: List<MorphMenuItem>,
)

internal data class Confirmation(@param:StringRes val message: Int, @param:StringRes val action: Int)

internal data class MorphMenuItem(
    @param:StringRes val labelRes: Int,
    val glyph: FolioGlyph,
    val enabled: Boolean = true,
    val accent: Boolean = false,
    val confirm: Confirmation? = null,
    val onClick: () -> Unit,
)

/**
 * Physical morphing command panel expanding directly from the overflow button anchor in the root
 * overlay tree (zero stock Material DropdownMenu or Popup window). Supports predictive back,
 * cascaded item entrance driven by a single spring progress, and subtle background depth scaling.
 */
@Composable
internal fun MorphPanel(
    visible: Boolean,
    anchor: Rect,
    sections: List<MorphMenuSection>,
    onDismiss: () -> Unit,
    onProgressChanged: (Float) -> Unit = {},
) {
    val reducedMotion = LocalReducedMotion.current
    val view = LocalView.current
    val feedback = LocalFolioFeedback.current
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val progress = remember { Animatable(0f) }

    LaunchedEffect(visible, reducedMotion) {
        if (visible) {
            if (feedback.hapticsEnabled) {
                view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            }
            val spec = if (reducedMotion) snap() else FolioMotion.morphOpen
            progress.animateTo(1f, spec) { onProgressChanged(value) }
            onProgressChanged(1f)
        } else {
            val spec = if (reducedMotion) snap() else FolioMotion.morphClose
            progress.animateTo(0f, spec) { onProgressChanged(value) }
            onProgressChanged(0f)
        }
    }

    val shown by remember { derivedStateOf { progress.value > 0.001f } }
    if (!visible && !shown) return

    var expanded by remember { mutableIntStateOf(0) }
    var sent by remember(visible) { mutableStateOf(false) }
    fun activate(item: MorphMenuItem) {
        if (sent || !visible || !item.enabled) return
        sent = true
        onDismiss()
        item.onClick()
    }

    PredictiveBackHandler { backFlow ->
        val collapse = expanded != 0
        val start = progress.value
        try {
            backFlow.collect { event ->
                if (visible && !collapse && !reducedMotion) {
                    val shrunk = start * (1f - event.progress * 0.35f).coerceIn(0f, 1f)
                    progress.animateTo(shrunk, snap())
                    onProgressChanged(shrunk)
                }
            }
            if (collapse) expanded = 0 else if (visible) onDismiss()
        } catch (cancel: CancellationException) {
            if (visible && !collapse && !reducedMotion) {
                progress.animateTo(1f, FolioMotion.morphOpen) { onProgressChanged(value) }
            }
            throw cancel
        }
    }

    val cornerPx = with(density) { 24.dp.toPx() }
    val safeMarginPx = with(density) { 12.dp.toPx() }
    val anchorW = if (anchor.width > 0f) anchor.width else with(density) { 48.dp.toPx() }
    val anchorH = if (anchor.height > 0f) anchor.height else with(density) { 48.dp.toPx() }

    val panelBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val dismissLabel = stringResource(R.string.btn_close)
    val menuTitle = stringResource(R.string.cd_menu)

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().then(if (visible) Modifier else Modifier.clearAndSetSemantics {}),
        contentAlignment = AbsoluteAlignment.TopLeft,
    ) {
        // Scrim backdrop with draw-phase alpha (zero recompositions)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .semantics {
                    contentDescription = dismissLabel
                    onClick(label = dismissLabel) {
                        onDismiss()
                        true
                    }
                }
                .drawBehind {
                    val a = 0.34f * progress.value.coerceIn(0f, 1f)
                    if (a > 0.001f) drawRect(Color.Black.copy(alpha = a))
                }
                .pointerInput(Unit) { detectTapGestures { onDismiss() } },
        )

        val alignEnd = !isRtl
        val panelWidthDp = minOf((maxWidth - 24.dp).coerceAtLeast(1.dp), if (density.fontScale > 1.3f) 356.dp else 272.dp)
        val panelWidthPx = with(density) { panelWidthDp.toPx() }
        val containerWidthPx = constraints.maxWidth.toFloat()
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val top = with(density) { anchor.top.coerceAtLeast(safeMarginPx).toDp() }
        Column(
            modifier = Modifier
                .absoluteOffset {
                    val rawX = if (alignEnd) {
                        anchor.right - panelWidthPx
                    } else {
                        anchor.left
                    }
                    val maxX = (containerWidthPx - panelWidthPx - safeMarginPx).coerceAtLeast(safeMarginPx)
                    val x = rawX.coerceIn(safeMarginPx, maxX).roundToInt()
                    val y = anchor.top.coerceAtLeast(safeMarginPx).roundToInt()
                    IntOffset(x, y)
                }
                .testTag("morphPanel")
                .width(panelWidthDp)
                .heightIn(max = (maxHeight - top - bottom - 12.dp).coerceAtLeast(48.dp))
                .semantics {
                    paneTitle = menuTitle
                    isTraversalGroup = true
                    dismiss(label = dismissLabel) { onDismiss(); true }
                }
                .graphicsLayer {
                    val p = progress.value
                    transformOrigin = TransformOrigin(if (alignEnd) 1f else 0f, 0f)
                    val s = 0.92f + 0.08f * p
                    scaleX = s
                    scaleY = s
                }
                .drawWithCache {
                    val clip = Path()
                    val startW = anchorW.coerceAtMost(size.width)
                    val startH = anchorH.coerceAtMost(size.height)
                    onDrawWithContent {
                        val t = progress.value.coerceIn(0f, 1f)
                        val w = lerp(startW, size.width, t)
                        val h = lerp(startH, size.height, t)
                        val left = if (alignEnd) size.width - w else 0f
                        clip.rewind()
                        clip.addRoundRect(left, 0f, left + w, h, cornerPx, cornerPx, Path.Direction.CW)
                        val canvas = drawContext.canvas.nativeCanvas
                        val save = canvas.save()
                        canvas.clipPath(clip)
                        drawContent()
                        canvas.restoreToCount(save)
                    }
                }
                .background(panelBg)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 10.dp),
        ) {
            var itemIndex = 0
            sections.forEachIndexed { sIdx, section ->
                if (section.items.isEmpty()) return@forEachIndexed
                if (sIdx > 0) Spacer(Modifier.height(8.dp))
                val headerIndex = itemIndex
                Text(
                    text = stringResource(section.headerRes),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .graphicsLayer {
                            val local = if (reducedMotion) 1f
                            else ((progress.value - 0.18f - headerIndex * 0.045f) / 0.45f).coerceIn(0f, 1f)
                            alpha = local
                            translationY = (1f - local) * -6.dp.toPx()
                        },
                )
                for (item in section.items) {
                    val idx = itemIndex++
                    val fg = when {
                        !item.enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        item.accent -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .graphicsLayer {
                                val local = if (reducedMotion) 1f
                                else ((progress.value - 0.22f - idx * 0.055f) / 0.48f).coerceIn(0f, 1f)
                                alpha = local
                                translationY = (1f - local) * -8.dp.toPx()
                            }
                            .clickable(
                                enabled = item.enabled && visible,
                                role = Role.Button,
                                onClick = {
                                    // A cached draw clip does not limit the row's hit test.
                                    if (!reducedMotion && progress.value <= 0.22f + idx * 0.055f) return@clickable
                                    if (feedback.hapticsEnabled) {
                                        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                            HapticFeedbackConstants.CONFIRM
                                        } else {
                                            HapticFeedbackConstants.CONTEXT_CLICK
                                        }
                                        view.performHapticFeedback(code)
                                    }
                                    if (item.confirm == null) activate(item)
                                    else expanded = if (expanded == item.labelRes) 0 else item.labelRes
                                },
                            )
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FolioIcon(glyph = item.glyph, size = 19.dp, tint = fg)
                        Text(
                            text = stringResource(item.labelRes),
                            style = MaterialTheme.typography.titleMedium,
                            color = fg,
                        )
                    }
                    item.confirm?.let { confirmation ->
                        val open = expanded == item.labelRes
                        InlineConfirmation(
                            confirmation = confirmation,
                            expanded = open,
                            enabled = visible && item.enabled && open,
                            onCancel = { expanded = 0 },
                            onConfirm = { if (expanded == item.labelRes) activate(item) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InlineConfirmation(
    confirmation: Confirmation,
    expanded: Boolean,
    enabled: Boolean,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val reduced = LocalReducedMotion.current
    val transition = remember { MutableTransitionState(false) }
    transition.targetState = expanded
    val show = remember { BringIntoViewRequester() }
    // Scroll after expansion so the last command remains reachable on a short screen.
    LaunchedEffect(transition.isIdle, expanded) {
        if (expanded && transition.isIdle) show.bringIntoView()
    }
    AnimatedVisibility(
        visibleState = transition,
        enter = expandVertically(if (reduced) snap() else spring(0.9f, 560f), expandFrom = Alignment.Top),
        exit = shrinkVertically(if (reduced) snap() else spring(1f, 780f), shrinkTowards = Alignment.Top),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 2.dp)
                .bringIntoViewRequester(show)
                .background(MaterialTheme.colorScheme.surfaceContainerLow, FolioShapes.md)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(confirmation.message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                TextButton(enabled = enabled, onClick = onCancel) { Text(stringResource(R.string.btn_cancel)) }
                TactileKey3D(
                    enabled = enabled,
                    onClick = onConfirm,
                    modifier = Modifier.testTag("confirmCommand"),
                    faceColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    depth = 3.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(stringResource(confirmation.action), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
