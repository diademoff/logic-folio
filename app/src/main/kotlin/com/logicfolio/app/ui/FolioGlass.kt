package com.logicfolio.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.view.WindowManager
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.function.Consumer
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.logicfolio.app.theme.FolioGlassTokens
import com.logicfolio.app.theme.GlassRole
import com.logicfolio.app.theme.LocalDarkFraction

/** Active glass rendering tier: API 33+ HW (T_A), API 31-32 HW (T_B), or composite fallback (T_C). */
enum class GlassTier { T_A, T_B, T_C }

/** Test and profileable override to benchmark or verify individual glass tiers on one device. */
enum class GlassTierOverride { AUTO, T_A, T_B, T_C, NO_BLUR }

val LocalGlassTierOverride = staticCompositionLocalOf { GlassTierOverride.AUTO }

/** Resolves the effective glass rendering tier for the current API level and canvas acceleration. */
fun resolveGlassTier(
    sdkInt: Int = Build.VERSION.SDK_INT,
    isHardwareAccelerated: Boolean = true,
    override: GlassTierOverride = GlassTierOverride.AUTO,
): GlassTier {
    if (!isHardwareAccelerated) return GlassTier.T_C
    return when (override) {
        GlassTierOverride.T_A -> if (sdkInt >= Build.VERSION_CODES.TIRAMISU) GlassTier.T_A else GlassTier.T_C
        GlassTierOverride.T_B -> if (sdkInt >= Build.VERSION_CODES.S) GlassTier.T_B else GlassTier.T_C
        GlassTierOverride.T_C -> GlassTier.T_C
        GlassTierOverride.NO_BLUR -> GlassTier.T_C
        GlassTierOverride.AUTO -> when {
            sdkInt >= Build.VERSION_CODES.TIRAMISU -> GlassTier.T_A
            sdkInt >= Build.VERSION_CODES.S -> GlassTier.T_B
            else -> GlassTier.T_C
        }
    }
}

/** Shared monochrome 64x64 ceramic micro-grain brush (allocated once, zero per-frame allocs). */
private val sharedGrainBrush: ShaderBrush by lazy {
    val size = 64
    val pixels = IntArray(size * size)
    var seed = 0x5EED1234
    for (i in pixels.indices) {
        seed = seed * 1664525 + 1013904223
        val v = (seed ushr 24) and 0xFF
        pixels[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }
    val bmp = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    ShaderBrush(ImageShader(bmp.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

/** Captures the live underlying scrollable scene into [backdropLayer] without extra recompositions. */
fun Modifier.folioBackdropSource(
    backdropLayer: GraphicsLayer,
    enabled: () -> Boolean = { true },
    onCoordinatesChanged: (LayoutCoordinates) -> Unit = {},
): Modifier = this
    .onGloballyPositioned { coords -> onCoordinatesChanged(coords) }
    .drawWithContent {
        if (enabled() && size.width >= 1f && size.height >= 1f) {
            backdropLayer.record { this@drawWithContent.drawContent() }
            drawLayer(backdropLayer)
        } else {
            drawContent()
        }
    }

/**
 * Honest frosted glass surface: blurs a real underlying [backdropLayer] on API 31+ hardware
 * canvases (`T_A` / `T_B`) with monochrome micro-grain, and falls back seamlessly to the
 * precomputed opaque composite (`T_C`) on API 26-30 or software canvases.
 */
fun Modifier.folioFrostedGlass(
    backdropLayer: GraphicsLayer?,
    backdropCoords: () -> LayoutCoordinates? = { null },
    role: GlassRole,
    shape: Shape = RectangleShape,
    backgroundColor: Color,
    outlineVariant: Color,
    drawBottomDividerOnly: Boolean = false,
): Modifier = composed {
    val darkFractionState = LocalDarkFraction.current
    val tierOverride = LocalGlassTierOverride.current
    val blurLayer = rememberGraphicsLayer()
    val surfaceCoordsHolder = remember { arrayOfNulls<LayoutCoordinates>(1) }

    this
        .onGloballyPositioned { coords -> surfaceCoordsHolder[0] = coords }
        .clip(shape)
        .drawWithCache {
            val spec = FolioGlassTokens.specFor(role)
            val blurScale = 0.5f
            val blurPx = spec.blurRadius.toPx() * blurScale
            val dividerStrokePx = 0.5.dp.toPx().coerceAtLeast(1f)
            val rimStrokePx = 0.5.dp.toPx().coerceAtLeast(1f)
            val borderStroke = Stroke(width = dividerStrokePx * 2f)
            val outline = shape.createOutline(size, layoutDirection, this)
            val blurEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurPx > 0.5f) {
                BlurEffect(blurPx, blurPx, TileMode.Clamp)
            } else {
                null
            }

            onDrawBehind {
                val hw = drawContext.canvas.nativeCanvas.isHardwareAccelerated
                val tier = resolveGlassTier(Build.VERSION.SDK_INT, hw, tierOverride)
                val darkFraction = darkFractionState.value
                val useLiveBackdrop = backdropLayer != null &&
                    backdropLayer.size.width > 0 &&
                    backdropLayer.size.height > 0 &&
                    hw &&
                    (tier != GlassTier.T_C || tierOverride == GlassTierOverride.NO_BLUR)

                if (useLiveBackdrop) {
                    val source = checkNotNull(backdropLayer)
                    val srcC = backdropCoords()
                    val dstC = surfaceCoordsHolder[0]
                    val rel = if (srcC != null && dstC != null && srcC.isAttached && dstC.isAttached) {
                        srcC.localPositionOf(dstC, Offset.Zero)
                    } else {
                        Offset.Zero
                    }
                    val noBlur = tierOverride == GlassTierOverride.NO_BLUR
                    val recScale = if (noBlur) 1f else blurScale
                    val recSize = IntSize(
                        (size.width * recScale).toInt().coerceAtLeast(1),
                        (size.height * recScale).toInt().coerceAtLeast(1),
                    )
                    blurLayer.renderEffect = if (noBlur) null else blurEffect
                    blurLayer.record(size = recSize) {
                        drawRect(backgroundColor)
                        scale(scaleX = recScale, scaleY = recScale, pivot = Offset.Zero) {
                            translate(left = -rel.x, top = -rel.y) {
                                drawLayer(source)
                            }
                        }
                    }
                    val invScale = 1f / recScale
                    scale(scaleX = invScale, scaleY = invScale, pivot = Offset.Zero) {
                        drawLayer(blurLayer)
                    }
                    drawRect(FolioGlassTokens.translucentTint(role, darkFraction))
                } else {
                    drawRect(FolioGlassTokens.compositeChrome(role, backgroundColor, darkFraction))
                }

                // Calibrated 2-3% monochrome micro-grain across frosted and composite surfaces.
                if (spec.grainAlpha > 0f) {
                    drawRect(brush = sharedGrainBrush, alpha = spec.grainAlpha)
                }

                // Subtle 0.5 dp top rim highlight + 0.5 dp hairline divider/border
                val rim = FolioGlassTokens.rimHighlight(role, darkFraction)
                val hairline = outlineVariant.copy(alpha = spec.borderAlpha)
                if (drawBottomDividerOnly) {
                    drawLine(
                        color = rim,
                        start = Offset(0f, rimStrokePx * 0.5f),
                        end = Offset(size.width, rimStrokePx * 0.5f),
                        strokeWidth = rimStrokePx,
                    )
                    drawLine(
                        color = hairline,
                        start = Offset(0f, size.height - dividerStrokePx * 0.5f),
                        end = Offset(size.width, size.height - dividerStrokePx * 0.5f),
                        strokeWidth = dividerStrokePx,
                    )
                } else {
                    when (outline) {
                        is Outline.Generic -> drawPath(outline.path, color = hairline, style = borderStroke)
                        is Outline.Rounded -> drawRoundRect(
                            color = hairline,
                            cornerRadius = outline.roundRect.topLeftCornerRadius,
                            style = borderStroke,
                        )
                        is Outline.Rectangle -> drawRect(color = hairline, style = borderStroke)
                    }
                    drawLine(
                        color = rim,
                        start = Offset(size.width * 0.12f, rimStrokePx),
                        end = Offset(size.width * 0.88f, rimStrokePx),
                        strokeWidth = rimStrokePx,
                    )
                }
            }
        }
}

/** True only when API 31+ cross-window blur is enabled by both OS policy and active glass tier. */
internal fun isCrossWindowBlurAvailable(
    context: Context,
    isHardwareAccelerated: Boolean,
    tierOverride: GlassTierOverride,
    sdkInt: Int = Build.VERSION.SDK_INT,
): Boolean {
    if (sdkInt < Build.VERSION_CODES.S) return false
    val tier = resolveGlassTier(sdkInt, isHardwareAccelerated, tierOverride)
    if (tier == GlassTier.T_C || tierOverride == GlassTierOverride.NO_BLUR) return false
    val wm = context.getSystemService(WindowManager::class.java) ?: return false
    return wm.isCrossWindowBlurEnabled
}

/** Caches API 31+ cross-window blur availability via listener so theme crossfades avoid per-frame Binder IPC. */
@Composable
internal fun rememberCrossWindowBlurAvailable(
    isHardwareAccelerated: Boolean,
    tierOverride: GlassTierOverride,
): Boolean {
    val view = LocalView.current
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    val tier = resolveGlassTier(Build.VERSION.SDK_INT, isHardwareAccelerated, tierOverride)
    if (tier == GlassTier.T_C || tierOverride == GlassTierOverride.NO_BLUR) return false
    val wm = remember(view.context) { view.context.getSystemService(WindowManager::class.java) } ?: return false
    var enabled by remember(wm) { mutableStateOf(wm.isCrossWindowBlurEnabled) }
    DisposableEffect(wm) {
        val listener = Consumer<Boolean> { enabled = it }
        wm.addCrossWindowBlurEnabledListener(listener)
        onDispose { wm.removeCrossWindowBlurEnabledListener(listener) }
    }
    return enabled
}

/**
 * Applies hardware window backdrop blur on API 31+ for modal sheets and dialogs when cross-window
 * blur is enabled; uses `LaunchedEffect` keyed on window/state so Binder IPC runs only on change.
 */
@Composable
fun ApplyModalWindowBlur(role: GlassRole) {
    val view = LocalView.current
    val density = LocalDensity.current
    val tierOverride = LocalGlassTierOverride.current
    val blurPx = with(density) { FolioGlassTokens.specFor(role).blurRadius.roundToPx() }
    val window = (view.parent as? DialogWindowProvider)?.window
    val useBlur = rememberCrossWindowBlurAvailable(view.isHardwareAccelerated, tierOverride)
    LaunchedEffect(window, useBlur, blurPx) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || window == null) return@LaunchedEffect
        if (useBlur) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            val lp = window.attributes
            lp.blurBehindRadius = blurPx
            window.attributes = lp
            runCatching { window.setBackgroundBlurRadius(blurPx) }
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            val lp = window.attributes
            lp.blurBehindRadius = 0
            window.attributes = lp
            runCatching { window.setBackgroundBlurRadius(0) }
        }
    }
}

/** Resolves translucent tint for live-blurred API 31+ modal windows or opaque `T_C` composite. */
@Composable
fun modalGlassContainerColor(role: GlassRole): Color {
    val view = LocalView.current
    val darkFraction = LocalDarkFraction.current.value
    val tierOverride = LocalGlassTierOverride.current
    val useWindowBlur = rememberCrossWindowBlurAvailable(view.isHardwareAccelerated, tierOverride)
    return if (useWindowBlur) {
        FolioGlassTokens.translucentTint(role, darkFraction)
    } else {
        FolioGlassTokens.compositeChrome(role, MaterialTheme.colorScheme.background, darkFraction)
    }
}

/** Precomputed opaque glass composite for popup menus where WindowManager backdrop blur is unavailable. */
@Composable
fun opaqueGlassContainerColor(role: GlassRole): Color =
    FolioGlassTokens.compositeChrome(role, MaterialTheme.colorScheme.background, LocalDarkFraction.current.value)

/**
 * Opaque precomputed composite panel sharing the exact glass palette, hairline divider, and
 * rim highlight for Play and Tutorial chrome where blur over static paper is intentionally avoided.
 */
fun Modifier.folioCompositeChrome(
    role: GlassRole,
    backgroundColor: Color,
    outlineVariant: Color,
    drawTopDivider: Boolean = false,
    drawBottomDivider: Boolean = false,
): Modifier = composed {
    val darkFractionState = LocalDarkFraction.current
    this.drawWithCache {
        val spec = FolioGlassTokens.specFor(role)
        val strokePx = 0.5.dp.toPx().coerceAtLeast(1f)
        onDrawBehind {
            val darkFraction = darkFractionState.value
            drawRect(FolioGlassTokens.compositeChrome(role, backgroundColor, darkFraction))
            if (spec.grainAlpha > 0f) {
                drawRect(brush = sharedGrainBrush, alpha = spec.grainAlpha * 0.65f)
            }
            val hairline = outlineVariant.copy(alpha = spec.borderAlpha)
            val rim = FolioGlassTokens.rimHighlight(role, darkFraction)
            if (drawTopDivider) {
                drawLine(hairline, Offset(0f, strokePx * 0.5f), Offset(size.width, strokePx * 0.5f), strokePx)
                drawLine(rim, Offset(0f, strokePx * 1.5f), Offset(size.width, strokePx * 1.5f), strokePx)
            }
            if (drawBottomDivider) {
                drawLine(hairline, Offset(0f, size.height - strokePx * 0.5f), Offset(size.width, size.height - strokePx * 0.5f), strokePx)
            }
        }
    }
}
