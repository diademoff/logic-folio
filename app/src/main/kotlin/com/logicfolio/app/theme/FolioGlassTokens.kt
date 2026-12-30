package com.logicfolio.app.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Semantic roles for frosted glass and precomputed opaque composite chrome. */
enum class GlassRole {
    HEADER,
    SHEET,
    FLOATING_ACTION,
}

@Immutable
data class GlassSurfaceTokens(
    val blurRadius: Dp,
    val lightTint: Color,
    val lightAlpha: Float,
    val darkTint: Color,
    val darkAlpha: Float,
    val borderAlpha: Float,
    val lightRimColor: Color,
    val darkRimColor: Color,
    val grainAlpha: Float,
)

/**
 * Calibrated Warm Paper / Warm Graphite frosted glass tokens and their exact analytical
 * Porter-Duff composites so API 26-30 / software fallback and opaque Play/Tutorial panels
 * belong to the same material family as API 31+ hardware blur.
 */
object FolioGlassTokens {
    val Header = GlassSurfaceTokens(
        blurRadius = 20.dp,
        lightTint = Color(0xFFFFFCF7),
        lightAlpha = 0.70f,
        darkTint = Color(0xFF17140F),
        darkAlpha = 0.72f,
        borderAlpha = 0.60f,
        lightRimColor = Color(0x52FFFFFF),
        darkRimColor = Color(0x1FF3ECE1),
        grainAlpha = 0.025f,
    )

    val Sheet = GlassSurfaceTokens(
        blurRadius = 32.dp,
        lightTint = Color(0xFFF9F4EC),
        lightAlpha = 0.82f,
        darkTint = Color(0xFF211D17),
        darkAlpha = 0.84f,
        borderAlpha = 0.60f,
        lightRimColor = Color(0x5CFFFFFF),
        darkRimColor = Color(0x24F3ECE1),
        grainAlpha = 0.020f,
    )

    val FloatingAction = GlassSurfaceTokens(
        blurRadius = 18.dp,
        lightTint = Color(0xFFFFFCF7),
        lightAlpha = 0.76f,
        darkTint = Color(0xFF2B261E),
        darkAlpha = 0.78f,
        borderAlpha = 0.60f,
        lightRimColor = Color(0x66FFFFFF),
        darkRimColor = Color(0x29F3ECE1),
        grainAlpha = 0.025f,
    )

    fun specFor(role: GlassRole): GlassSurfaceTokens = when (role) {
        GlassRole.HEADER -> Header
        GlassRole.SHEET -> Sheet
        GlassRole.FLOATING_ACTION -> FloatingAction
    }

    /** Translucent tint for hardware-blurred glass, synchronously interpolated by [darkFraction]. */
    fun translucentTint(role: GlassRole, darkFraction: Float): Color {
        val spec = specFor(role)
        val t = darkFraction.coerceIn(0f, 1f)
        val light = spec.lightTint.copy(alpha = spec.lightAlpha)
        val dark = spec.darkTint.copy(alpha = spec.darkAlpha)
        return lerp(light, dark, t)
    }

    /** Precomputed opaque composite matching translucent glass over [background] within +/-0.03 lum. */
    fun compositeChrome(role: GlassRole, background: Color, darkFraction: Float): Color {
        val spec = specFor(role)
        val t = darkFraction.coerceIn(0f, 1f)
        val lightComposite = spec.lightTint.copy(alpha = spec.lightAlpha).compositeOver(background)
        val darkComposite = spec.darkTint.copy(alpha = spec.darkAlpha).compositeOver(background)
        return lerp(lightComposite, darkComposite, t).copy(alpha = 1f)
    }

    fun rimHighlight(role: GlassRole, darkFraction: Float): Color {
        val spec = specFor(role)
        return lerp(spec.lightRimColor, spec.darkRimColor, darkFraction.coerceIn(0f, 1f))
    }
}
