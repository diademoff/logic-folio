package com.logicfolio.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import java.util.Locale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.logicfolio.app.R
import com.logicfolio.app.theme.FolioMotion
import com.logicfolio.app.theme.FolioShapes
import com.logicfolio.app.theme.GlassRole
import com.logicfolio.app.theme.LocalFolioFeedback
import com.logicfolio.app.theme.LocalReducedMotion
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import name.boyle.chris.sgtpuzzles.engine.ConfigItem
import name.boyle.chris.sgtpuzzles.engine.Preset

@Composable
fun PresetPickerSheet(
    presets: List<Preset>,
    activeTitle: String,
    onSelect: (Preset) -> Unit,
    onDismiss: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val initialIdx = remember(presets, activeTitle) {
        presets.indexOfFirst { it.title == activeTitle }.coerceAtLeast(0)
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
                    selectedIndex = focusedIdx,
                    onFocusIndex = { focusedIdx = it },
                    onApply = { preset ->
                        onSelect(preset)
                        requestDismiss()
                    },
                )
            }
            for ((idx, preset) in presets.withIndex()) {
                val selected = idx == focusedIdx
                Surface(
                    shape = FolioShapes.md,
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        if (selected) 1.5.dp else 1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            onClick = {
                                onSelect(preset)
                                requestDismiss()
                            },
                        ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = remember(preset.title, locale) {
                                EngineTextLocalizer.localizePreset(preset.title, locale)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        if (selected) {
                            FolioIcon(FolioGlyph.CHECK, size = 18.dp, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/**
 * Continuous horizontal Teenage Engineering detent encoder wheel for scrubbing puzzle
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
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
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
                    val tickCenterY = size.height * 0.34f
                    val maxTickH = size.height * 0.44f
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
            val wheelLocale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
            Text(
                text = remember(activeTitle, wheelLocale) {
                    EngineTextLocalizer.localizePreset(activeTitle, wheelLocale)
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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

@Composable
fun CustomConfigDialog(
    initialItems: List<ConfigItem>,
    onApply: (List<ConfigItem>) -> String?,
    onDismiss: () -> Unit,
) {
    val editable = remember(initialItems) { mutableStateListOf<ConfigItem>().apply { addAll(initialItems) } }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = FolioShapes.xl,
        containerColor = modalGlassContainerColor(GlassRole.SHEET),
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            ApplyModalWindowBlur(GlassRole.SHEET)
            Text(stringResource(R.string.dialog_custom_title))
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                editable.forEachIndexed { idx, item ->
                    when (item) {
                        is ConfigItem.Text -> {
                            OutlinedTextField(
                                value = item.value,
                                onValueChange = { editable[idx] = item.copy(value = it) },
                                label = { Text(item.name) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        is ConfigItem.Bool -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .toggleable(value = item.value, role = Role.Checkbox) {
                                        editable[idx] = item.copy(value = it)
                                    },
                            ) {
                                Checkbox(checked = item.value, onCheckedChange = null)
                                Text(item.name, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        is ConfigItem.Choices -> {
                            val opts = remember(item.choices) { splitChoices(item.choices) }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(item.name, style = MaterialTheme.typography.labelLarge)
                                opts.forEachIndexed { cIdx, label ->
                                    FilterChip(
                                        selected = item.selected == cIdx,
                                        onClick = { editable[idx] = item.copy(selected = cIdx) },
                                        label = { Text(label) },
                                    )
                                }
                            }
                        }
                    }
                }
                errorText?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val err = onApply(editable.toList())
                if (err == null) onDismiss() else errorText = err
            }) {
                Text(stringResource(R.string.btn_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_cancel))
            }
        },
    )
}

@Composable
fun SolveConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    guided: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = FolioShapes.xl,
        containerColor = modalGlassContainerColor(GlassRole.SHEET),
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            ApplyModalWindowBlur(GlassRole.SHEET)
            Text(stringResource(R.string.dialog_solve_title))
        },
        text = {
            Text(stringResource(if (guided) R.string.dialog_solve_guide else R.string.dialog_solve_body))
        },
        confirmButton = {
            Button(onClick = {
                onConfirm()
                onDismiss()
            }) {
                Text(stringResource(R.string.btn_reveal_solution))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_cancel))
            }
        },
    )
}

private fun splitChoices(raw: String): List<String> {
    if (raw.isEmpty()) return emptyList()
    val sep = raw[0]
    return raw.substring(1).split(sep)
}
