package com.logicfolio.app.ui

import androidx.annotation.StringRes
import com.logicfolio.app.R
import com.logicfolio.showcase.TextKey

/**
 * Exhaustive mapping from pure-JVM [TextKey] identifiers to localized Android string resources.
 *
 * Verified by `TextKeyCompletenessTest` so missing keys fail the JVM unit test suite immediately.
 */
object TextKeyResolver {

    private val table: Map<String, Int> = mapOf(
        "game_mines_title" to R.string.game_mines_title,
        "game_mines_tagline" to R.string.game_mines_tagline,
        "game_loopy_title" to R.string.game_loopy_title,
        "game_loopy_tagline" to R.string.game_loopy_tagline,
        "game_bridges_title" to R.string.game_bridges_title,
        "game_bridges_tagline" to R.string.game_bridges_tagline,
        "game_net_title" to R.string.game_net_title,
        "game_net_tagline" to R.string.game_net_tagline,
        "game_solo_title" to R.string.game_solo_title,
        "game_solo_tagline" to R.string.game_solo_tagline,
        "game_tents_title" to R.string.game_tents_title,
        "game_tents_tagline" to R.string.game_tents_tagline,
        "game_slant_title" to R.string.game_slant_title,
        "game_slant_tagline" to R.string.game_slant_tagline,
        "game_galaxies_title" to R.string.game_galaxies_title,
        "game_galaxies_tagline" to R.string.game_galaxies_tagline,
        "action_reveal" to R.string.action_reveal,
        "action_flag" to R.string.action_flag,
        "action_line" to R.string.action_line,
        "action_cross" to R.string.action_cross,
        "action_bridge" to R.string.action_bridge,
        "action_mark" to R.string.action_mark,
        "action_rotate_left" to R.string.action_rotate_left,
        "action_lock" to R.string.action_lock,
        "action_number" to R.string.action_number,
        "action_pencil" to R.string.action_pencil,
        "action_tent" to R.string.action_tent,
        "action_grass" to R.string.action_grass,
        "action_backslash" to R.string.action_backslash,
        "action_slash" to R.string.action_slash,
        "action_wall" to R.string.action_wall,
        "tut_hint_use_flag" to R.string.tut_hint_use_flag,
        "tut_hint_tap_spotlight" to R.string.tut_hint_tap_spotlight,
        "tut_hint_drag_islands" to R.string.tut_hint_drag_islands,
        "tut_hint_select_and_type" to R.string.tut_hint_select_and_type,
        "tut_hint_tap_border" to R.string.tut_hint_tap_border,
        "tut_mines_s1_explain" to R.string.tut_mines_s1_explain,
        "tut_mines_s2_explain" to R.string.tut_mines_s2_explain,
        "tut_loopy_s1_explain" to R.string.tut_loopy_s1_explain,
        "tut_loopy_s2_explain" to R.string.tut_loopy_s2_explain,
        "tut_bridges_s1_explain" to R.string.tut_bridges_s1_explain,
        "tut_net_s1_explain" to R.string.tut_net_s1_explain,
        "tut_solo_s1_explain" to R.string.tut_solo_s1_explain,
        "tut_tents_s1_explain" to R.string.tut_tents_s1_explain,
        "tut_tents_s2_explain" to R.string.tut_tents_s2_explain,
        "tut_slant_s1_explain" to R.string.tut_slant_s1_explain,
        "tut_slant_s2_explain" to R.string.tut_slant_s2_explain,
        "tut_galaxies_s1_explain" to R.string.tut_galaxies_s1_explain,
        "tut_mines_s1_title" to R.string.tut_mines_s1_title,
        "tut_mines_s1_body" to R.string.tut_mines_s1_body,
        "tut_mines_s2_title" to R.string.tut_mines_s2_title,
        "tut_mines_s2_body" to R.string.tut_mines_s2_body,
        "tut_mines_s3_title" to R.string.tut_mines_s3_title,
        "tut_mines_s3_body" to R.string.tut_mines_s3_body,
        "tut_loopy_s1_title" to R.string.tut_loopy_s1_title,
        "tut_loopy_s1_body" to R.string.tut_loopy_s1_body,
        "tut_loopy_s2_title" to R.string.tut_loopy_s2_title,
        "tut_loopy_s2_body" to R.string.tut_loopy_s2_body,
        "tut_loopy_s3_title" to R.string.tut_loopy_s3_title,
        "tut_loopy_s3_body" to R.string.tut_loopy_s3_body,
        "tut_bridges_s1_title" to R.string.tut_bridges_s1_title,
        "tut_bridges_s1_body" to R.string.tut_bridges_s1_body,
        "tut_bridges_s2_title" to R.string.tut_bridges_s2_title,
        "tut_bridges_s2_body" to R.string.tut_bridges_s2_body,
        "tut_net_s1_title" to R.string.tut_net_s1_title,
        "tut_net_s1_body" to R.string.tut_net_s1_body,
        "tut_net_s2_title" to R.string.tut_net_s2_title,
        "tut_net_s2_body" to R.string.tut_net_s2_body,
        "tut_solo_s1_title" to R.string.tut_solo_s1_title,
        "tut_solo_s1_body" to R.string.tut_solo_s1_body,
        "tut_solo_s2_title" to R.string.tut_solo_s2_title,
        "tut_solo_s2_body" to R.string.tut_solo_s2_body,
        "tut_tents_s1_title" to R.string.tut_tents_s1_title,
        "tut_tents_s1_body" to R.string.tut_tents_s1_body,
        "tut_tents_s2_title" to R.string.tut_tents_s2_title,
        "tut_tents_s2_body" to R.string.tut_tents_s2_body,
        "tut_tents_s3_title" to R.string.tut_tents_s3_title,
        "tut_tents_s3_body" to R.string.tut_tents_s3_body,
        "tut_slant_s1_title" to R.string.tut_slant_s1_title,
        "tut_slant_s1_body" to R.string.tut_slant_s1_body,
        "tut_slant_s2_title" to R.string.tut_slant_s2_title,
        "tut_slant_s2_body" to R.string.tut_slant_s2_body,
        "tut_slant_s3_title" to R.string.tut_slant_s3_title,
        "tut_slant_s3_body" to R.string.tut_slant_s3_body,
        "tut_galaxies_s1_title" to R.string.tut_galaxies_s1_title,
        "tut_galaxies_s1_body" to R.string.tut_galaxies_s1_body,
        "tut_galaxies_s2_title" to R.string.tut_galaxies_s2_title,
        "tut_galaxies_s2_body" to R.string.tut_galaxies_s2_body,
    ) + TextKeyTablesWave23.entries + TextKeyTablesWave45.entries

    @StringRes
    fun resolve(key: TextKey): Int =
        table[key.value] ?: error("Unmapped TextKey: ${key.value}")

    fun hasKey(key: TextKey): Boolean = key.value in table

    fun formatElapsed(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val mins = safe / 60
        val secs = safe % 60
        return "%d:%02d".format(mins, secs)
    }
}
