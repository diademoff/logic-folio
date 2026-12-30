package com.logicfolio.app.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.logicfolio.showcase.PuzzleCategory

/**
 * Five curated editorial accent families mapping each [PuzzleCategory] to warm, harmonious
 * ink tones (terracotta, slate-indigo, botanical emerald, burnished ochre, dusty plum) that
 * tint puzzle covers, event-driven Play auras, and Hanko victory seals.
 */
@Immutable
data class CategoryAccentSpec(
    val lightAccent: Color,
    val darkAccent: Color,
    val lightAura: Color,
    val darkAura: Color,
) {
    fun accent(darkFraction: Float): Color = lerp(lightAccent, darkAccent, darkFraction.coerceIn(0f, 1f))
    fun aura(darkFraction: Float): Color = lerp(lightAura, darkAura, darkFraction.coerceIn(0f, 1f))
}

object FolioCategoryAccents {
    private val deduction = CategoryAccentSpec(
        lightAccent = Color(0xFFB53B22),
        darkAccent = Color(0xFFEA7E63),
        lightAura = Color(0xFFDB6A4D),
        darkAura = Color(0xFFCF5C40),
    )
    private val loopsAndLinks = CategoryAccentSpec(
        lightAccent = Color(0xFF385E7A),
        darkAccent = Color(0xFF7FA8CE),
        lightAura = Color(0xFF4F7CA0),
        darkAura = Color(0xFF49759E),
    )
    private val numbers = CategoryAccentSpec(
        lightAccent = Color(0xFF256B49),
        darkAccent = Color(0xFF6EC496),
        lightAura = Color(0xFF3A8F65),
        darkAura = Color(0xFF2F845A),
    )
    private val regions = CategoryAccentSpec(
        lightAccent = Color(0xFF8C5715),
        darkAccent = Color(0xFFE5B35A),
        lightAura = Color(0xFFC48635),
        darkAura = Color(0xFFB87C2D),
    )
    private val spatial = CategoryAccentSpec(
        lightAccent = Color(0xFF7C4470),
        darkAccent = Color(0xFFC78BB8),
        lightAura = Color(0xFF9F5E91),
        darkAura = Color(0xFF935185),
    )

    fun of(category: PuzzleCategory): CategoryAccentSpec = when (category) {
        PuzzleCategory.DEDUCTION -> deduction
        PuzzleCategory.LOOPS_AND_LINKS -> loopsAndLinks
        PuzzleCategory.NUMBERS -> numbers
        PuzzleCategory.REGIONS -> regions
        PuzzleCategory.SPATIAL -> spatial
    }

    fun accent(category: PuzzleCategory, darkFraction: Float): Color = of(category).accent(darkFraction)

    fun aura(category: PuzzleCategory, darkFraction: Float): Color = of(category).aura(darkFraction)
}
