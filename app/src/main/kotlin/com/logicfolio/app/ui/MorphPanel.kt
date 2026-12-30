package com.logicfolio.app.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.activity.compose.PredictiveBackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.logicfolio.app.R
import com.logicfolio.app.theme.FolioMotion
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
): List<MorphMenuSection> {
    val gameItems = buildList {
        add(MorphMenuItem(R.string.menu_new_game, FolioGlyph.NEW_GAME, onClick = onNewGame))
        add(MorphMenuItem(R.string.menu_restart, FolioGlyph.RESTART, enabled = canRestart, onClick = onRestart))
        add(MorphMenuItem(R.string.menu_presets, FolioGlyph.PRESETS, onClick = onOpenPresets))
        if (canConfigure) {
            add(MorphMenuItem(R.string.menu_custom, FolioGlyph.CUSTOM, onClick = onOpenCustom))
        }
    }
    val toolItems = buildList {
        add(MorphMenuItem(R.string.menu_share_import, FolioGlyph.SHARE, onClick = onOpenShare))
        add(MorphMenuItem(R.string.menu_tutorial, FolioGlyph.TUTORIAL, onClick = onOpenTutorial))
        if (canSolve) {
            add(MorphMenuItem(R.string.menu_solve, FolioGlyph.SOLVE, accent = true, onClick = onOpenSolve))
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

internal data class MorphMenuItem(
    @param:StringRes val labelRes: Int,
    val glyph: FolioGlyph,
    val enabled: Boolean = true,
    val accent: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * Animated rounded-rect clip expanding smoothly from the anchor button geometry to the full
 * panel bounds so panel text never stretches or blurs during expansion. Zero idle allocs.
 */
internal class RevealShape(
    private val progress: Float,
    private val anchorWidthPx: Float,
    private val anchorHeightPx: Float,
    private val cornerRadiusPx: Float,
    private val alignEnd: Boolean,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val t = progress.coerceIn(0f, 1f)
        val w = lerp(anchorWidthPx.coerceAtLeast(1f).coerceAtMost(size.width), size.width, t)
        val h = lerp(anchorHeightPx.coerceAtLeast(1f).coerceAtMost(size.height), size.height, t)
        val left = if (alignEnd) (size.width - w).coerceAtLeast(0f) else 0f
        val r = CornerRadius(cornerRadiusPx, cornerRadiusPx)
        return Outline.Rounded(RoundRect(left = left, top = 0f, right = left + w, bottom = h, cornerRadius = r))
    }
}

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

    PredictiveBackHandler(enabled = visible) { backFlow ->
        try {
            backFlow.collect { event ->
                val shrunk = (1f - event.progress * 0.35f).coerceIn(0f, 1f)
                progress.animateTo(shrunk, snap())
                onProgressChanged(shrunk)
            }
            onDismiss()
        } catch (cancel: CancellationException) {
            val spec = if (reducedMotion) snap() else FolioMotion.morphOpen
            progress.animateTo(1f, spec) { onProgressChanged(value) }
            throw cancel
        }
    }

    val panelWidthDp = 248.dp
    val panelWidthPx = with(density) { panelWidthDp.toPx() }
    val cornerPx = with(density) { 24.dp.toPx() }
    val safeMarginPx = with(density) { 12.dp.toPx() }
    val anchorW = if (anchor.width > 0f) anchor.width else with(density) { 48.dp.toPx() }
    val anchorH = if (anchor.height > 0f) anchor.height else with(density) { 48.dp.toPx() }

    val panelBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val dismissLabel = stringResource(R.string.btn_close)
    var containerWidthPx by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerWidthPx = it.width.toFloat() },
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
        Column(
            modifier = Modifier
                .absoluteOffset {
                    val rawX = if (alignEnd) {
                        anchor.right - panelWidthPx
                    } else {
                        anchor.left
                    }
                    val maxX = if (containerWidthPx > 0f) {
                        (containerWidthPx - panelWidthPx - safeMarginPx).coerceAtLeast(safeMarginPx)
                    } else {
                        Float.MAX_VALUE
                    }
                    val x = rawX.coerceIn(safeMarginPx, maxX).roundToInt()
                    val y = anchor.top.coerceAtLeast(safeMarginPx).roundToInt()
                    IntOffset(x, y)
                }
                .testTag("morphPanel")
                .width(panelWidthDp)
                .graphicsLayer {
                    val p = progress.value
                    val t = p.coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(if (alignEnd) 1f else 0f, 0f)
                    val s = 0.92f + 0.08f * p
                    scaleX = s
                    scaleY = s
                    clip = true
                    shape = RevealShape(t, anchorW, anchorH, cornerPx, alignEnd)
                }
                .background(panelBg)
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
                                enabled = item.enabled,
                                role = Role.Button,
                                onClick = {
                                    if (feedback.hapticsEnabled) {
                                        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                            HapticFeedbackConstants.CONFIRM
                                        } else {
                                            HapticFeedbackConstants.CONTEXT_CLICK
                                        }
                                        view.performHapticFeedback(code)
                                    }
                                    onDismiss()
                                    item.onClick()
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
                }
            }
        }
    }
}
