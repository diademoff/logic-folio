package com.logicfolio.app.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.logicfolio.app.R

/** Keep the engine's exact labels and choice order intact when sending edits back. */
@Composable
internal fun configLabel(name: String): String {
    val id = configLabelId(name) ?: return name
    return stringResource(id)
}

private val presetTerms = Regex(
    """Penrose \((?:kite/dart|rhombs)\)|multiplication only|strip clues|rows only|free ends|regions of size|[A-Za-z-]+""",
)

/** Preset titles reuse the option labels, preserving dimensions and opaque parameter codes. */
@Composable
internal fun localizedPresetTitle(raw: String): String {
    val resources = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    return remember(raw, locale, resources) {
        if (locale == null || locale.language == "en") return@remember raw
        val title = EngineTextLocalizer.localizePreset(raw, locale).removePrefix("Size: ").removeSuffix(" blocks")
        presetTerms.replace(title) { term ->
            val id = configLabelId(term.value)
            if (id == null) term.value else resources.getString(id)
        }
    }
}

@StringRes
private fun configLabelId(name: String): Int? =
    when (name) {
        "Width" -> R.string.config_width
        "Height" -> R.string.config_height
        "Width / top" -> R.string.config_width_top
        "Height / bottom" -> R.string.config_height_bottom
        "Mines" -> R.string.config_mines
        "Ensure solubility" -> R.string.config_soluble
        "Colours", "No. of colours" -> R.string.config_colours
        "Extra moves permitted" -> R.string.config_moves
        "Grid size" -> R.string.config_grid
        "Grid type" -> R.string.config_cells
        "Difficulty" -> R.string.config_level
        "Barrier probability" -> R.string.config_barrier
        "Walls wrap around" -> R.string.config_wrap
        "Ensure unique solution" -> R.string.config_unique
        "Number of points" -> R.string.config_points
        "%age of black squares" -> R.string.config_black
        "%age of island squares" -> R.string.config_islands
        "Expansion factor" -> R.string.config_expansion
        "Expansion factor (%age)" -> R.string.config_expansion_percent
        "Max. bridges per direction" -> R.string.config_bridges
        "Allow loops" -> R.string.config_loops
        "Shape type" -> R.string.config_shape
        "Board type" -> R.string.config_board
        "Symmetry" -> R.string.config_symmetry
        "Mode" -> R.string.config_mode
        "Type of solid" -> R.string.config_solid
        "Size (s*s)" -> R.string.config_size
        "Regions" -> R.string.config_regions
        "Region size" -> R.string.config_region_size
        "No. of balls" -> R.string.config_balls
        "Number of shuffling moves" -> R.string.config_shuffles
        "Rotating block size" -> R.string.config_blocks
        "Columns of sub-blocks" -> R.string.config_columns
        "Rows of sub-blocks" -> R.string.config_rows
        "\"X\" (require every number in each main diagonal)" -> R.string.config_diagonal
        "Jigsaw (irregularly shaped sub-blocks)" -> R.string.config_irregular
        "Killer (digit sums)" -> R.string.config_sums
        "Guesses" -> R.string.config_guesses
        "Pegs per guess" -> R.string.config_pegs
        "Allow blanks" -> R.string.config_blanks
        "Allow duplicates" -> R.string.config_duplicates
        "Allow unsoluble" -> R.string.config_unsolvable
        "Disallow consecutive 1 clues" -> R.string.config_ones
        "Aggressive generation (longer)" -> R.string.config_slow
        "Maximum number on dominoes" -> R.string.config_dominoes
        "Multiplication only" -> R.string.config_multiply
        "One number per row" -> R.string.config_one_per_row
        "Orientation matters" -> R.string.config_orientation
        "Scoring system" -> R.string.config_scoring
        "Start and end in corners" -> R.string.config_corners
        "Strip clues" -> R.string.config_strip
        "Unique rows and columns" -> R.string.config_unique_lines
        "Easy" -> R.string.config_easy
        "Normal" -> R.string.config_normal
        "Medium" -> R.string.config_medium
        "Tricky" -> R.string.config_tricky
        "Hard" -> R.string.config_hard
        "Extreme" -> R.string.config_extreme
        "Unreasonable" -> R.string.config_unreasonable
        "Trivial" -> R.string.config_trivial
        "Basic" -> R.string.config_basic
        "Advanced" -> R.string.config_advanced
        "Intermediate" -> R.string.config_intermediate
        "Ambiguous" -> R.string.config_ambiguous
        "Recursive" -> R.string.config_recursive
        "None" -> R.string.config_none
        "Unequal" -> R.string.config_unequal
        "Adjacent" -> R.string.config_adjacent
        "2-way rotation", "2-way rotational" -> R.string.config_rotate_two
        "4-way rotation", "4-way rotational" -> R.string.config_rotate_four
        "2-way mirror" -> R.string.config_mirror_two
        "4-way mirror" -> R.string.config_mirror_four
        "8-way mirror" -> R.string.config_mirror_eight
        "2-way diagonal mirror" -> R.string.config_mirror_diagonal
        "4-way diagonal mirror" -> R.string.config_mirror_both
        "Cube" -> R.string.config_cube
        "Tetrahedron" -> R.string.config_tetra
        "Octahedron" -> R.string.config_octa
        "Icosahedron" -> R.string.config_icosa
        "Cross" -> R.string.config_cross
        "Crosses" -> R.string.config_crosses
        "Random" -> R.string.config_random
        "Squares" -> R.string.config_square
        "Triangular" -> R.string.config_triangle
        "Honeycomb" -> R.string.config_honeycomb
        "Snub-Square" -> R.string.config_snub
        "Cairo" -> R.string.config_cairo
        "Great-Hexagonal" -> R.string.config_hex
        "Octagon" -> R.string.config_octagon
        "Octagonal" -> R.string.config_octagonal
        "Kites" -> R.string.config_kites
        "Floret" -> R.string.config_floret
        "Dodecagonal" -> R.string.config_dodeca
        "Great-Dodecagonal" -> R.string.config_big_dodeca
        "Great-Great-Dodecagonal" -> R.string.config_giant_dodeca
        "Penrose (kite/dart)" -> R.string.config_penrose_kite
        "Penrose (rhombs)" -> R.string.config_penrose_rhomb
        "Kagome" -> R.string.config_kagome
        "Compass-Dodecagonal" -> R.string.config_compass
        "Hats" -> R.string.config_hats
        "Spectres" -> R.string.config_spectres
        "Jigsaw" -> R.string.config_irregular
        "Killer" -> R.string.config_sums
        "regions of size" -> R.string.config_region_size
        "strip clues" -> R.string.config_strip
        "multiplication only" -> R.string.config_multiply
        "wrapping" -> R.string.preset_wrapping
        "points" -> R.string.preset_points
        "balls" -> R.string.preset_balls
        "rows only" -> R.string.preset_rows
        "orientable" -> R.string.preset_orientation
        "rotating" -> R.string.preset_blocks
        "free ends" -> R.string.preset_ends
        "Order" -> R.string.preset_order
        "normal" -> R.string.preset_normal
        "regions" -> R.string.preset_regions
        "Standard" -> R.string.preset_standard
        "Super" -> R.string.preset_super
        else -> null
    }
