package com.logicfolio.app.ui

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.logicfolio.app.R
import com.logicfolio.app.board.boardActionLabelResource
import com.logicfolio.app.motion.LocalLightRig
import com.logicfolio.app.motion.wakeLightRig
import com.logicfolio.app.theme.FolioMotion
import com.logicfolio.app.theme.LocalDarkFraction
import com.logicfolio.app.theme.LocalFolioFeedback
import com.logicfolio.app.theme.LocalReducedMotion
import name.boyle.chris.sgtpuzzles.engine.KeyLabel

internal fun Modifier.playMotionRate(moving: Boolean): Modifier =
    preferredFrameRate(if (moving) FrameRateCategory.High else FrameRateCategory.Normal)

@Composable
internal fun PlayTopBar(
    title: String,
    presetLabel: String,
    elapsedSeconds: Int = 0,
    onBack: () -> Unit,
    onPresetClick: () -> Unit,
    onOpenTutorial: () -> Unit,
    onToggleMenu: () -> Unit,
    elapsedSecondsProvider: () -> Int = { elapsedSeconds },
    freezeTimer: Boolean = false,
    onMenuAnchorChanged: (Rect) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val compact = LocalConfiguration.current.screenHeightDp < 600
    val titleStyle = if (compact || LocalDensity.current.fontScale > 1.2f) type.titleLarge else type.headlineMedium
    Layout(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("playTopBar")
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = if (compact) 4.dp else 8.dp),
        content = {
            QuietGlyphButton(
                glyph = FolioGlyph.BACK,
                accessibilityLabel = stringResource(R.string.cd_back),
                onClick = onBack,
            )
            Text(
                text = title,
                style = titleStyle.copy(letterSpacing = (-0.03).em),
                color = colors.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            Box {
                if (presetLabel.isNotBlank()) {
                    val prettyPreset = remember(presetLabel) {
                        presetLabel.replace(Regex("(\\d+)x(\\d+)"), "$1×$2")
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onPresetClick)
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "$prettyPreset ▾",
                            style = type.labelMedium,
                            color = colors.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .background(colors.surfaceContainerHigh, CircleShape)
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }
            }
            IsolatedTimerText(elapsedSecondsProvider, freezeTimer)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuietGlyphButton(
                    glyph = FolioGlyph.TUTORIAL,
                    accessibilityLabel = stringResource(R.string.cd_tutorial),
                    onClick = onOpenTutorial,
                    transparentSurface = true,
                )
                QuietGlyphButton(
                    glyph = FolioGlyph.MORE,
                    accessibilityLabel = stringResource(R.string.cd_menu),
                    onClick = onToggleMenu,
                    modifier = Modifier
                        .testTag("overflow")
                        .onGloballyPositioned { onMenuAnchorChanged(it.boundsInRoot()) },
                )
            }
        },
    ) { (backKey, name, preset, clock, tools), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val width = constraints.maxWidth
        val gap = 12.dp.roundToPx()
        val back = backKey.measure(loose)
        val actions = tools.measure(loose)
        val center = (width - back.width - actions.width).coerceAtLeast(0)
        val time = clock.measure(loose.copy(maxWidth = center))
        val heading = name.measure(loose)
        val size = preset.measure(loose)
        val detailsWidth = heading.width + gap + size.width
        val singleRow = (compact || width > 600.dp.roundToPx()) &&
            detailsWidth + 3 * gap + time.width <= center
        val stacked = detailsWidth > width
        val top = maxOf(back.height, actions.height, time.height, if (singleRow) maxOf(heading.height, size.height) else 0)
        val lower = when {
            singleRow -> 0
            stacked -> heading.height + size.height
            else -> maxOf(heading.height, size.height)
        }
        layout(width, top + lower) {
            back.placeRelative(0, (top - back.height) / 2)
            actions.placeRelative(width - actions.width, (top - actions.height) / 2)
            val timerX = if (singleRow) width - actions.width - gap - time.width
                else back.width + (center - time.width) / 2
            time.placeRelative(timerX, (top - time.height) / 2)
            if (singleRow) {
                heading.placeRelative(back.width + gap, (top - heading.height) / 2)
                size.placeRelative(back.width + 2 * gap + heading.width, (top - size.height) / 2)
            } else if (stacked) {
                heading.placeRelative(0, top)
                size.placeRelative(0, top + heading.height)
            } else {
                heading.placeRelative(0, top + (lower - heading.height) / 2)
                size.placeRelative(width - size.width, top + (lower - size.height) / 2)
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
internal fun KeyStripRow(keys: List<KeyLabel>, enabled: Boolean = true, onPress: (Int) -> Unit) {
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
            val scroll = rememberScrollState()
            Modifier.heightIn(max = maxHeight * 0.30f).playMotionRate(scroll.isScrollInProgress).verticalScroll(scroll)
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
                    enabled = enabled,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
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
    val darkFraction = LocalDarkFraction.current
    val allowAgsl = resolveGlassTier(override = LocalGlassTierOverride.current) == GlassTier.T_A
    val lightRig = LocalLightRig.current

    // The shared edge springs settle at a half-pixel threshold. Animate over 100 units.
    val motion = updateTransition(secondarySelected, label = "modeSelection")
    val lead = motion.animateFloat(
        transitionSpec = { if (reducedMotion) snap() else FolioMotion.pillLead },
        label = "pillLead",
    ) { if (it) 100f else 0f }
    val trail = motion.animateFloat(
        transitionSpec = { if (reducedMotion) snap() else FolioMotion.pillTrail },
        label = "pillTrail",
    ) { if (it) 100f else 0f }
    val pillColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val labelStyle = MaterialTheme.typography.labelLarge.copy(textAlign = TextAlign.Center)

    Row(
        modifier = modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.42f }
            .playMotionRate(!reducedMotion && motion.isRunning)
            .then(if (enabled) Modifier.wakeLightRig() else Modifier)
            .clip(CircleShape)
            .background(trackColor)
            .selectableGroup()
            .drawBehind {
                val pad = 3.5.dp.toPx()
                val ledge = 2.5.dp.toPx()
                val half = size.width * 0.5f
                val lVal = lead.value * 0.01f
                val tVal = trail.value * 0.01f
                val vLead = if (layoutDirection == LayoutDirection.Rtl) 1f - lVal else lVal
                val vTrail = if (layoutDirection == LayoutDirection.Rtl) 1f - tVal else tVal
                val left = minOf(vLead, vTrail) * half + pad
                val right = maxOf(vLead, vTrail) * half + half - pad
                val pillW = (right - left).coerceAtLeast(half * 0.5f)
                val pillH = (size.height - pad * 2f - ledge).coerceAtLeast(4f)
                val r = minOf(pillW, pillH) * 0.5f
                val pillShadow = lerp(pillColor, Color.Black, 0.18f + 0.16f * darkFraction.value)
                AgslCeramicKeyMaterial.drawLedge(
                    scope = this,
                    size = Size(pillW, pillH),
                    topLeft = Offset(left, pad + ledge),
                    cornerRadiusPx = r,
                    color = pillShadow,
                )
                AgslCeramicKeyMaterial.drawKeycapFace(
                    scope = this,
                    size = Size(pillW, pillH),
                    topLeft = Offset(left, pad),
                    cornerRadiusPx = r,
                    faceColor = pillColor,
                    darkFraction = darkFraction.value,
                    pressFraction = 0f,
                    lightRig = lightRig,
                    allowAgsl = allowAgsl,
                )
            }
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .clip(CircleShape)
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
            BasicText(
                text = primaryLabel,
                style = labelStyle,
                color = ColorProducer {
                    val cov = ((lead.value + trail.value) * 0.005f).coerceIn(0f, 1f)
                    lerp(onSurface, onPrimary, 1f - cov)
                },
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .clip(CircleShape)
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
            BasicText(
                text = secondaryLabel,
                style = labelStyle,
                color = ColorProducer {
                    val cov = ((lead.value + trail.value) * 0.005f).coerceIn(0f, 1f)
                    lerp(onSurface, onPrimary, cov)
                },
            )
        }
    }
}

@Composable
private fun IsolatedTimerText(elapsedSeconds: () -> Int, frozen: Boolean) {
    val seconds = if (frozen) remember { elapsedSeconds() } else elapsedSeconds()
    Text(
        text = TextKeyResolver.formatElapsed(seconds),
        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
    )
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
    onUndoLongPress: (() -> Unit)? = null,
) {
    Layout(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        content = {
            val key = Modifier.size(48.dp)
            TactileGlyphKey3D(FolioGlyph.UNDO, stringResource(R.string.cd_undo), onUndo, key, enabled = canUndo, onLongClick = onUndoLongPress)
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
