package com.logicfolio.app.ui

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.logicfolio.app.R
import com.logicfolio.app.theme.FolioCategoryAccents
import com.logicfolio.app.theme.FolioSerifFontFamily
import com.logicfolio.app.theme.LocalDarkFraction
import com.logicfolio.app.theme.LocalReducedMotion
import kotlinx.coroutines.delay
import com.logicfolio.showcase.PuzzleCategory

@OptIn(ExperimentalSharedTransitionApi::class)
internal val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

internal val LocalAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

private const val AURA_SHADER_SRC = """
    uniform float2 uSize;
    uniform float uTime;
    uniform float uEnergy;
    uniform half4 uColorA;
    uniform half4 uColorB;

    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / max(uSize, float2(1.0));
        float2 c1 = float2(0.28 + 0.14 * sin(uTime * 1.15), 0.24 + 0.10 * cos(uTime * 0.85));
        float2 c2 = float2(0.74 + 0.12 * cos(uTime * 0.95), 0.72 + 0.12 * sin(uTime * 1.05));
        float d1 = length((uv - c1) * float2(1.0, 1.35));
        float d2 = length((uv - c2) * float2(1.0, 1.35));
        float w1 = exp(-d1 * d1 * 4.2);
        float w2 = exp(-d2 * d2 * 3.8);
        float alpha = clamp((w1 * 0.58 + w2 * 0.44) * uEnergy, 0.0, 0.48);
        alpha *= smoothstep(0.0, 0.21, min(uv.y, 1.0 - uv.y));
        half3 rgb = mix(uColorA.rgb, uColorB.rgb, half(clamp(w2 / max(w1 + w2, 0.001), 0.0, 1.0)));
        return half4(rgb * half(alpha), half(alpha));
    }
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun createAuraShader(): Pair<RuntimeShader, ShaderBrush> {
    val shader = RuntimeShader(AURA_SHADER_SRC)
    return shader to ShaderBrush(shader)
}

/**
 * Event-driven quarter-resolution AGSL ambient aura behind the active puzzle board.
 *
 * Breathes in smoothly when [eventPulseKey] changes (move, undo, or solve) and gently
 * decays to rest within ~4 s so idle frame churn remains strictly zero (`A6 == 0`).
 * Falls back to a soft static radial wash on API 26-32, software canvases, or Reduced Motion.
 */
@Composable
internal fun EventDrivenBoardAura(
    category: PuzzleCategory,
    eventPulseKey: Int,
    solved: Boolean,
    paused: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    val darkFractionState = LocalDarkFraction.current
    val tierOverride = LocalGlassTierOverride.current
    val allowAgsl = !reducedMotion && resolveGlassTier(
        isHardwareAccelerated = LocalView.current.isHardwareAccelerated,
        override = tierOverride,
    ) == GlassTier.T_A
    val accentSpec = remember(category) { FolioCategoryAccents.of(category) }
    val perInstanceAura = remember(allowAgsl) {
        if (allowAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) createAuraShader() else null
    }

    val energy = remember { Animatable(0.32f) }
    val drift = remember { mutableFloatStateOf(0f) }

    val covered = paused || LocalFolioSheetState.current?.isVisible == true
    val lastPulse = remember { mutableIntStateOf(eventPulseKey) }
    LaunchedEffect(eventPulseKey, solved, allowAgsl, covered) {
        // Dismissing an overlay or resuming the same position is not a new move.
        val changed = eventPulseKey != lastPulse.intValue
        lastPulse.intValue = eventPulseKey
        val rest = if (solved) 0.44f else 0.24f
        if (!allowAgsl || covered || !changed) {
            energy.animateTo(rest, snap())
            return@LaunchedEffect
        }
        val peak = if (solved) 0.92f else 0.68f
        energy.animateTo(peak, tween(280, easing = FastOutSlowInEasing))
        // This slow background drift needs no frame-rate vote or full-rate animation clock.
        val start = drift.floatValue
        for (step in 1..87) {
            delay(33)
            drift.floatValue = start + 1.15f * FastOutSlowInEasing.transform(step / 87f)
        }
        energy.animateTo(rest, tween(900, easing = FastOutSlowInEasing))
    }

    val auraLayer = if (perInstanceAura != null) rememberGraphicsLayer() else null

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val center = Offset(size.width * 0.5f, size.height * 0.5f)
                val radius = (size.height * 0.5f).coerceAtLeast(1f)
                val lightStaticBrush = Brush.radialGradient(
                    colors = listOf(accentSpec.lightAura.copy(alpha = 0.14f), accentSpec.lightAura.copy(alpha = 0f)),
                    center = center,
                    radius = radius,
                )
                val darkStaticBrush = Brush.radialGradient(
                    colors = listOf(accentSpec.darkAura.copy(alpha = 0.20f), accentSpec.darkAura.copy(alpha = 0f)),
                    center = center,
                    radius = radius,
                )
                // Record at quarter resolution and rasterize before scaling the layer.
                auraLayer?.compositingStrategy = CompositingStrategy.Offscreen
                val qScale = 0.25f
                val quarterSize = IntSize(
                    (size.width * qScale).toInt().coerceAtLeast(4),
                    (size.height * qScale).toInt().coerceAtLeast(4),
                )
                val recordAura: DrawScope.() -> Unit = {
                    if (perInstanceAura != null) drawRect(brush = perInstanceAura.second)
                }
                onDrawBehind {
                    val df = darkFractionState.value
                    val hw = drawContext.canvas.nativeCanvas.isHardwareAccelerated
                    if (hw && perInstanceAura != null && auraLayer != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val colA = accentSpec.aura(df)
                        val colB = accentSpec.accent(df)
                        val shader = perInstanceAura.first
                        shader.setFloatUniform("uSize", quarterSize.width.toFloat(), quarterSize.height.toFloat())
                        shader.setFloatUniform("uTime", drift.floatValue)
                        shader.setFloatUniform("uEnergy", energy.value * (if (df > 0.5f) 0.62f else 0.36f))
                        shader.setFloatUniform("uColorA", colA.red, colA.green, colA.blue, 1f)
                        shader.setFloatUniform("uColorB", colB.red, colB.green, colB.blue, 1f)
                        auraLayer.record(quarterSize, recordAura)
                        scale(scaleX = 1f / qScale, scaleY = 1f / qScale, pivot = Offset.Zero) {
                            drawLayer(auraLayer)
                        }
                    } else {
                        drawRect(brush = if (df > 0.5f) darkStaticBrush else lightStaticBrush)
                    }
                }
            },
    )
}

/**
 * Editorial Japanese-inspired Hanko ink seal stamped on solved puzzle covers and victory states.
 */
@Composable
internal fun HankoSealStamp(
    category: PuzzleCategory,
    primaryText: String,
    secondaryText: String? = null,
    compact: Boolean = true,
    animateEntry: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    val darkFraction = LocalDarkFraction.current
    val accent = remember(category) { FolioCategoryAccents.of(category) }
    val entry = if (animateEntry && !reducedMotion) {
        val scale = remember { Animatable(1.42f) }
        val opacity = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            opacity.animateTo(1f, tween(140))
            scale.animateTo(1f, spring(dampingRatio = 0.58f, stiffness = 420f))
        }
        Modifier.playMotionRate(opacity.isRunning || scale.isRunning)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                alpha = opacity.value
            }
    } else Modifier

    val boxSize = if (compact) 38.dp else 72.dp
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(boxSize)
            .then(entry)
            .graphicsLayer { rotationZ = if (compact) -7f else -5f }
            .drawWithCache {
                val outerW = (if (compact) 1.5.dp else 2.2.dp).toPx()
                val innerW = (if (compact) 0.75.dp else 1.dp).toPx()
                val outerStroke = Stroke(width = outerW)
                val innerStroke = Stroke(width = innerW)
                onDrawBehind {
                    val inkColor = accent.accent(darkFraction.value)
                    val r = size.minDimension * 0.48f
                    val c = Offset(size.width * 0.5f, size.height * 0.5f)
                    drawCircle(color = inkColor.copy(alpha = if (darkFraction.value > 0.5f) 0.16f else 0.11f), radius = r, center = c)
                    drawCircle(color = inkColor.copy(alpha = 0.88f), radius = r, center = c, style = outerStroke)
                    drawCircle(color = inkColor.copy(alpha = 0.52f), radius = r - outerW * 2.1f, center = c, style = innerStroke)
                }
            }
            .padding(if (compact) 4.dp else 8.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            BasicText(
                text = primaryText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FolioSerifFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 10.sp else 15.sp,
                    lineHeight = if (compact) 11.sp else 16.sp,
                    textAlign = TextAlign.Center,
                ),
                color = ColorProducer { accent.accent(darkFraction.value) },
                maxLines = 1,
            )
            if (secondaryText != null && !compact) {
                BasicText(
                    text = secondaryText,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp, lineHeight = 11.sp, textAlign = TextAlign.Center),
                    color = ColorProducer { accent.accent(darkFraction.value).copy(alpha = 0.85f) },
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun PlayResetZoomFab(
    visibleState: MutableTransitionState<Boolean>,
    backdropLayer: androidx.compose.ui.graphics.layer.GraphicsLayer,
    backdropCoords: () -> androidx.compose.ui.layout.LayoutCoordinates?,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    AnimatedVisibility(
        visibleState = visibleState,
        enter = fadeIn(tween(if (reducedMotion) 1 else 160)),
        exit = fadeOut(tween(if (reducedMotion) 1 else 120)),
        modifier = modifier.padding(14.dp).playMotionRate(!reducedMotion && !visibleState.isIdle),
    ) {
        Box(
            modifier = Modifier.folioFrostedGlass(
                backdropLayer = backdropLayer,
                backdropCoords = backdropCoords,
                role = com.logicfolio.app.theme.GlassRole.FLOATING_ACTION,
                shape = CircleShape,
                backgroundColor = MaterialTheme.colorScheme.background,
                outlineVariant = MaterialTheme.colorScheme.outlineVariant,
            ),
        ) {
            QuietGlyphButton(
                glyph = FolioGlyph.FIT_ZOOM,
                accessibilityLabel = stringResource(R.string.cd_reset_zoom),
                onClick = onReset,
                transparentSurface = true,
            )
        }
    }
}

@Composable
internal fun PlayGeneratingOverlay(
    visible: Boolean,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    val state = remember { MutableTransitionState(false) }
    state.targetState = visible
    AnimatedVisibility(
        visibleState = state,
        enter = fadeIn(tween(if (reducedMotion) 1 else 140)),
        exit = fadeOut(tween(if (reducedMotion) 1 else 120)),
        modifier = modifier.fillMaxSize().playMotionRate(!reducedMotion && !state.isIdle),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (!reducedMotion) {
                    CircularProgressIndicator(modifier = Modifier.playMotionRate(true))
                    Spacer(Modifier.height(14.dp))
                }
                Text(stringResource(R.string.generating_board), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onCancel) { Text(stringResource(R.string.btn_cancel)) }
            }
        }
    }
}

@Composable
internal fun PlayModalsHost(
    showPresets: Boolean,
    presets: List<name.boyle.chris.sgtpuzzles.engine.Preset>,
    activePresetParams: String,
    onSelectPreset: (name.boyle.chris.sgtpuzzles.engine.Preset) -> Unit,
    onDismissPresets: () -> Unit,
    customConfigItems: List<name.boyle.chris.sgtpuzzles.engine.ConfigItem>?,
    onApplyCustom: suspend (List<name.boyle.chris.sgtpuzzles.engine.ConfigItem>) -> String?,
    onDismissCustom: () -> Unit,
    showShareDialog: Boolean,
    currentGameId: String,
    exportSave: () -> String?,
    onImport: suspend (String) -> String?,
    onDismissShare: () -> Unit,
) {
    if (showPresets) {
        PresetPickerSheet(presets, activePresetParams, onSelectPreset, onDismissPresets)
    }
    customConfigItems?.let { items ->
        CustomConfigDialog(items, onApplyCustom, onDismissCustom)
    }
    if (showShareDialog) {
        ShareImportDialog(currentGameId, exportSave, onImport, onDismissShare)
    }
}
