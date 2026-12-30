package com.logicfolio.app.ui

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.logicfolio.app.motion.LocalLightRig
import com.logicfolio.app.theme.FolioMotion
import com.logicfolio.app.theme.FolioShapes
import com.logicfolio.app.theme.LocalDarkFraction
import com.logicfolio.app.theme.LocalFolioFeedback
import com.logicfolio.app.theme.LocalReducedMotion
import com.logicfolio.app.theme.ThemeMode
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** 3D ceramic keycap on Compose clickable + AGSL gyro-lit bevel shader (zero recompositions on press). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TactileKey3D(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    faceColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    cornerRadius: Dp = 14.dp,
    depth: Dp = 4.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    accessibilityLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val view = LocalView.current
    val feedback by rememberUpdatedState(LocalFolioFeedback.current)
    val reducedMotion = LocalReducedMotion.current
    val darkFraction = LocalDarkFraction.current.value
    val allowAgsl = resolveGlassTier(override = LocalGlassTierOverride.current) == GlassTier.T_A
    val lightRig = LocalLightRig.current

    val interaction = remember { MutableInteractionSource() }
    val pressAnim = remember { Animatable(0f) }

    LaunchedEffect(interaction, reducedMotion) {
        interaction.interactions.collect { inter ->
            when (inter) {
                is PressInteraction.Press -> {
                    feedback.keyDown(view)
                    if (reducedMotion) pressAnim.snapTo(1f)
                    else launch { pressAnim.animateTo(1f, FolioMotion.press) }
                }
                is PressInteraction.Release -> {
                    feedback.keyUp()
                    if (reducedMotion) pressAnim.snapTo(0f)
                    else launch { pressAnim.animateTo(0f, spring(dampingRatio = 0.56f, stiffness = 900f)) }
                }
                is PressInteraction.Cancel -> {
                    if (reducedMotion) pressAnim.snapTo(0f)
                    else launch { pressAnim.animateTo(0f, FolioMotion.press) }
                }
            }
        }
    }

    val ledgeColor = lerp(faceColor, Color.Black, 0.24f + 0.28f * darkFraction)
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val canonicalCorner = FolioShapes.canonicalRadius(cornerRadius)
    val shape = FolioShapes.byRadius(canonicalCorner)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics { if (accessibilityLabel != null) contentDescription = accessibilityLabel }
            .graphicsLayer { alpha = if (enabled) 1f else 0.44f }
            .clip(shape)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .drawBehind {
                val p = pressAnim.value.coerceIn(0f, 1.1f)
                val depthPx = depth.toPx()
                val travelPx = depthPx * 0.88f * p
                val rPx = canonicalCorner.toPx()
                val faceH = (size.height - depthPx).coerceAtLeast(4f)
                AgslCeramicKeyMaterial.drawSquircleLedge(
                    scope = this,
                    size = Size(size.width, faceH),
                    topLeft = Offset(0f, depthPx),
                    cornerRadiusPx = rPx,
                    color = ledgeColor,
                )
                AgslCeramicKeyMaterial.drawKeycapFace(
                    scope = this,
                    size = Size(size.width, faceH),
                    topLeft = Offset(0f, travelPx),
                    cornerRadiusPx = rPx,
                    faceColor = faceColor,
                    darkFraction = darkFraction,
                    pressFraction = p,
                    lightRig = lightRig,
                    borderColor = borderColor,
                    allowAgsl = allowAgsl,
                )
            }
            .padding(bottom = depth)
            .graphicsLayer {
                translationY = depth.toPx() * 0.88f * pressAnim.value
            }
            .padding(contentPadding),
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}

/** 3D ceramic icon keycap with draw-phase glyph reaction (Undo/Redo twist, Hint/Settings pop). */
@Composable
fun TactileGlyphKey3D(
    glyph: FolioGlyph,
    accessibilityLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    faceColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    onLongClick: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val reducedMotion = LocalReducedMotion.current
    val twist = remember { Animatable(0f) }
    val pop = remember { Animatable(1f) }

    TactileKey3D(
        onClick = {
            if (!reducedMotion) {
                scope.launch {
                    val angle = when (glyph) {
                        FolioGlyph.UNDO -> -34f
                        FolioGlyph.REDO -> 34f
                        FolioGlyph.FIT_ZOOM -> 18f
                        else -> 0f
                    }
                    if (angle != 0f) {
                        twist.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.48f, stiffness = 420f),
                            initialVelocity = angle * 16f,
                        )
                    } else {
                        pop.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.45f, stiffness = 480f),
                            initialVelocity = 3.8f,
                        )
                    }
                }
            }
            onClick()
        },
        enabled = enabled,
        faceColor = faceColor,
        contentColor = contentColor,
        cornerRadius = 14.dp,
        depth = 3.5.dp,
        contentPadding = PaddingValues(11.dp),
        accessibilityLabel = accessibilityLabel,
        onLongClick = onLongClick,
        modifier = modifier,
    ) {
        FolioIcon(
            glyph = glyph,
            size = 21.dp,
            tint = contentColor,
            modifier = Modifier.graphicsLayer {
                rotationZ = twist.value
                scaleX = pop.value
                scaleY = pop.value
            },
        )
    }
}

/**
 * Quiet flat tonal icon button for top headers (zero 3D ledge so ceramic depth stays
 * reserved for gameplay tiles and primary bottom controls). Keeps crisp press scale & click.
 */
@Composable
fun QuietGlyphButton(
    glyph: FolioGlyph,
    accessibilityLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    transparentSurface: Boolean = false,
) {
    val view = LocalView.current
    val feedback by rememberUpdatedState(LocalFolioFeedback.current)
    val reducedMotion = LocalReducedMotion.current
    val interaction = remember { MutableInteractionSource() }
    val scaleAnim = remember { Animatable(1f) }
    LaunchedEffect(interaction, reducedMotion) {
        interaction.interactions.collect { inter ->
            when (inter) {
                is PressInteraction.Press -> {
                    feedback.keyDown(view)
                    if (reducedMotion) scaleAnim.snapTo(0.92f)
                    else launch { scaleAnim.animateTo(0.90f, FolioMotion.press) }
                }
                is PressInteraction.Release -> {
                    feedback.keyUp()
                    if (reducedMotion) scaleAnim.snapTo(1f)
                    else launch { scaleAnim.animateTo(1f, spring(dampingRatio = 0.60f, stiffness = 700f)) }
                }
                is PressInteraction.Cancel -> {
                    if (reducedMotion) scaleAnim.snapTo(1f)
                    else launch { scaleAnim.animateTo(1f, FolioMotion.press) }
                }
            }
        }
    }
    val surfaceModifier = if (transparentSurface) {
        Modifier
    } else {
        Modifier
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), FolioShapes.sm)
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics { contentDescription = accessibilityLabel }
            .graphicsLayer { scaleX = scaleAnim.value; scaleY = scaleAnim.value }
            .clip(FolioShapes.sm)
            .then(surfaceModifier)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(11.dp),
    ) {
        FolioIcon(glyph = glyph, size = 20.dp, tint = tint)
    }
}

/**
 * Continuous 3-detent Teenage Engineering physical theme slider: `LIGHT | SYSTEM | DARK`.
 * Supports both smooth horizontal finger dragging with detent haptic/sound clicks + rubber-band
 * edge resistance AND single-tap selection. Never discards `ThemeMode.SYSTEM`.
 */
@Composable
fun ThemeDetentSlider(
    mode: ThemeMode,
    labels: List<String>,
    onSelect: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val feedback by rememberUpdatedState(LocalFolioFeedback.current)
    val reducedMotion = LocalReducedMotion.current
    val darkFraction = LocalDarkFraction.current.value
    val allowAgsl = resolveGlassTier(override = LocalGlassTierOverride.current) == GlassTier.T_A
    val lightRig = LocalLightRig.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val onSelectState = rememberUpdatedState(onSelect)

    val modes = remember { listOf(ThemeMode.LIGHT, ThemeMode.SYSTEM, ThemeMode.DARK) }
    val selectedIdx = modes.indexOf(mode).coerceIn(0, 2)

    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    var dragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableFloatStateOf(selectedIdx.toFloat()) }
    var lastDetent by remember { mutableIntStateOf(selectedIdx) }

    val animPos = animateFloatAsState(
        targetValue = if (dragging) dragPos else selectedIdx.toFloat(),
        animationSpec = if (reducedMotion || dragging) snap() else spring(dampingRatio = 0.68f, stiffness = 560f),
        label = "themeSliderPos",
    )

    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val borderCol = MaterialTheme.colorScheme.outlineVariant
    val knobColor = MaterialTheme.colorScheme.primary
    val knobLedge = lerp(knobColor, Color.Black, 0.25f + 0.23f * darkFraction)
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val labelStyle = MaterialTheme.typography.labelMedium
    val shape = FolioShapes.md

    Row(
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(trackColor)
            .border(1.dp, borderCol, shape)
            .selectableGroup()
            .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(isRtl) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        val x = if (isRtl) trackWidthPx - offset.x else offset.x
                        dragPos = ((x / trackWidthPx) * 3f - 0.5f).coerceIn(0f, 2f)
                    },
                    onDragEnd = {
                        dragging = false
                        val snapped = dragPos.roundToInt().coerceIn(0, 2)
                        lastDetent = snapped
                        onSelectState.value(modes[snapped])
                    },
                    onDragCancel = { dragging = false },
                ) { change, dragAmount ->
                    change.consume()
                    val signedDrag = if (isRtl) -dragAmount else dragAmount
                    val raw = dragPos + (signedDrag / (trackWidthPx / 3f))
                    dragPos = when {
                        raw < 0f -> FolioMotion.rubberBand(raw, 0.22f)
                        raw > 2f -> 2f + FolioMotion.rubberBand(raw - 2f, 0.22f)
                        else -> raw
                    }
                    val detent = dragPos.roundToInt().coerceIn(0, 2)
                    if (detent != lastDetent) {
                        lastDetent = detent
                        feedback.toggle(view, detent == 2)
                    }
                }
            }
            .drawBehind {
                val pad = 3.dp.toPx()
                val ledge = 2.5.dp.toPx()
                val segW = (size.width - pad * 2f) / 3f
                val posVal = animPos.value
                val visualPos = if (layoutDirection == LayoutDirection.Rtl) 2f - posVal else posVal
                val left = pad + visualPos * segW
                val knobH = (size.height - pad * 2f - ledge).coerceAtLeast(4f)
                val r = 12.dp.toPx()
                AgslCeramicKeyMaterial.drawSquircleLedge(
                    scope = this,
                    size = Size(segW, knobH),
                    topLeft = Offset(left, pad + ledge),
                    cornerRadiusPx = r,
                    color = knobLedge,
                )
                AgslCeramicKeyMaterial.drawKeycapFace(
                    scope = this,
                    size = Size(segW, knobH),
                    topLeft = Offset(left, pad),
                    cornerRadiusPx = r,
                    faceColor = knobColor,
                    darkFraction = darkFraction,
                    pressFraction = if (dragging) 0.45f else 0f,
                    lightRig = lightRig,
                    borderColor = knobLedge,
                    allowAgsl = allowAgsl,
                )
            }
            .padding(horizontal = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        labels.take(3).forEachIndexed { idx, label ->
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(FolioShapes.sm)
                    .selectable(
                        selected = selectedIdx == idx,
                        role = Role.Tab,
                        onClick = {
                            if (idx != lastDetent) {
                                lastDetent = idx
                                feedback.toggle(view, idx == 2)
                            } else {
                                feedback.fidget(view)
                            }
                            onSelectState.value(modes[idx])
                        },
                    ),
            ) {
                BasicText(
                    text = label,
                    style = labelStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = ColorProducer {
                        val cov = (1f - kotlin.math.abs(animPos.value - idx)).coerceIn(0f, 1f)
                        lerp(onSurface, onPrimary, cov)
                    },
                )
            }
        }
    }
}

/** Mechanical drum odometer text with proper single-node TalkBack semantics and tail-indexed digits. */
@Composable
fun OdometerText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val reducedMotion = LocalReducedMotion.current
    // Keep multi-digit numbers strictly left-to-right even inside RTL Arabic layouts.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier.clearAndSetSemantics { contentDescription = text },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val len = text.length
            text.forEachIndexed { idx, ch ->
                if (reducedMotion || !ch.isDigit()) {
                    Text(text = ch.toString(), style = style, color = color)
                } else {
                    val tailKey = len - idx
                    key(tailKey) {
                        AnimatedContent(
                            targetState = ch,
                            transitionSpec = {
                                val dir = if (targetState > initialState) -1 else 1
                                (slideInVertically(spring(dampingRatio = 0.72f, stiffness = 540f)) { it * -dir } + fadeIn())
                                    .togetherWith(slideOutVertically(spring(dampingRatio = 0.8f, stiffness = 540f)) { it * dir } + fadeOut())
                            },
                            label = "odo_$tailKey",
                        ) { digit -> Text(text = digit.toString(), style = style, color = color) }
                    }
                }
            }
        }
    }
}
