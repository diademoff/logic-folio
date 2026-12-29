package com.logicfolio.showcase

import name.boyle.chris.sgtpuzzles.engine.Buttons

/**
 * Curated interactive mini-tutorials for Wave 2 (8 deduction classics):
 * Light Up, Pattern, Unruly, Mosaic, Range, Singles, Magnets, Undead.
 */
object ShowcaseTutorialsWave2 {

    private fun tap(r: Int, c: Int, btn: Int = Buttons.LEFT_BUTTON) =
        ExpectedTutorialAction(UnitSelector.GridCell(r, c), btn)

    private fun typeAt(r: Int, c: Int, ch: Char) = listOf(
        tap(r, c, Buttons.LEFT_BUTTON),
        ExpectedTutorialAction(UnitSelector.GridCell(r, c), ch.code),
    )

    val lightup = TutorialLesson(
        id = "tutorial_lightup",
        backendName = "lightup",
        frozenGameId = "4x4:a3bBg0c",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_lightup_s1_title"),
                bodyKey = TextKey("tut_lightup_s1_body"),
                explainKey = TextKey("tut_lightup_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 2), UnitSelector.GridCell(1, 1)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 1)),
                expectedActions = listOf(tap(1, 1)),
                isStepSatisfied = cellContains(1, 1, "light"),
                wrongMoveHintKey = TextKey("tut_hint_tap_spotlight"),
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(1, 1)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_lightup_s2_title"),
                bodyKey = TextKey("tut_lightup_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(tap(1, 3), tap(2, 2), tap(3, 4)),
    )

    val pattern = TutorialLesson(
        id = "tutorial_pattern",
        backendName = "pattern",
        frozenGameId = "3x3:2/1/1.1/2/1/1.1",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_pattern_s1_title"),
                bodyKey = TextKey("tut_pattern_s1_body"),
                explainKey = TextKey("tut_pattern_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 2)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 2)),
                expectedActions = listOf(tap(1, 2)),
                isStepSatisfied = cellContains(1, 2, "Black"),
                wrongMoveHintKey = TextKey("tut_hint_tap_spotlight"),
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(1, 2)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_pattern_s2_title"),
                bodyKey = TextKey("tut_pattern_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            tap(1, 1, Buttons.RIGHT_BUTTON),
            tap(1, 3),
            tap(2, 1),
            tap(2, 2, Buttons.RIGHT_BUTTON),
            tap(2, 3, Buttons.RIGHT_BUTTON),
            tap(3, 1),
            tap(3, 2, Buttons.RIGHT_BUTTON),
            tap(3, 3),
        ),
    )

    val unruly = TutorialLesson(
        id = "tutorial_unruly",
        backendName = "unruly",
        frozenGameId = "6x6:DBcBdCbCDCaf",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_unruly_s1_title"),
                bodyKey = TextKey("tut_unruly_s1_body"),
                explainKey = TextKey("tut_unruly_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 3), UnitSelector.GridCell(2, 3), UnitSelector.GridCell(3, 3)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 3)),
                expectedActions = listOf(tap(1, 3)),
                isStepSatisfied = cellContains(1, 3, "black"),
                wrongMoveHintKey = TextKey("tut_hint_tap_spotlight"),
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(1, 3)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_unruly_s2_title"),
                bodyKey = TextKey("tut_unruly_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            tap(1, 1, Buttons.RIGHT_BUTTON), tap(1, 2, Buttons.RIGHT_BUTTON), tap(1, 5, Buttons.RIGHT_BUTTON),
            tap(2, 1), tap(2, 2), tap(2, 4, Buttons.RIGHT_BUTTON), tap(2, 6, Buttons.RIGHT_BUTTON),
            tap(3, 1, Buttons.RIGHT_BUTTON), tap(3, 2), tap(3, 4), tap(3, 5, Buttons.RIGHT_BUTTON),
            tap(4, 1), tap(4, 3), tap(4, 4, Buttons.RIGHT_BUTTON), tap(4, 6, Buttons.RIGHT_BUTTON),
            tap(5, 1), tap(5, 2, Buttons.RIGHT_BUTTON), tap(5, 4, Buttons.RIGHT_BUTTON), tap(5, 5, Buttons.RIGHT_BUTTON),
            tap(6, 2), tap(6, 3, Buttons.RIGHT_BUTTON), tap(6, 4), tap(6, 5), tap(6, 6, Buttons.RIGHT_BUTTON),
        ),
    )

    val mosaic = TutorialLesson(
        id = "tutorial_mosaic",
        backendName = "mosaic",
        frozenGameId = "3x3:02a24d",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_mosaic_s1_title"),
                bodyKey = TextKey("tut_mosaic_s1_body"),
                explainKey = TextKey("tut_mosaic_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 1)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 1)),
                expectedActions = listOf(tap(1, 1, Buttons.RIGHT_BUTTON)),
                isStepSatisfied = cellContains(1, 1, "white"),
                wrongMoveHintKey = TextKey("tut_hint_use_flag"),
                gestureCoach = GestureCoach.LongPress(UnitSelector.GridCell(1, 1)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_mosaic_s2_title"),
                bodyKey = TextKey("tut_mosaic_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            tap(1, 2, Buttons.RIGHT_BUTTON), tap(1, 3),
            tap(2, 1, Buttons.RIGHT_BUTTON), tap(2, 2, Buttons.RIGHT_BUTTON), tap(2, 3),
            tap(3, 1), tap(3, 2), tap(3, 3, Buttons.RIGHT_BUTTON),
        ),
    )

    val range = TutorialLesson(
        id = "tutorial_range",
        backendName = "range",
        frozenGameId = "4x4:5a6j6a3",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_range_s1_title"),
                bodyKey = TextKey("tut_range_s1_body"),
                explainKey = TextKey("tut_range_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 3), UnitSelector.GridCell(1, 4)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 4)),
                expectedActions = listOf(tap(1, 4)),
                isStepSatisfied = cellContains(1, 4, "black"),
                wrongMoveHintKey = TextKey("tut_hint_tap_spotlight"),
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(1, 4)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_range_s2_title"),
                bodyKey = TextKey("tut_range_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(tap(3, 4), tap(4, 1)),
    )

    val singles = TutorialLesson(
        id = "tutorial_singles",
        backendName = "singles",
        frozenGameId = "4x4:3344123424333324",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_singles_s1_title"),
                bodyKey = TextKey("tut_singles_s1_body"),
                explainKey = TextKey("tut_singles_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 1), UnitSelector.GridCell(1, 2)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 2)),
                expectedActions = listOf(tap(1, 2)),
                isStepSatisfied = cellContains(1, 2, "black"),
                wrongMoveHintKey = TextKey("tut_hint_tap_spotlight"),
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(1, 2)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_singles_s2_title"),
                bodyKey = TextKey("tut_singles_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(tap(1, 4), tap(3, 3), tap(4, 1), tap(4, 4)),
    )

    val magnets = TutorialLesson(
        id = "tutorial_magnets",
        backendName = "magnets",
        frozenGameId = "3x3:121,121,112,211,TLRBTT*BB",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_magnets_s1_title"),
                bodyKey = TextKey("tut_magnets_s1_body"),
                explainKey = TextKey("tut_magnets_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 2), UnitSelector.GridCell(1, 3)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 2)),
                expectedActions = listOf(tap(1, 2)),
                isStepSatisfied = cellContains(1, 2, "plus"),
                wrongMoveHintKey = TextKey("tut_hint_tap_spotlight"),
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(1, 2)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_magnets_s2_title"),
                bodyKey = TextKey("tut_magnets_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(tap(2, 1), tap(3, 2), tap(2, 3)),
    )

    val undead = TutorialLesson(
        id = "tutorial_undead",
        backendName = "undead",
        frozenGameId = "3x3:1,2,2,aLRaLaRb,2,0,0,2,1,1,2,0,2,0,2,2",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_undead_s1_title"),
                bodyKey = TextKey("tut_undead_s1_body"),
                explainKey = TextKey("tut_undead_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 1)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 1)),
                expectedActions = typeAt(1, 1, 'V'),
                isStepSatisfied = cellContains(1, 1, "vampire"),
                wrongMoveHintKey = TextKey("tut_hint_select_and_type"),
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(1, 1)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_undead_s2_title"),
                bodyKey = TextKey("tut_undead_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = typeAt(2, 1, 'V') + typeAt(2, 3, 'Z') + typeAt(3, 2, 'G') + typeAt(3, 3, 'Z'),
    )
}
