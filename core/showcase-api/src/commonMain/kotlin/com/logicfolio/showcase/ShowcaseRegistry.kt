package com.logicfolio.showcase

import name.boyle.chris.sgtpuzzles.engine.Bridges
import name.boyle.chris.sgtpuzzles.engine.Galaxies
import name.boyle.chris.sgtpuzzles.engine.Loopy
import name.boyle.chris.sgtpuzzles.engine.Mines
import name.boyle.chris.sgtpuzzles.engine.Net
import name.boyle.chris.sgtpuzzles.engine.Slant
import name.boyle.chris.sgtpuzzles.engine.Solo
import name.boyle.chris.sgtpuzzles.engine.Tents

/**
 * Single curated registry of all 40 puzzles exposed in Logic Folio.
 *
 * Every game here ships with a verified Warm Paper & Ink light/dark palette,
 * a playable mini-board tutorial, and full 4-locale copy.
 */
object ShowcaseRegistry {

    val all: List<ShowcaseGame> = listOf(
        ShowcaseGame(
            game = Mines,
            displayTitleKey = TextKey("game_mines_title"),
            taglineKey = TextKey("game_mines_tagline"),
            category = PuzzleCategory.DEDUCTION,
            inputMode = BoardInputMode.NATIVE_ENGINE_DRAG,
            paletteMapper = WarmPaperPaletteMapper,
            tutorial = ShowcaseTutorials.mines,
            primaryActionLabelKey = TextKey("action_reveal"),
            secondaryActionLabelKey = TextKey("action_flag"),
        ),
        ShowcaseGame(
            game = Loopy,
            displayTitleKey = TextKey("game_loopy_title"),
            taglineKey = TextKey("game_loopy_tagline"),
            category = PuzzleCategory.LOOPS_AND_LINKS,
            inputMode = BoardInputMode.MULTI_CELL_PAINT,
            paletteMapper = WarmPaperPaletteMapper,
            tutorial = ShowcaseTutorials.loopy,
            primaryActionLabelKey = TextKey("action_line"),
            secondaryActionLabelKey = TextKey("action_cross"),
        ),
        ShowcaseGame(
            game = Bridges,
            displayTitleKey = TextKey("game_bridges_title"),
            taglineKey = TextKey("game_bridges_tagline"),
            category = PuzzleCategory.LOOPS_AND_LINKS,
            inputMode = BoardInputMode.NATIVE_ENGINE_DRAG,
            paletteMapper = WarmPaperPaletteMapper,
            tutorial = ShowcaseTutorials.bridges,
            primaryActionLabelKey = TextKey("action_bridge"),
            secondaryActionLabelKey = TextKey("action_mark"),
        ),
        ShowcaseGame(
            game = Net,
            displayTitleKey = TextKey("game_net_title"),
            taglineKey = TextKey("game_net_tagline"),
            category = PuzzleCategory.LOOPS_AND_LINKS,
            inputMode = BoardInputMode.NATIVE_ENGINE_DRAG,
            paletteMapper = WarmPaperPaletteMapper,
            tutorial = ShowcaseTutorials.net,
            primaryActionLabelKey = TextKey("action_rotate_left"),
            secondaryActionLabelKey = TextKey("action_lock"),
        ),
        ShowcaseGame(
            game = Solo,
            displayTitleKey = TextKey("game_solo_title"),
            taglineKey = TextKey("game_solo_tagline"),
            category = PuzzleCategory.NUMBERS,
            inputMode = BoardInputMode.TAP_ONLY,
            paletteMapper = WarmPaperPaletteMapper,
            tutorial = ShowcaseTutorials.solo,
            primaryActionLabelKey = TextKey("action_number"),
            secondaryActionLabelKey = TextKey("action_pencil"),
        ),
        ShowcaseGame(
            game = Tents,
            displayTitleKey = TextKey("game_tents_title"),
            taglineKey = TextKey("game_tents_tagline"),
            category = PuzzleCategory.DEDUCTION,
            inputMode = BoardInputMode.MULTI_CELL_PAINT,
            paletteMapper = WarmPaperPaletteMapper,
            tutorial = ShowcaseTutorials.tents,
            primaryActionLabelKey = TextKey("action_tent"),
            secondaryActionLabelKey = TextKey("action_grass"),
        ),
        ShowcaseGame(
            game = Slant,
            displayTitleKey = TextKey("game_slant_title"),
            taglineKey = TextKey("game_slant_tagline"),
            category = PuzzleCategory.LOOPS_AND_LINKS,
            inputMode = BoardInputMode.MULTI_CELL_PAINT,
            paletteMapper = WarmPaperPaletteMapper,
            tutorial = ShowcaseTutorials.slant,
            primaryActionLabelKey = TextKey("action_backslash"),
            secondaryActionLabelKey = TextKey("action_slash"),
        ),
        ShowcaseGame(
            game = Galaxies,
            displayTitleKey = TextKey("game_galaxies_title"),
            taglineKey = TextKey("game_galaxies_tagline"),
            category = PuzzleCategory.REGIONS,
            inputMode = BoardInputMode.NATIVE_ENGINE_DRAG,
            paletteMapper = WarmPaperPaletteMapper,
            tutorial = ShowcaseTutorials.galaxies,
            primaryActionLabelKey = TextKey("action_wall"),
            secondaryActionLabelKey = TextKey("action_mark"),
        ),
    ) + ShowcaseWaveEntries.wave2To5

    private val byBackendName: Map<String, ShowcaseGame> = all.associateBy { it.backendName }

    fun byBackend(backendName: String): ShowcaseGame? = byBackendName[backendName]

    /** All [TextKey]s referenced across registry metadata and every tutorial lesson. */
    fun allTextKeys(): Set<TextKey> = buildSet {
        for (item in all) {
            add(item.displayTitleKey)
            add(item.taglineKey)
            add(item.primaryActionLabelKey)
            add(item.secondaryActionLabelKey)
            for (step in item.tutorial.steps) {
                add(step.titleKey)
                add(step.bodyKey)
                step.explainKey?.let(::add)
                step.wrongMoveHintKey?.let(::add)
            }
        }
    }
}
