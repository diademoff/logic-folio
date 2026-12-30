package com.logicfolio.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.logicfolio.app.theme.FolioMotion
import com.logicfolio.app.theme.FolioShapes
import com.logicfolio.app.theme.LocalFolioFeedback
import com.logicfolio.app.theme.LocalReducedMotion
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Physical ink-pill selector with independent lead and trail edge springs, mid-flight height
 * compression, ink-reveal clipped contrasting text, and smooth auto-centering.
 *
 * Uses two independent [Animatable] edges (`leftEdge`, `rightEdge`) so the pill physically
 * stretches while gliding between tabs and paints the foreground label layer strictly through
 * the moving pill's [clipPath]. Zero recompositions occur during motion.
 */
@Composable
internal fun InkPillRow(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    pillColor: () -> Color,
    modifier: Modifier = Modifier,
    scrollable: Boolean = true,
    pillTestTag: String = "inkPill",
    chipTagPrefix: String? = null,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    inactiveTextColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    activeTextColor: Color = MaterialTheme.colorScheme.onPrimary,
) {
    val reducedMotion = LocalReducedMotion.current
    val view = LocalView.current
    val feedback = LocalFolioFeedback.current
    val scroll: ScrollState? = if (scrollable) rememberScrollState() else null
    var viewportWidth by remember { mutableFloatStateOf(0f) }

    val chipBounds = remember { mutableStateMapOf<Int, Rect>() }
    val leftEdge = remember { Animatable(0f) }
    val rightEdge = remember { Animatable(0f) }
    var initialized by remember { mutableStateOf(false) }

    val safeIndex = selectedIndex.coerceIn(0, (labels.size - 1).coerceAtLeast(0))
    val targetRect = chipBounds[safeIndex]

    LaunchedEffect(safeIndex, targetRect, reducedMotion) {
        val target = targetRect ?: return@LaunchedEffect
        if (!initialized || reducedMotion) {
            initialized = true
            launch { leftEdge.animateTo(target.left, snap()) }
            launch { rightEdge.animateTo(target.right, snap()) }
            return@LaunchedEffect
        }
        val movingRight = target.left > leftEdge.value
        if (movingRight) {
            launch { rightEdge.animateTo(target.right, FolioMotion.pillLead) }
            launch { leftEdge.animateTo(target.left, FolioMotion.pillTrail) }
        } else {
            launch { leftEdge.animateTo(target.left, FolioMotion.pillLead) }
            launch { rightEdge.animateTo(target.right, FolioMotion.pillTrail) }
        }
    }

    if (scroll != null) {
        val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        LaunchedEffect(safeIndex, targetRect, viewportWidth, reducedMotion, isRtl) {
            val b = targetRect ?: return@LaunchedEffect
            if (viewportWidth <= 0f) return@LaunchedEffect
            val revealPad = 12f
            val visLeft = if (isRtl) scroll.maxValue - scroll.value else scroll.value
            val visRight = visLeft + viewportWidth
            if (b.left >= visLeft && b.right <= visRight) return@LaunchedEffect
            val desiredVisLeft = when {
                b.left < visLeft + revealPad -> b.left - revealPad
                b.right > visRight - revealPad -> b.right + revealPad - viewportWidth
                else -> return@LaunchedEffect
            }
            val desired = (if (isRtl) scroll.maxValue - desiredVisLeft else desiredVisLeft)
                .roundToInt()
                .coerceIn(0, scroll.maxValue)
            if (desired == scroll.value) return@LaunchedEffect
            if (reducedMotion) {
                scroll.scrollTo(desired)
            } else {
                scroll.animateScrollTo(desired, spring(dampingRatio = 0.9f, stiffness = 300f))
            }
        }
    }

    val fadeBg = MaterialTheme.colorScheme.background
    val containerMod = modifier
        .fillMaxWidth()
        .onSizeChanged { viewportWidth = it.width.toFloat() }
        .let { base ->
            if (scroll == null) {
                base
            } else {
                base
                    .drawWithCache {
                        val fadeW = 12.dp.toPx()
                        val leftFade = Brush.horizontalGradient(listOf(fadeBg, Color.Transparent), 0f, fadeW)
                        val rightFade = Brush.horizontalGradient(listOf(Color.Transparent, fadeBg), size.width - fadeW, size.width)
                        onDrawWithContent {
                            drawContent()
                            val isRtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
                            val showLeft = if (isRtl) scroll.value < scroll.maxValue - 4 else scroll.value > 4
                            val showRight = if (isRtl) scroll.value > 4 else scroll.value < scroll.maxValue - 4
                            if (showLeft) drawRect(leftFade, Offset.Zero, Size(fadeW, size.height))
                            if (showRight) drawRect(rightFade, Offset(size.width - fadeW, 0f), Size(fadeW, size.height))
                        }
                    }
                    .horizontalScroll(scroll)
            }
        }

    val spacing = if (scrollable) 8.dp else 4.dp
    val chipPadH = if (scrollable) 12.dp else 8.dp
    val chipPadV = 9.dp
    val chipRadius = 12.dp

    Box(modifier = containerMod, contentAlignment = Alignment.CenterStart) {
        Box(modifier = if (scrollable) Modifier else Modifier.fillMaxWidth()) {
            // 1. Background track chips + interactive targets (inactive ink color)
            Row(
                modifier = Modifier
                    .let { if (scrollable) it else it.fillMaxWidth() }
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                labels.forEachIndexed { idx, label ->
                    val isSelected = idx == safeIndex
                    val chipMod = Modifier
                        .let { if (scrollable) it else it.weight(1f) }
                        .let { if (chipTagPrefix != null) it.testTag("$chipTagPrefix$idx") else it }
                        .onPlaced { coords -> chipBounds[idx] = coords.boundsInParent() }
                        .clip(FolioShapes.sm)
                        .drawBehind {
                            drawRoundRect(
                                color = trackColor,
                                cornerRadius = CornerRadius(chipRadius.toPx(), chipRadius.toPx()),
                            )
                        }
                        .selectable(
                            selected = isSelected,
                            role = Role.Tab,
                            onClick = {
                                if (!isSelected) feedback.toggle(view, true)
                                onSelect(idx)
                            },
                        )
                        .heightIn(min = 38.dp)
                        .padding(horizontal = chipPadH, vertical = chipPadV)

                    Box(modifier = chipMod, contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = inactiveTextColor,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = if (scrollable) Modifier.width(IntrinsicSize.Max) else Modifier,
                        )
                    }
                }
            }

            // 2. Physical moving InkPill body (real layout node exposing exact [leftEdge, rightEdge] bounds)
            Box(
                modifier = Modifier.matchParentSize(),
                contentAlignment = AbsoluteAlignment.CenterLeft,
            ) {
                Box(
                    modifier = Modifier
                        .absoluteOffset { IntOffset(leftEdge.value.roundToInt(), 0) }
                        .testTag(pillTestTag)
                        .layout { measurable, constraints ->
                            val l = leftEdge.value
                            val r = rightEdge.value
                            val w = (r - l).roundToInt().coerceAtLeast(0)
                            val h = constraints.maxHeight.coerceAtLeast(0)
                            val placeable = measurable.measure(
                                constraints.copy(minWidth = w, maxWidth = w, minHeight = h, maxHeight = h),
                            )
                            layout(w, h) {
                                placeable.place(0, 0)
                            }
                        }
                        .drawBehind {
                            if (size.width <= 0.5f || size.height <= 0.5f) return@drawBehind
                            val targetW = (chipBounds[safeIndex]?.width ?: size.width).coerceAtLeast(1f)
                            val stretch = ((size.width / targetW) - 1f).coerceIn(0f, 1f)
                            val dy = size.height * 0.04f * stretch
                            val pillH = (size.height - dy * 2f).coerceAtLeast(2f)
                            val rPx = chipRadius.toPx()
                            drawRoundRect(
                                color = pillColor(),
                                topLeft = Offset(0f, dy),
                                size = Size(size.width, pillH),
                                cornerRadius = CornerRadius(rPx, rPx),
                            )
                        },
                )
            }

            // 3. Contrasting foreground ink text layer clipped strictly to the moving pill contour
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .clearAndSetSemantics {}
                    .drawWithCache {
                        val clipBuf = Path()
                        val rPx = chipRadius.toPx()
                        onDrawWithContent {
                            val l = leftEdge.value
                            val r = rightEdge.value
                            if (r - l > 1f) {
                                val targetW = (chipBounds[safeIndex]?.width ?: (r - l)).coerceAtLeast(1f)
                                val stretch = (((r - l) / targetW) - 1f).coerceIn(0f, 1f)
                                val dy = size.height * 0.04f * stretch
                                clipBuf.reset()
                                clipBuf.addRoundRect(
                                    RoundRect(
                                        left = l,
                                        top = dy,
                                        right = r,
                                        bottom = (size.height - dy).coerceAtLeast(dy + 1f),
                                        cornerRadius = CornerRadius(rPx, rPx),
                                    ),
                                )
                                clipPath(clipBuf) {
                                    this@onDrawWithContent.drawContent()
                                }
                            }
                        }
                    },
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                labels.forEachIndexed { _, label ->
                    Box(
                        modifier = Modifier
                            .let { if (scrollable) it else it.weight(1f) }
                            .heightIn(min = 38.dp)
                            .padding(horizontal = chipPadH, vertical = chipPadV),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = activeTextColor,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = if (scrollable) Modifier.width(IntrinsicSize.Max) else Modifier,
                        )
                    }
                }
            }
        }
    }
}
