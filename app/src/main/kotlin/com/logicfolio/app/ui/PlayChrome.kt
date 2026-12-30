package com.logicfolio.app.ui

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.logicfolio.app.R
import com.logicfolio.app.board.boardActionLabelResource
import com.logicfolio.app.motion.LocalLightRig
import com.logicfolio.app.theme.FolioMotion
import com.logicfolio.app.theme.LocalFolioFeedback
import com.logicfolio.app.theme.LocalIsDark
import com.logicfolio.app.theme.LocalReducedMotion
import name.boyle.chris.sgtpuzzles.engine.KeyLabel

@Composable
internal fun PlayTopBar(
    title: String,
    presetLabel: String,
    elapsedSeconds: Int,
    menuExpanded: Boolean,
    canConfigure: Boolean,
    canSolve: Boolean,
    canRestart: Boolean,
    onBack: () -> Unit,
    onPresetClick: () -> Unit,
    onOpenTutorial: () -> Unit,
    onToggleMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onNewGame: () -> Unit,
    onRestart: () -> Unit,
    onOpenPresets: () -> Unit,
    onOpenCustom: () -> Unit,
    onOpenShare: () -> Unit,
    onOpenSolve: () -> Unit,
) {
    Layout(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        content = {
            QuietGlyphButton(
                glyph = FolioGlyph.BACK,
                accessibilityLabel = stringResource(R.string.cd_back),
                onClick = onBack,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (presetLabel.isNotBlank()) {
                    val prettyPreset = remember(presetLabel) {
                        presetLabel.replace(Regex("(\\d+)x(\\d+)"), "$1×$2")
                    }
                    Surface(
                        onClick = onPresetClick,
                        modifier = Modifier.weight(1f, fill = false),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                    ) {
                        Text(
                            text = "$prettyPreset ▾",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                Text(
                    text = TextKeyResolver.formatElapsed(elapsedSeconds),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            QuietGlyphButton(
                glyph = FolioGlyph.TUTORIAL,
                accessibilityLabel = stringResource(R.string.cd_tutorial),
                onClick = onOpenTutorial,
            )
            Box {
                QuietGlyphButton(
                    glyph = FolioGlyph.MORE,
                    accessibilityLabel = stringResource(R.string.cd_menu),
                    onClick = onToggleMenu,
                )
                DropdownMenu(expanded = menuExpanded, onDismissRequest = onDismissMenu) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.menu_new_game)) }, onClick = { onDismissMenu(); onNewGame() })
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_restart)) },
                        enabled = canRestart,
                        onClick = {
                            onDismissMenu()
                            onRestart()
                        },
                    )
                    DropdownMenuItem(text = { Text(stringResource(R.string.menu_presets)) }, onClick = { onDismissMenu(); onOpenPresets() })
                    if (canConfigure) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.menu_custom)) }, onClick = { onDismissMenu(); onOpenCustom() })
                    }
                    DropdownMenuItem(text = { Text(stringResource(R.string.menu_share_import)) }, onClick = { onDismissMenu(); onOpenShare() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.menu_tutorial)) }, onClick = { onDismissMenu(); onOpenTutorial() })
                    if (canSolve) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.menu_solve)) }, onClick = { onDismissMenu(); onOpenSolve() })
                    }
                }
            }
        },
    ) { (backKey, name, details, helpKey, menuKey), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val back = backKey.measure(loose)
        val help = helpKey.measure(loose)
        val menu = menuKey.measure(loose)
        val width = constraints.maxWidth
        val inset = 12.dp.roundToPx()
        val start = back.width + inset
        val actions = width - menu.width - 8.dp.roundToPx() - help.width
        val inline = (actions - inset - start).coerceAtLeast(0)
        val nameWidth = name.maxIntrinsicWidth(Constraints.Infinity)
        val fullTitle = nameWidth > width - start
        val stacked = !fullTitle && (nameWidth > inline || details.maxIntrinsicWidth(Constraints.Infinity) > inline)
        val titleWidth = when {
            fullTitle -> width
            stacked -> width - start
            else -> inline
        }
        val detailsWidth = if (stacked) (actions - inset).coerceAtLeast(0) else inline
        val heading = name.measure(loose.copy(maxWidth = titleWidth))
        val info = details.measure(loose.copy(maxWidth = detailsWidth))
        val gap = 2.dp.roundToPx()
        if (stacked) {
            // Back shares the title row. The two trailing buttons share the preset row.
            val top = maxOf(heading.height, back.height)
            val bottom = maxOf(info.height, help.height, menu.height)
            layout(width, top + gap + bottom) {
                back.placeRelative(0, (top - back.height) / 2)
                heading.placeRelative(start, (top - heading.height) / 2)
                info.placeRelative(0, top + gap + (bottom - info.height) / 2)
                help.placeRelative(actions, top + gap + (bottom - help.height) / 2)
                menu.placeRelative(width - menu.width, top + gap + (bottom - menu.height) / 2)
            }
        } else {
            // Let an especially long title use the entire width below the controls.
            val lines = if (fullTitle) info.height else heading.height + gap + info.height
            val row = maxOf(lines, back.height, help.height, menu.height)
            val height = if (fullTitle) row + gap + heading.height else row
            layout(width, height) {
                back.placeRelative(0, (row - back.height) / 2)
                heading.placeRelative(if (fullTitle) 0 else start, if (fullTitle) row + gap else (row - lines) / 2)
                info.placeRelative(start, (row - lines) / 2 + lines - info.height)
                help.placeRelative(actions, (row - help.height) / 2)
                menu.placeRelative(width - menu.width, (row - menu.height) / 2)
            }
        }
    }
}

/** The engine reuses button codes across games. Only translate their display labels. */
@StringRes
internal fun keyLabelResource(label: String): Int? = when (label) {
    "Mark" -> R.string.key_mark_all
    "Mark/Hints" -> R.string.btn_hint
    "Ghost" -> R.string.key_ghost
    "Vampire" -> R.string.key_vampire
    "Zombie" -> R.string.key_zombie
    "Jumble" -> R.string.key_jumble
    "Labels" -> R.string.key_labels
    "Regions" -> R.string.cat_regions
    "Colours" -> R.string.key_colors
    "Grid" -> R.string.key_grid
    "Solve from here" -> R.string.key_solve_from_here
    else -> boardActionLabelResource(label)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KeyStripRow(keys: List<KeyLabel>, onPress: (Int) -> Unit) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val labels = remember(keys, context, config) {
        keys.map { key ->
            val id = keyLabelResource(key.name)
            if (id == null) key else key.copy(name = context.getString(id))
        }
    }
    val compact = labels.size >= 7
    val style = if (compact || labels.any { it.name.length >= 4 }) {
        MaterialTheme.typography.labelLarge
    } else {
        MaterialTheme.typography.titleMedium
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // The side panel already scrolls. A tall keypad in portrait gets its own viewport.
        val strip = if (constraints.hasBoundedHeight) {
            Modifier.heightIn(max = maxHeight * 0.30f).verticalScroll(rememberScrollState())
        } else {
            Modifier
        }
        FlowRow(
            modifier = strip.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (key in labels) {
                TactileKey3D(
                    onClick = { onPress(key.button) },
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                    cornerRadius = if (compact) 10.dp else 13.dp,
                    depth = 3.dp,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 9.dp),
                ) {
                    Text(text = key.name, style = style, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** Tactile 3D recessed track with AGSL gyro-lit dual-spring pill and smoothly interpolated label contrast. */
@Composable
internal fun DualSpringModePill(
    secondarySelected: Boolean,
    primaryLabel: String,
    secondaryLabel: String,
    onSelect: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val view = LocalView.current
    val feedback = LocalFolioFeedback.current
    val reducedMotion = LocalReducedMotion.current
    val isDark = LocalIsDark.current
    val lightRig = LocalLightRig.current

    val target = if (secondarySelected) 1f else 0f
    val lead by animateFloatAsState(
        targetValue = target,
        animationSpec = if (reducedMotion) snap() else FolioMotion.pillLead,
        label = "pillLead",
    )
    val trail by animateFloatAsState(
        targetValue = target,
        animationSpec = if (reducedMotion) snap() else FolioMotion.pillTrail,
        label = "pillTrail",
    )
    val pillColor = MaterialTheme.colorScheme.primary
    val pillShadow = lerp(pillColor, Color.Black, if (isDark) 0.48f else 0.25f)
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val borderCol = MaterialTheme.colorScheme.outlineVariant
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) AgslCeramicKeyMaterial.createShader() else null
    }
    val shape = RoundedCornerShape(16.dp)

    val coverage = ((lead + trail) * 0.5f).coerceIn(0f, 1f)
    val primaryTextColor = lerp(MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.onPrimary, 1f - coverage)
    val secondaryTextColor = lerp(MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.onPrimary, coverage)

    Row(
        modifier = modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.42f }
            .clip(shape)
            .background(trackColor)
            .border(1.dp, borderCol, shape)
            .selectableGroup()
            .drawBehind {
                val pad = 3.5.dp.toPx()
                val ledge = 2.5.dp.toPx()
                val half = size.width * 0.5f
                val vLead = if (layoutDirection == LayoutDirection.Rtl) 1f - lead else lead
                val vTrail = if (layoutDirection == LayoutDirection.Rtl) 1f - trail else trail
                val left = minOf(vLead, vTrail) * half + pad
                val right = maxOf(vLead, vTrail) * half + half - pad
                val pillW = (right - left).coerceAtLeast(half * 0.5f)
                val pillH = (size.height - pad * 2f - ledge).coerceAtLeast(4f)
                val r = 12.dp.toPx()
                drawRoundRect(
                    color = pillShadow,
                    topLeft = Offset(left, pad + ledge),
                    size = Size(pillW, pillH),
                    cornerRadius = CornerRadius(r, r),
                )
                AgslCeramicKeyMaterial.drawKeycapFace(
                    scope = this,
                    shader = shader,
                    size = Size(pillW, pillH),
                    topLeft = Offset(left, pad),
                    cornerRadiusPx = r,
                    faceColor = pillColor,
                    isDark = isDark,
                    pressFraction = 0f,
                    lightRig = lightRig,
                    borderColor = pillShadow,
                )
            }
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(13.dp))
                .selectable(
                    selected = !secondarySelected,
                    enabled = enabled,
                    role = Role.Tab,
                    onClick = {
                        if (secondarySelected) feedback.toggle(view, false)
                        onSelect(false)
                    },
                )
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp, vertical = 10.dp),
        ) {
            Text(
                text = primaryLabel,
                style = MaterialTheme.typography.labelLarge,
                color = primaryTextColor,
                textAlign = TextAlign.Center,
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(13.dp))
                .selectable(
                    selected = secondarySelected,
                    enabled = enabled,
                    role = Role.Tab,
                    onClick = {
                        if (!secondarySelected) feedback.toggle(view, true)
                        onSelect(true)
                    },
                )
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp, vertical = 10.dp),
        ) {
            Text(
                text = secondaryLabel,
                style = MaterialTheme.typography.labelLarge,
                color = secondaryTextColor,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
internal fun PlayBottomBar(
    canUndo: Boolean,
    canRedo: Boolean,
    secondaryMode: Boolean,
    primaryLabel: String,
    secondaryLabel: String,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleMode: (Boolean) -> Unit,
    onHint: () -> Unit,
    isTerminalState: Boolean = false,
    hasSecondaryAction: Boolean = true,
    canHint: Boolean = true,
) {
    Layout(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        content = {
            val key = Modifier.size(48.dp)
            TactileGlyphKey3D(FolioGlyph.UNDO, stringResource(R.string.cd_undo), onUndo, key, enabled = canUndo)
            TactileGlyphKey3D(FolioGlyph.REDO, stringResource(R.string.cd_redo), onRedo, key, enabled = canRedo)
            if (hasSecondaryAction) {
                DualSpringModePill(
                    secondarySelected = secondaryMode,
                    primaryLabel = primaryLabel,
                    secondaryLabel = secondaryLabel,
                    onSelect = onToggleMode,
                    enabled = !isTerminalState,
                )
            } else {
                Spacer(Modifier)
            }
            TactileGlyphKey3D(
                glyph = FolioGlyph.HINT,
                accessibilityLabel = stringResource(R.string.cd_hint),
                onClick = onHint,
                modifier = key,
                enabled = canHint && !isTerminalState,
                faceColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        },
    ) { (undoKey, redoKey, modes, hintKey), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val undo = undoKey.measure(loose)
        val redo = redoKey.measure(loose)
        val hint = hintKey.measure(loose)
        val gap = 8.dp.roundToPx()
        val width = constraints.maxWidth
        val inline = (width - undo.width - redo.width - hint.width - 3 * gap).coerceAtLeast(0)
        // The two equally weighted tabs need twice the width of the longer label.
        val stacked = hasSecondaryAction && modes.maxIntrinsicWidth(Constraints.Infinity) > inline
        val pill = modes.measure(Constraints.fixedWidth(if (stacked) width else inline))
        val keysTop = if (stacked) pill.height + gap else 0
        val rowHeight = maxOf(undo.height, redo.height, hint.height, if (stacked) 0 else pill.height)
        layout(width, keysTop + rowHeight) {
            undo.placeRelative(0, keysTop + (rowHeight - undo.height) / 2)
            redo.placeRelative(undo.width + gap, keysTop + (rowHeight - redo.height) / 2)
            hint.placeRelative(width - hint.width, keysTop + (rowHeight - hint.height) / 2)
            if (stacked) pill.placeRelative(0, 0)
            else pill.placeRelative(undo.width + redo.width + 2 * gap, (rowHeight - pill.height) / 2)
        }
    }
}
