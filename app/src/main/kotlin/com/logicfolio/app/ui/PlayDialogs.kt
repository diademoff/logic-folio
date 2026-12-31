package com.logicfolio.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.logicfolio.app.R
import com.logicfolio.app.theme.FolioMotion
import com.logicfolio.app.theme.FolioShapes
import com.logicfolio.app.theme.SmoothSquircleShape
import com.logicfolio.app.theme.LocalFolioFeedback
import com.logicfolio.app.theme.LocalReducedMotion
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import name.boyle.chris.sgtpuzzles.engine.Preset

@Composable
fun PresetPickerSheet(
    presets: List<Preset>,
    activeParams: String,
    onSelect: (Preset) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialIdx = remember(presets, activeParams) {
        presets.indexOfFirst { it.params == activeParams }
    }
    var focusedIdx by remember(initialIdx) { mutableIntStateOf(initialIdx) }

    FolioSheet(onDismiss = onDismiss) { requestDismiss ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.dialog_presets_title),
                style = MaterialTheme.typography.titleLarge,
            )
            if (presets.size > 1) {
                PresetDetentWheel(
                    presets = presets,
                    selectedIndex = focusedIdx.coerceAtLeast(0),
                    onFocusIndex = { focusedIdx = it },
                    onApply = { preset ->
                        onSelect(preset)
                        requestDismiss()
                    },
                )
            }
            Column(
                modifier = Modifier.selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                presets.forEachIndexed { index, preset ->
                    val selected = index == focusedIdx
                    val shape = remember(index, presets.size) {
                        val top = CornerSize(if (index == 0) 24.dp else 4.dp)
                        val bottom = CornerSize(if (index == presets.lastIndex) 24.dp else 4.dp)
                        SmoothSquircleShape(top, top, bottom, bottom)
                    }
                    val colors = MaterialTheme.colorScheme
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(shape)
                            .background(if (selected) colors.primaryContainer else colors.surfaceContainerHigh)
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = {
                                    onSelect(preset)
                                    requestDismiss()
                                },
                            )
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = localizedPresetTitle(preset.title),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        // Reserve the check's width so selecting a row cannot change line breaks.
                        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                            if (selected) FolioIcon(FolioGlyph.CHECK, size = 18.dp, tint = colors.onPrimaryContainer)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/**
 * Continuous horizontal detent wheel for scrubbing puzzle
 * board sizes & difficulties with haptic/audio clicks at every preset stop.
 */
@Composable
private fun PresetDetentWheel(
    presets: List<Preset>,
    selectedIndex: Int,
    onFocusIndex: (Int) -> Unit,
    onApply: (Preset) -> Unit,
) {
    val view = LocalView.current
    val feedback = LocalFolioFeedback.current
    val reducedMotion = LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val onFocusState = rememberUpdatedState(onFocusIndex)
    val maxIdx = (presets.size - 1).coerceAtLeast(1)
    val dialAnim = remember(presets.size) { Animatable(selectedIndex.toFloat()) }
    var dragging by remember(presets.size) { mutableStateOf(false) }
    var lastDetent by remember(presets.size) { mutableIntStateOf(selectedIndex) }

    LaunchedEffect(selectedIndex) {
        if (!dragging && lastDetent != selectedIndex) {
            lastDetent = selectedIndex
            if (reducedMotion) dialAnim.snapTo(selectedIndex.toFloat())
            else dialAnim.animateTo(selectedIndex.toFloat(), FolioMotion.settle)
        }
    }

    val trackBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val tickCol = MaterialTheme.colorScheme.outline
    val accentCol = MaterialTheme.colorScheme.primary
    val shape = FolioShapes.md
    val stepPx = with(density) { 28.dp.toPx() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(trackBg)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .pointerInput(presets.size, isRtl, stepPx) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragging = true
                            scope.launch { dialAnim.stop() }
                        },
                        onDragEnd = {
                            dragging = false
                            val snapped = dialAnim.value.roundToInt().coerceIn(0, maxIdx)
                            lastDetent = snapped
                            onFocusState.value(snapped)
                            scope.launch {
                                if (reducedMotion) dialAnim.snapTo(snapped.toFloat())
                                else dialAnim.animateTo(snapped.toFloat(), FolioMotion.settle)
                            }
                        },
                        onDragCancel = {
                            dragging = false
                            val snapped = dialAnim.value.roundToInt().coerceIn(0, maxIdx)
                            lastDetent = snapped
                            scope.launch {
                                if (reducedMotion) dialAnim.snapTo(snapped.toFloat())
                                else dialAnim.animateTo(snapped.toFloat(), FolioMotion.settle)
                            }
                        },
                    ) { change, dragAmount ->
                        change.consume()
                        val signed = if (isRtl) dragAmount else -dragAmount
                        val raw = dialAnim.value + signed / stepPx
                        val next = when {
                            raw < 0f -> FolioMotion.rubberBand(raw, 0.25f)
                            raw > maxIdx -> maxIdx + FolioMotion.rubberBand(raw - maxIdx, 0.25f)
                            else -> raw
                        }
                        scope.launch { dialAnim.snapTo(next) }
                        val detent = next.roundToInt().coerceIn(0, maxIdx)
                        if (detent != lastDetent) {
                            lastDetent = detent
                            feedback.fidget(view)
                            onFocusState.value(detent)
                        }
                    }
                }
                .drawBehind {
                    val pos = dialAnim.value
                    val cx = size.width * 0.5f
                    val tickCenterY = 12.dp.toPx()
                    val maxTickH = 20.dp.toPx()
                    val dir = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
                    for (i in 0 until presets.size) {
                        val dx = (i - pos) * stepPx * dir
                        val x = cx + dx
                        if (x < 4f || x > size.width - 4f) continue
                        val dist = kotlin.math.abs(i - pos)
                        val isCenter = dist < 0.35f
                        val h = if (isCenter) maxTickH else maxTickH * 0.58f
                        drawLine(
                            color = if (isCenter) accentCol else tickCol.copy(alpha = (1f - dist * 0.22f).coerceIn(0.25f, 0.85f)),
                            start = Offset(x, tickCenterY - h * 0.5f),
                            end = Offset(x, tickCenterY + h * 0.5f),
                            strokeWidth = if (isCenter) 3.5.dp.toPx() else 2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            val activeTitle = presets[selectedIndex.coerceIn(0, presets.lastIndex)].title
            Text(
                text = localizedPresetTitle(activeTitle),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 28.dp),
            )
        }
        TactileKey3D(
            onClick = { onApply(presets[selectedIndex.coerceIn(0, presets.lastIndex)]) },
            faceColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            cornerRadius = 12.dp,
            depth = 3.dp,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Text(stringResource(R.string.btn_apply), style = MaterialTheme.typography.labelLarge)
        }
    }
}
