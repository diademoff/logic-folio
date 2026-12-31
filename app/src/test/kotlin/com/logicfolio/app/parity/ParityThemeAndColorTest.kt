package com.logicfolio.app.parity

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.logicfolio.app.theme.BoardVisualThemes
import com.logicfolio.app.theme.FolioGlassTokens
import com.logicfolio.app.theme.FolioShapes
import com.logicfolio.app.theme.GlassRole
import com.logicfolio.app.theme.PaperLightScheme
import com.logicfolio.app.theme.SlateDarkScheme
import com.logicfolio.app.theme.BackdropCorners
import com.logicfolio.app.theme.lerpFullColorScheme
import com.logicfolio.app.ui.GlassTier
import com.logicfolio.app.ui.GlassTierOverride
import com.logicfolio.app.ui.resolveGlassTier
import com.logicfolio.showcase.ShowcaseRegistry
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ParityThemeAndColorTest {

    @Test
    fun allColorSchemePropertiesInterpolateLinearly() {
        val colorGetters = ColorScheme::class.java.methods.filter { m ->
            m.parameterCount == 0 &&
                m.returnType == Long::class.javaPrimitiveType &&
                m.name.startsWith("get")
        }
        assertTrue(colorGetters.size >= 36, "Expected all M3 1.4 ColorScheme properties, got ${colorGetters.size}")

        for (t in listOf(0.25f, 0.50f, 0.75f)) {
            val mid = lerpFullColorScheme(PaperLightScheme, SlateDarkScheme, t)
            for (getter in colorGetters) {
                val a = Color((getter.invoke(PaperLightScheme) as Long).toULong())
                val b = Color((getter.invoke(SlateDarkScheme) as Long).toULong())
                val actual = Color((getter.invoke(mid) as Long).toULong())
                val expected = lerp(a, b, t)
                val tol = 1.05f / 255f
                assertTrue(
                    abs(actual.red - expected.red) <= tol &&
                        abs(actual.green - expected.green) <= tol &&
                        abs(actual.blue - expected.blue) <= tol &&
                        abs(actual.alpha - expected.alpha) <= tol,
                    "Property ${getter.name} did not interpolate at t=$t: actual=$actual expected=$expected",
                )
            }
        }
    }

    @Test
    fun boardVisualThemeSyncsWithDarkFractionAndPreservesTileHierarchy() {
        val lightBoard = BoardVisualThemes.lerp(0f)
        val midBoard = BoardVisualThemes.lerp(0.5f)
        val darkBoard = BoardVisualThemes.lerp(1f)

        assertTrue(lightBoard.boardCard.luminance() > 0.78f, "Light board luminance must exceed 0.78")
        assertTrue(darkBoard.boardCard.luminance() < 0.18f, "Dark board luminance must stay under 0.18")
        val midBg = lerpFullColorScheme(PaperLightScheme, SlateDarkScheme, 0.5f).background
        assertTrue(
            abs(midBoard.boardCard.luminance() - midBg.luminance()) <= 0.10f,
            "Mid board luminance (${midBoard.boardCard.luminance()}) must track chrome (${midBg.luminance()})",
        )
        assertTrue(lightBoard.tileRaised.luminance() > lightBoard.tileWell.luminance(), "Light raised > well")
        assertTrue(darkBoard.tileRaised.luminance() > darkBoard.tileWell.luminance(), "Dark raised > well")
    }

    @Test
    fun mosaicGridContrastsWithUnmarkedCellsInBothThemes() {
        val game = checkNotNull(ShowcaseRegistry.byBackend("mosaic"))
        for (dark in listOf(false, true)) {
            val palette = game.paletteMapper.resolve(game.game, dark)
            val cell = Color(palette.colourAt(1)).luminance()
            val grid = Color(palette.colourAt(2)).luminance()
            val ratio = (max(cell, grid) + 0.05f) / (minOf(cell, grid) + 0.05f)
            assertTrue(ratio >= 3f, "Grid contrast $ratio in dark=$dark")
        }
    }

    @Test
    fun chromeTokensForbidCoolBlueInOklch() {
        val colorGetters = ColorScheme::class.java.methods.filter { m ->
            m.parameterCount == 0 && m.returnType == Long::class.javaPrimitiveType && m.name.startsWith("get")
        }
        val samples = buildList {
            for (scheme in listOf(PaperLightScheme, SlateDarkScheme)) {
                for (getter in colorGetters) {
                    add(getter.name to Color((getter.invoke(scheme) as Long).toULong()))
                }
            }
            for (role in GlassRole.entries) {
                add("glass_${role.name}_light" to FolioGlassTokens.specFor(role).lightTint)
                add("glass_${role.name}_dark" to FolioGlassTokens.specFor(role).darkTint)
            }
        }

        for ((name, color) in samples) {
            val (_, chroma100, hueDeg) = rgbToOklch(color)
            if (chroma100 > 10.0) {
                assertTrue(
                    hueDeg < 180.0 || hueDeg > 260.0,
                    "Chrome token $name has forbidden cool-blue hue $hueDeg (C*=$chroma100)",
                )
            }
        }
    }

    @Test
    fun glassFallbackCompositeMatchesAnalyticalBlendAndTiersResolveCleanly() {
        assertEquals(GlassTier.T_C, resolveGlassTier(sdkInt = 26, isHardwareAccelerated = true))
        assertEquals(GlassTier.T_C, resolveGlassTier(sdkInt = 30, isHardwareAccelerated = true))
        assertEquals(GlassTier.T_B, resolveGlassTier(sdkInt = 31, isHardwareAccelerated = true))
        assertEquals(GlassTier.T_A, resolveGlassTier(sdkInt = 33, isHardwareAccelerated = true))
        assertEquals(GlassTier.T_A, resolveGlassTier(sdkInt = 34, isHardwareAccelerated = true))
        assertEquals(GlassTier.T_C, resolveGlassTier(sdkInt = 34, isHardwareAccelerated = false))
        assertEquals(GlassTier.T_C, resolveGlassTier(sdkInt = 34, isHardwareAccelerated = true, override = GlassTierOverride.T_C))
        assertEquals(GlassTier.T_B, resolveGlassTier(sdkInt = 34, isHardwareAccelerated = true, override = GlassTierOverride.T_B))

        for (role in GlassRole.entries) {
            val spec = FolioGlassTokens.specFor(role)
            val lightExpected = spec.lightTint.copy(alpha = spec.lightAlpha).compositeOver(PaperLightScheme.background)
            val lightActual = FolioGlassTokens.compositeChrome(role, PaperLightScheme.background, 0f)
            assertTrue(abs(lightActual.luminance() - lightExpected.luminance()) <= 0.03f)
            assertTrue(lightActual.luminance() >= 0.80f, "Light composite $role lum=${lightActual.luminance()}")

            val darkExpected = spec.darkTint.copy(alpha = spec.darkAlpha).compositeOver(SlateDarkScheme.background)
            val darkActual = FolioGlassTokens.compositeChrome(role, SlateDarkScheme.background, 1f)
            assertTrue(abs(darkActual.luminance() - darkExpected.luminance()) <= 0.03f)
            assertTrue(darkActual.luminance() <= 0.20f, "Dark composite $role lum=${darkActual.luminance()}")
        }
    }

    @Test
    fun movingSurfacesKeepASimpleRoundOutlineEvenOnAsymmetricDisplays() {
        val corners = BackdropCorners(intArrayOf(16, 20, 32, 27), 48f)
        val size = Size(400f, 600f)
        for (dir in LayoutDirection.entries) {
            for (step in 0..56) {
                val shape = corners.at(step / 56f)
                val rect = (shape.createOutline(size, dir, Density(1f)) as Outline.Rounded).roundRect
                assertEquals(rect.topLeftCornerRadius, rect.bottomRightCornerRadius)
                assertEquals(rect.topRightCornerRadius, rect.bottomLeftCornerRadius)
                assertEquals(rect.topLeftCornerRadius, rect.topRightCornerRadius)
                assertEquals(32f + 16f * step / 56f, rect.topLeftCornerRadius.x, 0.001f)
            }
            val sheet = (FolioShapes.sheetTop.createOutline(size, dir, Density(1f)) as Outline.Rounded).roundRect
            assertEquals(sheet.topLeftCornerRadius, sheet.bottomRightCornerRadius)
            assertEquals(sheet.topRightCornerRadius, sheet.bottomLeftCornerRadius)
            assertEquals(sheet.topLeftCornerRadius, sheet.topRightCornerRadius)
            assertEquals(28f, sheet.topLeftCornerRadius.x)
            assertTrue(sheet.bottom - sheet.bottomLeftCornerRadius.y >= size.height)
        }
    }

    @Test
    fun conflictColorsRemainDistinguishableInLinearRgbMachadoCielabAcrossConflictGames() {
        val matrices = listOf(
            // Machado 2009 100% Protanopia, Deuteranopia, Tritanopia (applied in linear RGB)
            "protanopia" to floatArrayOf(0.152286f, 1.052583f, -0.204868f, 0.114503f, 0.786281f, 0.099216f, -0.003882f, -0.048116f, 1.051998f),
            "deuteranopia" to floatArrayOf(0.367322f, 0.860646f, -0.227968f, 0.280085f, 0.672501f, 0.047413f, -0.011820f, 0.042940f, 0.968881f),
            "tritanopia" to floatArrayOf(1.255528f, -0.076749f, -0.178779f, -0.078411f, 0.930809f, 0.147602f, 0.004733f, 0.691367f, 0.303900f),
        )
        fun deltaE(a: Color, b: Color, m: FloatArray): Double {
            val la = rgbToLab(applyLinearColorMatrix(a, m))
            val lb = rgbToLab(applyLinearColorMatrix(b, m))
            return sqrt((la.first - lb.first).pow(2) + (la.second - lb.second).pow(2) + (la.third - lb.third).pow(2))
        }
        for (theme in listOf(BoardVisualThemes.Light, BoardVisualThemes.Dark)) {
            for ((name, m) in matrices) {
                val deWell = deltaE(theme.error, theme.tileWell, m)
                assertTrue(deWell >= 10.0, "$name error vs tileWell linear-Machado deltaE ($deWell) < 10")
                val deCard = deltaE(theme.error, theme.boardCard, m)
                assertTrue(deCard >= 10.0, "$name error vs boardCard linear-Machado deltaE ($deCard) < 10")
            }
        }
        // Verify all 9 conflict games resolve distinct dark/light palettes with high error-vs-surface deltaE.
        val conflictGames = listOf("mines", "solo", "tents", "slant", "loopy", "bridges", "net", "galaxies", "lightup")
        for (id in conflictGames) {
            val entry = checkNotNull(ShowcaseRegistry.byBackend(id))
            for (dark in listOf(false, true)) {
                val pal = entry.paletteMapper.resolve(entry.game, dark)
                val theme = if (dark) BoardVisualThemes.Dark else BoardVisualThemes.Light
                val surface = Color(pal.surfaceArgb)
                for ((name, m) in matrices) {
                    val de = deltaE(theme.error, surface, m)
                    assertTrue(de >= 10.0, "$id (dark=$dark) $name error vs surface deltaE ($de) < 10")
                }
            }
        }
    }

    private fun linearToSrgb(c: Double): Float {
        val clamped = c.coerceIn(0.0, 1.0)
        val s = if (clamped <= 0.0031308) 12.92 * clamped else 1.055 * clamped.pow(1.0 / 2.4) - 0.055
        return s.toFloat().coerceIn(0f, 1f)
    }

    private fun applyLinearColorMatrix(c: Color, m: FloatArray): Color {
        val lr = srgbToLinear(c.red)
        val lg = srgbToLinear(c.green)
        val lb = srgbToLinear(c.blue)
        return Color(
            red = linearToSrgb(lr * m[0] + lg * m[1] + lb * m[2]),
            green = linearToSrgb(lr * m[3] + lg * m[4] + lb * m[5]),
            blue = linearToSrgb(lr * m[6] + lg * m[7] + lb * m[8]),
            alpha = c.alpha,
        )
    }

    private fun srgbToLinear(c: Float): Double =
        if (c <= 0.04045f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    private fun rgbToLab(color: Color): Triple<Double, Double, Double> {
        val r = srgbToLinear(color.red)
        val g = srgbToLinear(color.green)
        val b = srgbToLinear(color.blue)
        val x = (0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / 0.95047
        val y = (0.2126729 * r + 0.7151522 * g + 0.0721750 * b) / 1.00000
        val z = (0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / 1.08883
        fun f(t: Double) = if (t > 0.008856) cbrt(t) else 7.787 * t + 16.0 / 116.0
        val fx = f(x); val fy = f(y); val fz = f(z)
        return Triple(116.0 * fy - 16.0, 500.0 * (fx - fy), 200.0 * (fy - fz))
    }

    private fun rgbToOklch(color: Color): Triple<Double, Double, Double> {
        val r = srgbToLinear(color.red)
        val g = srgbToLinear(color.green)
        val b = srgbToLinear(color.blue)
        val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        val okL = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s
        val okA = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
        val okB = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
        val c100 = hypot(okA, okB) * 100.0
        var h = atan2(okB, okA) * 180.0 / PI
        if (h < 0.0) h += 360.0
        return Triple(okL, c100, h)
    }
}
