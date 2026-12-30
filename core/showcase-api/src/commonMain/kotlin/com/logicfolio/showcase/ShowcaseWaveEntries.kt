package com.logicfolio.showcase

import name.boyle.chris.sgtpuzzles.engine.BlackBox
import name.boyle.chris.sgtpuzzles.engine.Cube
import name.boyle.chris.sgtpuzzles.engine.Dominosa
import name.boyle.chris.sgtpuzzles.engine.Fifteen
import name.boyle.chris.sgtpuzzles.engine.Filling
import name.boyle.chris.sgtpuzzles.engine.Flip
import name.boyle.chris.sgtpuzzles.engine.Flood
import name.boyle.chris.sgtpuzzles.engine.Game
import name.boyle.chris.sgtpuzzles.engine.Guess
import name.boyle.chris.sgtpuzzles.engine.Inertia
import name.boyle.chris.sgtpuzzles.engine.Keen
import name.boyle.chris.sgtpuzzles.engine.Lightup
import name.boyle.chris.sgtpuzzles.engine.Magnets
import name.boyle.chris.sgtpuzzles.engine.Map as MapGame
import name.boyle.chris.sgtpuzzles.engine.Mosaic
import name.boyle.chris.sgtpuzzles.engine.Netslide
import name.boyle.chris.sgtpuzzles.engine.Palisade
import name.boyle.chris.sgtpuzzles.engine.Pattern
import name.boyle.chris.sgtpuzzles.engine.Pearl
import name.boyle.chris.sgtpuzzles.engine.Pegs
import name.boyle.chris.sgtpuzzles.engine.Range
import name.boyle.chris.sgtpuzzles.engine.Rect
import name.boyle.chris.sgtpuzzles.engine.SameGame
import name.boyle.chris.sgtpuzzles.engine.Signpost
import name.boyle.chris.sgtpuzzles.engine.Singles
import name.boyle.chris.sgtpuzzles.engine.Sixteen
import name.boyle.chris.sgtpuzzles.engine.Towers
import name.boyle.chris.sgtpuzzles.engine.Tracks
import name.boyle.chris.sgtpuzzles.engine.Twiddle
import name.boyle.chris.sgtpuzzles.engine.Undead
import name.boyle.chris.sgtpuzzles.engine.Unequal
import name.boyle.chris.sgtpuzzles.engine.Unruly
import name.boyle.chris.sgtpuzzles.engine.Untangle

/** Curated metadata entries for Waves 2–5 (the remaining 32 games of the 40-puzzle collection). */
internal object ShowcaseWaveEntries {

    private fun entry(
        game: Game,
        key: String,
        cat: PuzzleCategory,
        mode: BoardInputMode,
        tutorial: TutorialLesson,
        primary: String,
        secondary: String? = null,
    ) = ShowcaseGame(
        game = game,
        displayTitleKey = TextKey("game_${key}_title"),
        taglineKey = TextKey("game_${key}_tagline"),
        category = cat,
        inputMode = mode,
        paletteMapper = WarmPaperPaletteMapper,
        tutorial = tutorial,
        primaryActionLabelKey = TextKey(primary),
        secondaryActionLabelKey = TextKey(secondary ?: primary),
        hasSecondaryAction = secondary != null,
    )

    val wave2To5: List<ShowcaseGame> = listOf(
        // Wave 2 — Deduction
        entry(Lightup, "lightup", PuzzleCategory.DEDUCTION, BoardInputMode.MULTI_CELL_PAINT, ShowcaseTutorialsWave2.lightup, "action_light", "action_mark"),
        entry(Pattern, "pattern", PuzzleCategory.DEDUCTION, BoardInputMode.MULTI_CELL_PAINT, ShowcaseTutorialsWave2.pattern, "action_black", "action_white"),
        entry(Unruly, "unruly", PuzzleCategory.DEDUCTION, BoardInputMode.MULTI_CELL_PAINT, ShowcaseTutorialsWave2.unruly, "action_black", "action_white"),
        entry(Mosaic, "mosaic", PuzzleCategory.DEDUCTION, BoardInputMode.MULTI_CELL_PAINT, ShowcaseTutorialsWave2.mosaic, "action_black", "action_white"),
        entry(Range, "range", PuzzleCategory.DEDUCTION, BoardInputMode.MULTI_CELL_PAINT, ShowcaseTutorialsWave2.range, "action_black", "action_mark"),
        entry(Singles, "singles", PuzzleCategory.DEDUCTION, BoardInputMode.MULTI_CELL_PAINT, ShowcaseTutorialsWave2.singles, "action_black", "action_mark"),
        entry(Magnets, "magnets", PuzzleCategory.DEDUCTION, BoardInputMode.TAP_ONLY, ShowcaseTutorialsWave2.magnets, "action_plus", "action_mark"),
        entry(Undead, "undead", PuzzleCategory.DEDUCTION, BoardInputMode.TAP_ONLY, ShowcaseTutorialsWave2.undead, "action_place", "action_pencil"),

        // Wave 3 — Numbers & Regions
        entry(Keen, "keen", PuzzleCategory.NUMBERS, BoardInputMode.TAP_ONLY, ShowcaseTutorialsWave3.keen, "action_number", "action_pencil"),
        entry(Towers, "towers", PuzzleCategory.NUMBERS, BoardInputMode.TAP_ONLY, ShowcaseTutorialsWave3.towers, "action_number", "action_pencil"),
        entry(Unequal, "unequal", PuzzleCategory.NUMBERS, BoardInputMode.TAP_ONLY, ShowcaseTutorialsWave3.unequal, "action_number", "action_pencil"),
        entry(Filling, "filling", PuzzleCategory.NUMBERS, BoardInputMode.TAP_ONLY, ShowcaseTutorialsWave3.filling, "action_number"),
        entry(Rect, "rect", PuzzleCategory.REGIONS, BoardInputMode.NATIVE_ENGINE_DRAG, ShowcaseTutorialsWave3.rect, "action_wall", "action_clear"),
        entry(Dominosa, "dominosa", PuzzleCategory.REGIONS, BoardInputMode.NATIVE_ENGINE_DRAG, ShowcaseTutorialsWave3.dominosa, "action_pair", "action_wall"),
        entry(Palisade, "palisade", PuzzleCategory.REGIONS, BoardInputMode.MULTI_CELL_PAINT, ShowcaseTutorialsWave3.palisade, "action_wall", "action_cross"),
        entry(MapGame, "map", PuzzleCategory.REGIONS, BoardInputMode.NATIVE_ENGINE_DRAG, ShowcaseTutorialsWave3.map, "action_colour", "action_pencil"),

        // Wave 4 — Loops, Links & Deduction
        entry(Pearl, "pearl", PuzzleCategory.LOOPS_AND_LINKS, BoardInputMode.NATIVE_ENGINE_DRAG, ShowcaseTutorialsWave4.pearl, "action_line", "action_cross"),
        entry(Tracks, "tracks", PuzzleCategory.LOOPS_AND_LINKS, BoardInputMode.NATIVE_ENGINE_DRAG, ShowcaseTutorialsWave4.tracks, "action_track", "action_cross"),
        entry(Signpost, "signpost", PuzzleCategory.LOOPS_AND_LINKS, BoardInputMode.NATIVE_ENGINE_DRAG, ShowcaseTutorialsWave4.signpost, "action_link", "action_slide_back"),
        entry(BlackBox, "blackbox", PuzzleCategory.DEDUCTION, BoardInputMode.NATIVE_ENGINE_DRAG, ShowcaseTutorialsWave4.blackbox, "action_ball", "action_lock"),
        entry(Untangle, "untangle", PuzzleCategory.LOOPS_AND_LINKS, BoardInputMode.NATIVE_ENGINE_DRAG, ShowcaseTutorialsWave4.untangle, "action_drag"),
        entry(Netslide, "netslide", PuzzleCategory.LOOPS_AND_LINKS, BoardInputMode.NATIVE_ENGINE_DRAG, ShowcaseTutorialsWave4.netslide, "action_slide", "action_slide_back"),
        entry(Guess, "guess", PuzzleCategory.DEDUCTION, BoardInputMode.NATIVE_ENGINE_DRAG, ShowcaseTutorialsWave4.guess, "action_place", "action_lock"),
        entry(Flood, "flood", PuzzleCategory.REGIONS, BoardInputMode.TAP_ONLY, ShowcaseTutorialsWave4.flood, "action_flood"),

        // Wave 5 — Spatial & Classic
        entry(Fifteen, "fifteen", PuzzleCategory.SPATIAL, BoardInputMode.NATIVE_ENGINE_DRAG, ShowcaseTutorialsWave5.fifteen, "action_slide"),
        entry(Sixteen, "sixteen", PuzzleCategory.SPATIAL, BoardInputMode.NATIVE_ENGINE_DRAG, ShowcaseTutorialsWave5.sixteen, "action_slide", "action_slide_back"),
        entry(Twiddle, "twiddle", PuzzleCategory.SPATIAL, BoardInputMode.TAP_ONLY, ShowcaseTutorialsWave5.twiddle, "action_rotate_ccw", "action_rotate_cw"),
        entry(Flip, "flip", PuzzleCategory.SPATIAL, BoardInputMode.TAP_ONLY, ShowcaseTutorialsWave5.flip, "action_flip"),
        entry(Cube, "cube", PuzzleCategory.SPATIAL, BoardInputMode.NATIVE_ENGINE_DRAG, ShowcaseTutorialsWave5.cube, "action_roll"),
        entry(Inertia, "inertia", PuzzleCategory.SPATIAL, BoardInputMode.NATIVE_ENGINE_DRAG, ShowcaseTutorialsWave5.inertia, "action_slide"),
        entry(Pegs, "pegs", PuzzleCategory.SPATIAL, BoardInputMode.NATIVE_ENGINE_DRAG, ShowcaseTutorialsWave5.pegs, "action_jump"),
        entry(SameGame, "samegame", PuzzleCategory.SPATIAL, BoardInputMode.TAP_ONLY, ShowcaseTutorialsWave5.samegame, "action_clear", "action_mark"),
    )
}
