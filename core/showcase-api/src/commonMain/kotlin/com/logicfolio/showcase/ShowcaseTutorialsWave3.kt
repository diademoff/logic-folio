package com.logicfolio.showcase

import name.boyle.chris.sgtpuzzles.engine.Buttons

/**
 * Curated interactive mini-tutorials for Wave 3 (8 number & region classics):
 * Keen, Towers, Unequal, Filling, Rectangles, Dominosa, Palisade, Map.
 */
object ShowcaseTutorialsWave3 {

    private fun tap(r: Int, c: Int, btn: Int = Buttons.LEFT_BUTTON) =
        ExpectedTutorialAction(UnitSelector.GridCell(r, c), btn)

    private fun tapPrefix(prefix: String, btn: Int = Buttons.LEFT_BUTTON) =
        ExpectedTutorialAction(UnitSelector.ByTextPrefix(prefix), btn)

    private fun drag(r1: Int, c1: Int, r2: Int, c2: Int) =
        ExpectedTutorialAction(UnitSelector.GridCell(r1, c1), Buttons.LEFT_BUTTON, UnitSelector.GridCell(r2, c2))

    private fun wallBetween(r1: Int, c1: Int, r2: Int, c2: Int) =
        ExpectedTutorialAction(
            target = UnitSelector.GridCell(r1, c1),
            button = Buttons.LEFT_BUTTON,
            dragTo = UnitSelector.GridCell(r2, c2),
            clickEdgeMidpoint = true,
        )

    private fun typeAt(r: Int, c: Int, ch: Char) = listOf(
        tap(r, c, Buttons.LEFT_BUTTON),
        ExpectedTutorialAction(UnitSelector.GridCell(r, c), ch.code),
    )

    val keen = TutorialLesson(
        id = "tutorial_keen",
        backendName = "keen",
        frozenGameId = "4:__a_cab_a_6a,d2m4s1a4a8m8s1",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_keen_s1_title"),
                bodyKey = TextKey("tut_keen_s1_body"),
                explainKey = TextKey("tut_keen_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 1)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 1)),
                expectedActions = typeAt(1, 1, '4'),
                isStepSatisfied = cellContains(1, 1, "4"),
                wrongMoveHintKey = TextKey("tut_hint_select_and_type"),
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(1, 1)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_keen_s2_title"),
                bodyKey = TextKey("tut_keen_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution =
            typeAt(1, 2, '1') + typeAt(1, 3, '2') + typeAt(1, 4, '3') +
                typeAt(2, 1, '2') + typeAt(2, 2, '4') + typeAt(2, 3, '3') + typeAt(2, 4, '1') +
                typeAt(3, 1, '1') + typeAt(3, 2, '3') + typeAt(3, 3, '4') + typeAt(3, 4, '2') +
                typeAt(4, 1, '3') + typeAt(4, 2, '2') + typeAt(4, 3, '1') + typeAt(4, 4, '4'),
    )

    val towers = TutorialLesson(
        id = "tutorial_towers",
        backendName = "towers",
        frozenGameId = "4:1/2/2/3/2/1/3/2/1/2/4/2/4/2/1/2",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_towers_s1_title"),
                bodyKey = TextKey("tut_towers_s1_body"),
                explainKey = TextKey("tut_towers_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 1)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 1)),
                expectedActions = typeAt(1, 1, '4'),
                isStepSatisfied = cellContains(1, 1, "4"),
                wrongMoveHintKey = TextKey("tut_hint_select_and_type"),
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(1, 1)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_towers_s2_title"),
                bodyKey = TextKey("tut_towers_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution =
            typeAt(1, 2, '3') + typeAt(1, 3, '2') + typeAt(1, 4, '1') +
                typeAt(2, 1, '2') + typeAt(2, 2, '1') + typeAt(2, 3, '4') + typeAt(2, 4, '3') +
                typeAt(3, 1, '1') + typeAt(3, 2, '2') + typeAt(3, 3, '3') + typeAt(3, 4, '4') +
                typeAt(4, 1, '3') + typeAt(4, 2, '4') + typeAt(4, 3, '1') + typeAt(4, 4, '2'),
    )

    val unequal = TutorialLesson(
        id = "tutorial_unequal",
        backendName = "unequal",
        frozenGameId = "3:0,0,0,0,0L,0,0,0U,0,",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_unequal_s1_title"),
                bodyKey = TextKey("tut_unequal_s1_body"),
                explainKey = TextKey("tut_unequal_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(2, 1), UnitSelector.GridCell(2, 2), UnitSelector.GridCell(3, 2)),
                allowedInputUnits = listOf(UnitSelector.GridCell(3, 2)),
                expectedActions = typeAt(3, 2, '3'),
                isStepSatisfied = cellContains(3, 2, "3"),
                wrongMoveHintKey = TextKey("tut_hint_select_and_type"),
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(3, 2)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_unequal_s2_title"),
                bodyKey = TextKey("tut_unequal_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution =
            typeAt(1, 1, '3') + typeAt(1, 2, '1') + typeAt(1, 3, '2') +
                typeAt(2, 1, '1') + typeAt(2, 2, '2') + typeAt(2, 3, '3') +
                typeAt(3, 1, '2') + typeAt(3, 3, '1'),
    )

    val filling = TutorialLesson(
        id = "tutorial_filling",
        backendName = "filling",
        frozenGameId = "3x3:2b3a31b",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_filling_s1_title"),
                bodyKey = TextKey("tut_filling_s1_body"),
                explainKey = TextKey("tut_filling_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 1), UnitSelector.GridCell(1, 2)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 2)),
                expectedActions = typeAt(1, 2, '2'),
                isStepSatisfied = cellContains(1, 2, "2"),
                wrongMoveHintKey = TextKey("tut_hint_select_and_type"),
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(1, 2)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_filling_s2_title"),
                bodyKey = TextKey("tut_filling_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = typeAt(1, 3, '1') + typeAt(2, 2, '3') + typeAt(3, 2, '2') + typeAt(3, 3, '2'),
    )

    val rect = TutorialLesson(
        id = "tutorial_rect",
        backendName = "rect",
        frozenGameId = "4x4:a2a2a2c2_3_2_3c",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_rect_s1_title"),
                bodyKey = TextKey("tut_rect_s1_body"),
                explainKey = TextKey("tut_rect_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 1), UnitSelector.GridCell(1, 2)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 1), UnitSelector.GridCell(1, 2)),
                expectedActions = listOf(drag(1, 1, 1, 2)),
                isStepSatisfied = { board, _ ->
                    val left = UnitSelector.GridCell(1, 1).resolve(board)?.textWithoutCursor
                    val right = UnitSelector.GridCell(1, 2).resolve(board)?.textWithoutCursor
                    left == "lines bottom" && right == "clue 2, lines bottom, right"
                },
                wrongMoveHintKey = TextKey("tut_hint_drag_islands"),
                gestureCoach = GestureCoach.Drag(UnitSelector.GridCell(1, 1), UnitSelector.GridCell(1, 2)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_rect_s2_title"),
                bodyKey = TextKey("tut_rect_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            drag(2, 1, 2, 2),
            drag(3, 1, 3, 2),
            drag(4, 1, 4, 3),
            drag(1, 3, 3, 3),
            drag(1, 4, 2, 4),
            drag(3, 4, 4, 4),
        ),
    )

    val dominosa = TutorialLesson(
        id = "tutorial_dominosa",
        backendName = "dominosa",
        frozenGameId = "2:111202200120",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_dominosa_s1_title"),
                bodyKey = TextKey("tut_dominosa_s1_body"),
                explainKey = TextKey("tut_dominosa_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 1), UnitSelector.GridCell(1, 2)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 1), UnitSelector.GridCell(1, 2)),
                expectedActions = listOf(wallBetween(1, 1, 1, 2)),
                isStepSatisfied = cellContains(1, 1, "with 1"),
                wrongMoveHintKey = TextKey("tut_hint_tap_border"),
                gestureCoach = GestureCoach.TapEdge(UnitSelector.GridCell(1, 1), UnitSelector.GridCell(1, 2)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_dominosa_s2_title"),
                bodyKey = TextKey("tut_dominosa_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            wallBetween(1, 3, 1, 4),
            wallBetween(2, 1, 2, 2),
            wallBetween(2, 3, 3, 3),
            wallBetween(2, 4, 3, 4),
            wallBetween(3, 1, 3, 2),
        ),
    )

    val palisade = TutorialLesson(
        id = "tutorial_palisade",
        backendName = "palisade",
        frozenGameId = "3x3n3:3b3b3",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_palisade_s1_title"),
                bodyKey = TextKey("tut_palisade_s1_body"),
                explainKey = TextKey("tut_palisade_s1_explain"),
                spotlightUnits = listOf(
                    UnitSelector.GridCell(1, 1),
                    UnitSelector.ByTextPrefix("Border between row 1 and row 2, column 1"),
                ),
                allowedInputUnits = listOf(UnitSelector.ByTextPrefix("Border between row 1 and row 2, column 1")),
                expectedActions = listOf(tapPrefix("Border between row 1 and row 2, column 1")),
                isStepSatisfied = { board, _ ->
                    UnitSelector.ByTextPrefix("Border between row 1 and row 2, column 1")
                        .resolve(board)?.text?.contains("line") == true
                },
                wrongMoveHintKey = TextKey("tut_hint_tap_border"),
                gestureCoach = GestureCoach.Tap(UnitSelector.ByTextPrefix("Border between row 1 and row 2, column 1")),
            ),
            TutorialStep(
                titleKey = TextKey("tut_palisade_s2_title"),
                bodyKey = TextKey("tut_palisade_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            tapPrefix("Border between row 1 and row 2, column 2"),
            tapPrefix("Border between row 1 and row 2, column 3"),
            tapPrefix("Border between row 2 and row 3, column 1"),
            tapPrefix("Border between row 2 and row 3, column 2"),
            tapPrefix("Border between row 2 and row 3, column 3"),
        ),
    )

    val map = TutorialLesson(
        id = "tutorial_map",
        backendName = "map",
        frozenGameId = "4x4n5:aadacabge,31a02",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_map_s1_title"),
                bodyKey = TextKey("tut_map_s1_body"),
                explainKey = TextKey("tut_map_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 1), UnitSelector.GridCell(1, 3)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 1), UnitSelector.GridCell(1, 3)),
                expectedActions = listOf(drag(1, 1, 1, 3)),
                isStepSatisfied = { _, status -> status == 1 },
                wrongMoveHintKey = TextKey("tut_hint_drag_islands"),
                gestureCoach = GestureCoach.Drag(UnitSelector.GridCell(1, 1), UnitSelector.GridCell(1, 3)),
            ),
        ),
        freeFinishSolution = emptyList(),
    )
}
