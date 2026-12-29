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
        tileWell = Color(0xFFE3DACB),
        tileLocked = Color(0xFFE7DFD2),
        tileSelected = Color(0xFFF8DFD8),
        tilePeerHighlight = Color(0xFFF3ECE1),
        tileSameValue = Color(0xFFE0ECF6),
        gridLine = Color(0xFFD2C7B5),
        gridLineStrong = Color(0xFF5A5147),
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
            Color(0xFF2B5B84), // 1
            Color(0xFF256E48), // 2
            Color(0xFFC84B31), // 3
            Color(0xFF5D3F84), // 4
            Color(0xFF9C3226), // 5
            Color(0xFF1D7474), // 6
            Color(0xFF3A3530), // 7
            Color(0xFF6B655D), // 8
        ),
        scrim = Color(0x261F1C18),
    )

    val Dark = BoardVisualTheme(
        isDark = true,
        canvasBg = Color(0xFF17140F),
        boardCard = Color(0xFF211D17),
        boardShadow = Color(0x52000000),
        tileRaised = Color(0xFF312B22),
        tileRaisedTop = Color(0xFF3D362B),
        tileShadow = Color(0x5A0A0805),
        tileWell = Color(0xFF1A1611),
        tileLocked = Color(0xFF2A251D),
        tileSelected = Color(0xFF47251D),
        tilePeerHighlight = Color(0xFF29241C),
        tileSameValue = Color(0xFF1E374D),
        gridLine = Color(0xFF3C352B),
        gridLineStrong = Color(0xFF9A8F80),
        ink = Color(0xFFF3ECE1),
        inkMuted = Color(0xFF8C8173),
        accent = Color(0xFFEA7E63),
        accentSoft = Color(0xFF4E241A),
        indigo = Color(0xFF72B0E8),
        indigoSoft = Color(0xFF1D3952),
        sage = Color(0xFF70CC9A),
        sageSoft = Color(0xFF1A3D2A),
        amber = Color(0xFFE8B454),
        amberSoft = Color(0xFF423418),
        error = Color(0xFFEF6B6B),
        errorSoft = Color(0xFF4F1B1B),
        trunk = Color(0xFFA87D58),
        mineNumbers = listOf(
            Color(0xFF78B7F0), // 1
            Color(0xFF70CC9A), // 2
            Color(0xFFEA7E63), // 3
            Color(0xFFB993E0), // 4
            Color(0xFFEF6B6B), // 5
            Color(0xFF5FC2C2), // 6
            Color(0xFFF3ECE1), // 7
            Color(0xFFA8A095), // 8
        ),
        scrim = Color(0x420A0805),
    )

    fun of(isDark: Boolean): BoardVisualTheme = if (isDark) Dark else Light
}
