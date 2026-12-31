package com.logicfolio.app.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Calibrated Warm Paper & Ink (Light) and Deep Graphite Slate (Dark) vector board tokens
 * shared by all 8 native 120 FPS puzzle renderers.
 */
@Immutable
data class BoardVisualTheme(
    val isDark: Boolean,
    val canvasBg: Color,
    val boardCard: Color,
    val boardShadow: Color,
    val tileRaised: Color,
    val tileRaisedTop: Color,
    val tileShadow: Color,
    val tileWell: Color,
    val tileLocked: Color,
    val tileSelected: Color,
    val tilePeerHighlight: Color,
    val tileSameValue: Color,
    val gridLine: Color,
    val gridLineStrong: Color,
    val ink: Color,
    val inkMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val indigo: Color,
    val indigoSoft: Color,
    val sage: Color,
    val sageSoft: Color,
    val amber: Color,
    val amberSoft: Color,
    val error: Color,
    val errorSoft: Color,
    val trunk: Color,
    val mineNumbers: List<Color>,
    val floodColors: List<Color>,
    val scrim: Color,
)

object BoardVisualThemes {

    val Light = BoardVisualTheme(
        isDark = false,
        canvasBg = Color(0xFFF2ECE2),
        boardCard = Color(0xFFEBE4D7),
        boardShadow = Color(0x201F1A14),
        tileRaised = Color(0xFFFBF8F2),
        tileRaisedTop = Color(0xFFFFFFFF),
        tileShadow = Color(0x2E3A3126),
        tileWell = Color(0xFFD1C4B1),
        tileLocked = Color(0xFFE7DFD2),
        tileSelected = Color(0xFFF8DFD8),
        tilePeerHighlight = Color(0xFFF3ECE1),
        tileSameValue = Color(0xFFE0ECF6),
        gridLine = Color(0xFF918574),
        gridLineStrong = Color(0xFF4F473E),
        ink = Color(0xFF1F1C18),
        inkMuted = Color(0xFF8C8274),
        accent = Color(0xFFC84B31),
        accentSoft = Color(0xFFF6DCD5),
        indigo = Color(0xFF2B5B84),
        indigoSoft = Color(0xFFD7E6F3),
        sage = Color(0xFF226643),
        sageSoft = Color(0xFFD3EBD9),
        amber = Color(0xFF9C651C),
        amberSoft = Color(0xFFF4E4C6),
        error = Color(0xFFBA2D2D),
        errorSoft = Color(0xFFFADADA),
        trunk = Color(0xFF7B563A),
        mineNumbers = listOf(
            Color(0xFF3E5A78), // 1 - warm slate-indigo
            Color(0xFF2D6B4F), // 2 - warm botanical sage
            Color(0xFFC4452B), // 3 - editorial terracotta
            Color(0xFF6B4278), // 4 - deep plum
            Color(0xFF9C3226), // 5 - crimson umber
            Color(0xFF246B6E), // 6 - deep petrol
            Color(0xFF2E2A25), // 7 - warm charcoal ink
            Color(0xFF6B655D), // 8 - warm stone
        ),
        floodColors = listOf(
            Color(0xFFD14B38), // 0 terracotta red
            Color(0xFFE3B23C), // 1 saffron gold
            Color(0xFF3D8C63), // 2 botanical emerald
            Color(0xFF426E99), // 3 slate cobalt
            Color(0xFFE07A3D), // 4 burnt tangerine
            Color(0xFF845596), // 5 dusty plum
            Color(0xFF8C6244), // 6 warm umber
            Color(0xFF5FA6BD), // 7 mist cyan
            Color(0xFF7FA858), // 8 olive moss
            Color(0xFFC96A8B), // 9 antique rose
        ),
        scrim = Color(0x261F1C18),
    )

    val Dark = BoardVisualTheme(
        isDark = true,
        canvasBg = Color(0xFF0C0B0B),
        boardCard = Color(0xFF24211F),
        boardShadow = Color(0x66000000),
        tileRaised = Color(0xFF544E48),
        tileRaisedTop = Color(0xFF70675D),
        tileShadow = Color(0x6E070605),
        tileWell = Color(0xFF121110),
        tileLocked = Color(0xFF26221D),
        tileSelected = Color(0xFF4D261D),
        tilePeerHighlight = Color(0xFF25211C),
        tileSameValue = Color(0xFF1F364B),
        gridLine = Color(0xFF82786C),
        gridLineStrong = Color(0xFFC3B9AB),
        ink = Color(0xFFF3ECE1),
        inkMuted = Color(0xFFABA193),
        accent = Color(0xFFEA7E63),
        accentSoft = Color(0xFF4E241A),
        indigo = Color(0xFF84B0DC),
        indigoSoft = Color(0xFF1D364D),
        sage = Color(0xFF76C498),
        sageSoft = Color(0xFF193B28),
        amber = Color(0xFFE6B357),
        amberSoft = Color(0xFF423318),
        error = Color(0xFFEF6B6B),
        errorSoft = Color(0xFF4F1B1B),
        trunk = Color(0xFFA87D58),
        mineNumbers = listOf(
            Color(0xFF8FB4D9), // 1 - warm mist-slate
            Color(0xFF82C49E), // 2 - warm sage
            Color(0xFFEA8467), // 3 - warm terracotta
            Color(0xFFC19AD9), // 4 - muted plum
            Color(0xFFEB7575), // 5 - coral crimson
            Color(0xFF6FBAC0), // 6 - soft petrol
            Color(0xFFF3ECE1), // 7 - warm ivory ink
            Color(0xFFA69E93), // 8 - warm stone
        ),
        floodColors = listOf(
            Color(0xFFE36B58), // 0 terracotta red
            Color(0xFFECC15B), // 1 saffron gold
            Color(0xFF5FB084), // 2 botanical emerald
            Color(0xFF6B97C4), // 3 slate cobalt
            Color(0xFFEB9359), // 4 burnt tangerine
            Color(0xFFA97EBD), // 5 dusty plum
            Color(0xFFB08565), // 6 warm umber
            Color(0xFF7CC0D6), // 7 mist cyan
            Color(0xFF9AC274), // 8 olive moss
            Color(0xFFDC87A5), // 9 antique rose
        ),
        scrim = Color(0x420A0805),
    )

    fun of(isDark: Boolean): BoardVisualTheme = if (isDark) Dark else Light

    fun lerp(darkFraction: Float): BoardVisualTheme {
        val t = darkFraction.coerceIn(0f, 1f)
        if (t <= 0.001f) return Light
        if (t >= 0.999f) return Dark
        val a = Light
        val b = Dark
        return BoardVisualTheme(
            isDark = t >= 0.5f,
            canvasBg = androidx.compose.ui.graphics.lerp(a.canvasBg, b.canvasBg, t),
            boardCard = androidx.compose.ui.graphics.lerp(a.boardCard, b.boardCard, t),
            boardShadow = androidx.compose.ui.graphics.lerp(a.boardShadow, b.boardShadow, t),
            tileRaised = androidx.compose.ui.graphics.lerp(a.tileRaised, b.tileRaised, t),
            tileRaisedTop = androidx.compose.ui.graphics.lerp(a.tileRaisedTop, b.tileRaisedTop, t),
            tileShadow = androidx.compose.ui.graphics.lerp(a.tileShadow, b.tileShadow, t),
            tileWell = androidx.compose.ui.graphics.lerp(a.tileWell, b.tileWell, t),
            tileLocked = androidx.compose.ui.graphics.lerp(a.tileLocked, b.tileLocked, t),
            tileSelected = androidx.compose.ui.graphics.lerp(a.tileSelected, b.tileSelected, t),
            tilePeerHighlight = androidx.compose.ui.graphics.lerp(a.tilePeerHighlight, b.tilePeerHighlight, t),
            tileSameValue = androidx.compose.ui.graphics.lerp(a.tileSameValue, b.tileSameValue, t),
            gridLine = androidx.compose.ui.graphics.lerp(a.gridLine, b.gridLine, t),
            gridLineStrong = androidx.compose.ui.graphics.lerp(a.gridLineStrong, b.gridLineStrong, t),
            ink = androidx.compose.ui.graphics.lerp(a.ink, b.ink, t),
            inkMuted = androidx.compose.ui.graphics.lerp(a.inkMuted, b.inkMuted, t),
            accent = androidx.compose.ui.graphics.lerp(a.accent, b.accent, t),
            accentSoft = androidx.compose.ui.graphics.lerp(a.accentSoft, b.accentSoft, t),
            indigo = androidx.compose.ui.graphics.lerp(a.indigo, b.indigo, t),
            indigoSoft = androidx.compose.ui.graphics.lerp(a.indigoSoft, b.indigoSoft, t),
            sage = androidx.compose.ui.graphics.lerp(a.sage, b.sage, t),
            sageSoft = androidx.compose.ui.graphics.lerp(a.sageSoft, b.sageSoft, t),
            amber = androidx.compose.ui.graphics.lerp(a.amber, b.amber, t),
            amberSoft = androidx.compose.ui.graphics.lerp(a.amberSoft, b.amberSoft, t),
            error = androidx.compose.ui.graphics.lerp(a.error, b.error, t),
            errorSoft = androidx.compose.ui.graphics.lerp(a.errorSoft, b.errorSoft, t),
            trunk = androidx.compose.ui.graphics.lerp(a.trunk, b.trunk, t),
            mineNumbers = List(a.mineNumbers.size) { i ->
                androidx.compose.ui.graphics.lerp(a.mineNumbers[i], b.mineNumbers[i], t)
            },
            floodColors = List(a.floodColors.size) { i ->
                androidx.compose.ui.graphics.lerp(a.floodColors[i], b.floodColors[i], t)
            },
            scrim = androidx.compose.ui.graphics.lerp(a.scrim, b.scrim, t),
        )
    }
}
