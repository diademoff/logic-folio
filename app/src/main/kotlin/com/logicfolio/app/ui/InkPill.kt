package com.logicfolio.app.ui

import android.graphics.Path
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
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
import com.logicfolio.app.theme.LocalFolioFeedback
import com.logicfolio.app.theme.LocalReducedMotion
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private val chipRadius = 12.dp
private val hitInset = 5.dp

private class InkMotion {
    var left by mutableFloatStateOf(0f)
    var right by mutableFloatStateOf(0f)
    var held by mutableStateOf(false)
    var dragging by mutableStateOf(false)
    // A whole drag can begin and end before the next composition.
    var landing by mutableIntStateOf(0)
    var initialized = false

    fun inset(height: Float, targetWidth: Float, pad: Float, lift: Float): Float {
        val stretch = ((right - left) / targetWidth.coerceAtLeast(1f) - 1f).coerceIn(0f, 1f)
        return pad * (1f - 0.6f * lift) + (height - 2f * pad) * 0.04f * stretch
    }
}

/** Drag the visible pill directly. Starting on other chips leaves the row free to scroll. */
private fun Modifier.dragInk(
    motion: InkMotion,
    bounds: Map<Int, Rect>,
    count: Int,
    scrollable: Boolean,
    onSelect: (Int) -> Unit,
): Modifier = pointerInput(motion, count, scrollable) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val start = down.position
        if (!motion.initialized || (scrollable && start.x !in motion.left..motion.right)) {
            return@awaitEachGesture
        }
        motion.held = true
        var anchor = 0f
        var width = 0f
        try {
            while (true) {
                val change = awaitPointerEvent().changes.singleOrNull() ?: break
                if (change.id != down.id || change.isConsumed) break
                val point = change.position
                if (!motion.dragging) {
                    if (!change.pressed) break
                    val delta = point - start
                    if (delta.getDistance() < viewConfiguration.touchSlop) continue
                    if (abs(delta.y) > abs(delta.x)) break
                    // A swipe away from the first or last item can only scroll the strip.
                    if (scrollable && delta.x < 0f && motion.left <= 0.5f) break
                    if (scrollable && delta.x > 0f && motion.right >= size.width - 0.5f) break
                    width = (motion.right - motion.left).coerceIn(0f, size.width.toFloat())
                    anchor = if (scrollable) start.x - motion.left else width / 2f
                    motion.dragging = true
                }
                change.consume()
                motion.left = (point.x - anchor).coerceIn(0f, size.width - width)
                motion.right = motion.left + width
                if (!change.pressed) {
                    if (point.y !in 0f..size.height.toFloat()) break
                    var nearest = -1
                    var distance = Float.MAX_VALUE
                    for (i in 0 until count) {
                        val rect = bounds[i] ?: continue
                        val d = abs(point.x - point.x.coerceIn(rect.left, rect.right))
                        if (d < distance) {
                            nearest = i
                            distance = d
                        }
                    }
                    if (nearest >= 0) onSelect(nearest)
                    break
                }
            }
        } finally {
            motion.held = false
            if (motion.dragging) {
                motion.dragging = false
                motion.landing++
            }
        }
    }
}

/** Both label layers share one layout. Only the moving contour exposes the contrasting ink. */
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
    val scroll = if (scrollable) rememberScrollState() else null
    val chipBounds = remember { mutableStateMapOf<Int, Rect>() }
    val motion = remember { InkMotion() }
    val safeIndex = selectedIndex.coerceIn(0, labels.lastIndex.coerceAtLeast(0))
    val targetRect = chipBounds[safeIndex]
    val select = rememberUpdatedState { index: Int ->
        if (index != safeIndex) feedback.toggle(view, true)
        onSelect(index)
    }
    val lift by animateFloatAsState(
        targetValue = if (motion.held && !reducedMotion) 1f else 0f,
        animationSpec = when {
            reducedMotion -> snap()
            motion.held -> spring(dampingRatio = 0.55f, stiffness = 420f)
            else -> spring(dampingRatio = 0.70f, stiffness = 300f)
        },
        label = "inkLift",
    )

    LaunchedEffect(safeIndex, targetRect, reducedMotion, motion.dragging, motion.landing) {
        val target = targetRect ?: return@LaunchedEffect
        if (motion.dragging) return@LaunchedEffect
        if (!motion.initialized || reducedMotion) {
            motion.initialized = true
            motion.left = target.left
            motion.right = target.right
            return@LaunchedEffect
        }
        val movingRight = target.left > motion.left
        launch {
            val spec = if (movingRight) FolioMotion.pillTrail else FolioMotion.pillLead
            Animatable(motion.left).animateTo(target.left, spec) {
                if (!motion.dragging) motion.left = value
            }
        }
        launch {
            val spec = if (movingRight) FolioMotion.pillLead else FolioMotion.pillTrail
            Animatable(motion.right).animateTo(target.right, spec) {
                if (!motion.dragging) motion.right = value
            }
        }
    }

    if (scroll != null) {
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val margin = with(LocalDensity.current) { 12.dp.toPx() }
        // A collapsing header resizes this viewport every frame. Wait for its final width.
        LaunchedEffect(targetRect, reducedMotion, rtl, motion.held, margin) {
            val target = targetRect ?: return@LaunchedEffect
            if (motion.held) return@LaunchedEffect
            var first = true
            snapshotFlow { scroll.viewportSize }.collectLatest { width ->
                if (width <= 0) return@collectLatest
                if (!first) delay(80L)
                first = false
                // Reveal a clipped choice without shifting a row the user can already read.
                val start = if (rtl) scroll.maxValue - scroll.value else scroll.value
                val x = when {
                    target.width + 2 * margin > width -> target.center.x - width * 0.5f
                    target.left < start -> target.left - margin
                    target.right > start + width -> target.right + margin - width
                    else -> return@collectLatest
                }
                val desired = (if (rtl) scroll.maxValue - x else x).roundToInt().coerceIn(0, scroll.maxValue)
                if (desired != scroll.value) {
                    if (reducedMotion) scroll.scrollTo(desired)
                    else scroll.animateScrollTo(desired, spring(dampingRatio = 0.9f, stiffness = 300f))
                }
            }
        }
    }

    val fadeBg = MaterialTheme.colorScheme.background
    val containerMod = modifier.fillMaxWidth().let { base ->
        if (scroll == null) base else base
            .drawWithCache {
                val width = 12.dp.toPx()
                val clear = fadeBg.copy(alpha = 0f)
                val left = Brush.horizontalGradient(listOf(fadeBg, clear), 0f, width)
                val right = Brush.horizontalGradient(listOf(clear, fadeBg), size.width - width, size.width)
                val area = Size(width, size.height)
                val end = Offset(size.width - width, 0f)
                onDrawWithContent {
                    drawContent()
                    val rtl = layoutDirection == LayoutDirection.Rtl
                    val startAlpha = (scroll.value / width).coerceIn(0f, 1f)
                    val endAlpha = ((scroll.maxValue - scroll.value) / width).coerceIn(0f, 1f)
                    val a = if (rtl) endAlpha else startAlpha
                    val b = if (rtl) startAlpha else endAlpha
                    if (a > 0f) drawRect(left, Offset.Zero, area, alpha = a)
                    if (b > 0f) drawRect(right, end, area, alpha = b)
                }
            }
            .horizontalScroll(scroll)
    }

    val spacing = if (scrollable) 8.dp else 4.dp
    val sidePadding = when {
        scrollable -> 12.dp
        LocalDensity.current.fontScale > 1.3f -> 2.dp
        else -> 8.dp
    }
    val body = Modifier
        .heightIn(min = 48.dp)
        .widthIn(min = 48.dp)
        .padding(vertical = hitInset)
        .heightIn(min = 38.dp)
        .padding(horizontal = sidePadding, vertical = 9.dp)
    val labelStyle = MaterialTheme.typography.labelLarge
    val widthMod = if (scrollable) Modifier.width(IntrinsicSize.Max) else Modifier
    val rowWidth = if (scrollable) Modifier else Modifier.fillMaxWidth()

    Box(modifier = containerMod, contentAlignment = Alignment.CenterStart) {
        Box(modifier = rowWidth) {
            Row(
                modifier = rowWidth
                    .selectableGroup()
                    .dragInk(motion, chipBounds, labels.size, scrollable) { select.value(it) },
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                labels.forEachIndexed { idx, label ->
                    val chipMod = Modifier
                        .let { if (scrollable) it else it.weight(1f) }
                        .let { if (chipTagPrefix != null) it.testTag("$chipTagPrefix$idx") else it }
                        .onPlaced { coords -> chipBounds[idx] = coords.boundsInParent() }
                        .selectable(
                            selected = idx == safeIndex,
                            role = Role.Tab,
                            onClick = { select.value(idx) },
                        )
                        .drawBehind {
                            val inset = hitInset.toPx()
                            drawRoundRect(
                                color = trackColor,
                                topLeft = Offset(0f, inset),
                                size = Size(size.width, size.height - 2f * inset),
                                cornerRadius = CornerRadius(chipRadius.toPx()),
                            )
                        }
                        .then(body)
                    Box(modifier = chipMod, contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = labelStyle,
                            color = inactiveTextColor,
                            textAlign = TextAlign.Center,
                            modifier = widthMod,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier.matchParentSize(),
                contentAlignment = AbsoluteAlignment.CenterLeft,
            ) {
                Box(
                    modifier = Modifier
                        .absoluteOffset { IntOffset(motion.left.roundToInt(), 0) }
                        .testTag(pillTestTag)
                        .layout { measurable, constraints ->
                            val w = (motion.right - motion.left).roundToInt().coerceAtLeast(0)
                            val h = constraints.maxHeight
                            val placeable = measurable.measure(
                                constraints.copy(minWidth = w, maxWidth = w, minHeight = h, maxHeight = h),
                            )
                            layout(w, h) { placeable.place(0, 0) }
                        }
                        .drawBehind {
                            if (size.width <= 0.5f || size.height <= 0.5f) return@drawBehind
                            val inset = motion.inset(size.height, targetRect?.width ?: size.width, hitInset.toPx(), lift)
                            drawRoundRect(
                                color = pillColor(),
                                topLeft = Offset(0f, inset),
                                size = Size(size.width, size.height - 2f * inset),
                                cornerRadius = CornerRadius(chipRadius.toPx()),
                            )
                        },
                )
            }

            Row(
                modifier = Modifier
                    .matchParentSize()
                    .clearAndSetSemantics {}
                    .drawWithCache {
                        val clip = Path()
                        val radius = chipRadius.toPx()
                        val pad = hitInset.toPx()
                        onDrawWithContent {
                            if (motion.right - motion.left > 1f) {
                                val inset = motion.inset(size.height, targetRect?.width ?: size.width, pad, lift)
                                clip.rewind()
                                clip.addRoundRect(
                                    motion.left, inset, motion.right, size.height - inset,
                                    radius, radius, Path.Direction.CW,
                                )
                                val canvas = drawContext.canvas.nativeCanvas
                                val saved = canvas.save()
                                canvas.clipPath(clip)
                                drawContent()
                                canvas.restoreToCount(saved)
                            }
                        }
                    },
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                labels.forEach { label ->
                    Box(
                        modifier = Modifier.let { if (scrollable) it else it.weight(1f) }.then(body),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = labelStyle,
                            color = activeTextColor,
                            textAlign = TextAlign.Center,
                            modifier = widthMod,
                        )
                    }
                }
            }
        }
    }
}
