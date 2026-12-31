package com.logicfolio.showcase

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import name.boyle.chris.sgtpuzzles.engine.BlackBox
import name.boyle.chris.sgtpuzzles.engine.Flip
import name.boyle.chris.sgtpuzzles.engine.Flood
import name.boyle.chris.sgtpuzzles.engine.Game
import name.boyle.chris.sgtpuzzles.engine.Keen
import name.boyle.chris.sgtpuzzles.engine.Mosaic
import name.boyle.chris.sgtpuzzles.engine.Pearl
import name.boyle.chris.sgtpuzzles.engine.Solo
import name.boyle.chris.sgtpuzzles.engine.Towers
import name.boyle.chris.sgtpuzzles.engine.Unequal

/**
 * Maps `:engine`'s legacy float RGB palette (`game.colours()`) into Logic Folio's
 * Warm Paper & Ink (Light) and Warm Graphite (Dark) palettes.
 *
 * Preserves 10 distinct harmonious chromatic hues (essential for color-coded games like
 * Flood, Guess, SameGame, and Map) while eliminating 2004 flat grey and guaranteeing
 * warm, high-contrast legibility in both themes.
 */
object WarmPaperPaletteMapper : BoardPaletteMapper {

    // Warm Paper & Ink (Light)
    private const val LIGHT_PAPER = 0xFFF2ECE2.toInt()
    private const val LIGHT_PAPER_SUBTLE = 0xFFEAE3D6.toInt()
    private const val LIGHT_PAPER_WELL = 0xFFE0D7C7.toInt()
    private const val LIGHT_WHITE_CARD = 0xFFFCF9F3.toInt()
    private const val LIGHT_INK = 0xFF1F1C18.toInt()
    private const val LIGHT_INK_MUTED = 0xFF6B6257.toInt()
    private const val LIGHT_GRID = 0xFFC5B9A6.toInt()

    // 10 distinct editorial light hues
    private const val LIGHT_CRIMSON = 0xFFBA2D2D.toInt()
    private const val LIGHT_TERRACOTTA = 0xFFC85A28.toInt()
    private const val LIGHT_AMBER = 0xFFC48A18.toInt()
    private const val LIGHT_OLIVE = 0xFF7B8A26.toInt()
    private const val LIGHT_SAGE = 0xFF28734A.toInt()
    private const val LIGHT_TEAL = 0xFF1A7A7A.toInt()
    private const val LIGHT_COBALT = 0xFF2868A8.toInt()
    private const val LIGHT_INDIGO = 0xFF424899.toInt()
    private const val LIGHT_PLUM = 0xFF7C3E8C.toInt()
    private const val LIGHT_ROSE = 0xFFB83E76.toInt()

    // Warm Graphite (Dark — "paper and ink at night")
    private const val DARK_PAPER = 0xFF17140F.toInt()
    private const val DARK_PAPER_SUBTLE = 0xFF211D17.toInt()
    private const val DARK_PAPER_WELL = 0xFF2C261E.toInt()
    private const val DARK_CARD = 0xFF332D24.toInt()
    private const val DARK_INK = 0xFFF3ECE1.toInt()
    private const val DARK_INK_MUTED = 0xFFA89E90.toInt()
    private const val DARK_GRID = 0xFF4A4237.toInt()

    // 10 distinct editorial dark hues
    private const val DARK_CRIMSON = 0xFFEF6B6B.toInt()
    private const val DARK_TERRACOTTA = 0xFFEA8655.toInt()
    private const val DARK_AMBER = 0xFFE8B854.toInt()
    private const val DARK_OLIVE = 0xFFB0C454.toInt()
    private const val DARK_SAGE = 0xFF64C48E.toInt()
    private const val DARK_TEAL = 0xFF52C2C2.toInt()
    private const val DARK_COBALT = 0xFF68AEEB.toInt()
    private const val DARK_INDIGO = 0xFF8C92EB.toInt()
    private const val DARK_PLUM = 0xFFC48CE0.toInt()
    private const val DARK_ROSE = 0xFFEB7EB0.toInt()

    // A middle tone that contrasts with both paper and ink in either theme.
    private const val WARM_STONE = 0xFF817769.toInt()

    override fun resolve(game: Game, isDark: Boolean): ResolvedBoardPalette {
        val raw = game.colours()
        val count = raw.size / 3
        val mapped = IntArray(max(count, 1))
        for (i in 0 until count) {
            val r = raw[i * 3].coerceIn(0f, 1f)
            val g = raw[i * 3 + 1].coerceIn(0f, 1f)
            val b = raw[i * 3 + 2].coerceIn(0f, 1f)
            mapped[i] = if (i == 0) {
                if (isDark) DARK_PAPER else LIGHT_PAPER
            } else {
                mapColorBySemanticRole(r, g, b, isDark)
            }
        }
        when (game) {
            Mosaic -> mapped[2] = if (isDark) DARK_TEAL else LIGHT_INK // Grid against unmarked cells.
            Flood -> mapped[Flood.MARK_INK] = LIGHT_INK
            Flip -> {
                // The goal is always the light face. Grid and diagrams span both faces.
                mapped[1] = DARK_PAPER
                mapped[2] = if (isDark) DARK_INK else LIGHT_WHITE_CARD
                mapped[3] = WARM_STONE
                mapped[4] = WARM_STONE
                mapped[5] = LIGHT_CRIMSON
                mapped[6] = LIGHT_CRIMSON
            }
            BlackBox -> {
                // The same grid outlines covered cells, locked cells and laser ports.
                mapped[1] = WARM_STONE
                mapped[2] = if (isDark) DARK_CARD else LIGHT_PAPER_WELL
                mapped[7] = if (isDark) DARK_INK else LIGHT_INK
                mapped[12] = mapped[7] // The inset keyboard cursor crosses both the cover and ports.
            }
            Pearl -> mapped[4] = LIGHT_WHITE_CARD
            Towers, Keen, Unequal -> {
                // Darkening the original ink a second time hides it on the selected cell.
                val digit = if (game === Towers) 2 else 3
                val pencil = if (game === Keen) 6 else 5
                if (isDark) {
                    mapped[digit] = DARK_SAGE
                    mapped[pencil] = blendArgb(DARK_INDIGO, DARK_INK, 0.3f)
                }
            }
            Solo -> {
                mapped[5] = if (isDark) DARK_SAGE else LIGHT_SAGE
                mapped[8] = if (isDark) DARK_INDIGO else LIGHT_INDIGO
                mapped[9] = if (isDark) DARK_AMBER else LIGHT_INK_MUTED
            }
        }
        return ResolvedBoardPalette(
            isDark = isDark,
            surfaceArgb = if (isDark) DARK_PAPER else LIGHT_PAPER,
            inkArgb = if (isDark) DARK_INK else LIGHT_INK,
            accentArgb = if (isDark) DARK_TERRACOTTA else LIGHT_TERRACOTTA,
            errorArgb = if (isDark) DARK_CRIMSON else LIGHT_CRIMSON,
            spotlightScrimArgb = if (isDark) 0x420A0805.toInt() else 0x261F1C18.toInt(),
            colours = mapped,
            // Pearl shares black fills with loop segments, crosses and outlines.
            circleFillIndex = if (game === Pearl && isDark) 3 else -1,
            circleFillArgb = LIGHT_INK,
        )
    }

    private fun mapColorBySemanticRole(r: Float, g: Float, b: Float, isDark: Boolean): Int {
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val chroma = maxC - minC
        val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b

        // Neutral / achromatic roles (paper, wells, grid lines, ink)
        if (chroma < 0.14f) {
            return when {
                lum < 0.18f -> if (isDark) DARK_INK else LIGHT_INK
                lum < 0.45f -> if (isDark) DARK_INK_MUTED else LIGHT_INK_MUTED
                lum < 0.70f -> if (isDark) DARK_GRID else LIGHT_GRID
                lum < 0.86f -> if (isDark) DARK_PAPER_WELL else LIGHT_PAPER_WELL
                lum < 0.94f -> if (isDark) DARK_PAPER_SUBTLE else LIGHT_PAPER_SUBTLE
                else -> if (isDark) DARK_CARD else LIGHT_WHITE_CARD
            }
        }

        // Chromatic roles: 10 distinct harmonious hues + pastel/deep tone preservation
        val isPastel = minC > 0.52f && lum > 0.70f
        val isDeep = maxC < 0.58f && lum < 0.35f
        val hueDeg = computeHueDegrees(r, g, b, maxC, chroma)
        val base = when {
            hueDeg < 14f || hueDeg >= 344f -> if (isDark) DARK_CRIMSON else LIGHT_CRIMSON
            hueDeg < 38f -> if (isDark) DARK_TERRACOTTA else LIGHT_TERRACOTTA
            hueDeg < 66f -> if (isDark) DARK_AMBER else LIGHT_AMBER
            hueDeg < 100f -> if (isDark) DARK_OLIVE else LIGHT_OLIVE
            hueDeg < 156f -> if (isDark) DARK_SAGE else LIGHT_SAGE
            hueDeg < 198f -> if (isDark) DARK_TEAL else LIGHT_TEAL
            hueDeg < 232f -> if (isDark) DARK_COBALT else LIGHT_COBALT
            hueDeg < 268f -> if (isDark) DARK_INDIGO else LIGHT_INDIGO
            hueDeg < 312f -> if (isDark) DARK_PLUM else LIGHT_PLUM
            else -> if (isDark) DARK_ROSE else LIGHT_ROSE
        }
        return when {
            isPastel -> blendArgb(base, if (isDark) DARK_PAPER_SUBTLE else LIGHT_PAPER, if (isDark) 0.58f else 0.68f)
            isDeep -> blendArgb(base, if (isDark) DARK_PAPER else LIGHT_INK, if (isDark) 0.36f else 0.28f)
            else -> base
        }
    }

    private fun computeHueDegrees(r: Float, g: Float, b: Float, maxC: Float, chroma: Float): Float {
        if (chroma <= 1e-5f) return 0f
        val raw = when {
            abs(maxC - r) < 1e-5f -> ((g - b) / chroma) % 6f
            abs(maxC - g) < 1e-5f -> ((b - r) / chroma) + 2f
            else -> ((r - g) / chroma) + 4f
        }
        val deg = raw * 60f
        return if (deg < 0f) deg + 360f else deg
    }

    private fun blendArgb(fg: Int, bg: Int, bgWeight: Float): Int {
        val fgWeight = 1f - bgWeight
        val r = (((fg ushr 16) and 0xFF) * fgWeight + ((bg ushr 16) and 0xFF) * bgWeight).toInt()
        val g = (((fg ushr 8) and 0xFF) * fgWeight + ((bg ushr 8) and 0xFF) * bgWeight).toInt()
        val b = ((fg and 0xFF) * fgWeight + (bg and 0xFF) * bgWeight).toInt()
        return (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
    }
}
