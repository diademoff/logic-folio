package com.logicfolio.showcase

import name.boyle.chris.sgtpuzzles.engine.Buttons

/**
 * Curated playable 3x3 / 4x4 interactive mini-tutorials for all 8 v0.1 flagship games.
 *
 * Every [TutorialLesson.frozenGameId], [TutorialStep.expectedActions], and
 * [TutorialLesson.freeFinishSolution] is verified on the JVM by [TutorialLivenessVerifier].
 */
object ShowcaseTutorials {

    private fun tap(r: Int, c: Int, btn: Int = Buttons.LEFT_BUTTON) =
        ExpectedTutorialAction(UnitSelector.GridCell(r, c), btn)

    private fun tapPrefix(prefix: String, btn: Int = Buttons.LEFT_BUTTON) =
        ExpectedTutorialAction(UnitSelector.ByTextPrefix(prefix), btn)

    private fun drag(r1: Int, c1: Int, r2: Int, c2: Int) =
        ExpectedTutorialAction(
            target = UnitSelector.GridCell(r1, c1),
            button = Buttons.LEFT_BUTTON,
            dragTo = UnitSelector.GridCell(r2, c2),
        )

    private fun wallBetween(r1: Int, c1: Int, r2: Int, c2: Int) =
        ExpectedTutorialAction(
            target = UnitSelector.GridCell(r1, c1),
            button = Buttons.LEFT_BUTTON,
            dragTo = UnitSelector.GridCell(r2, c2),
            clickEdgeMidpoint = true,
        )

    val mines = TutorialLesson(
        id = "tutorial_mines",
        backendName = "mines",
        frozenGameId = "4x4:0,0,me36a",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_mines_s1_title"),
                bodyKey = TextKey("tut_mines_s1_body"),
                explainKey = TextKey("tut_mines_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(2, 2), UnitSelector.GridCell(3, 3)),
                allowedInputUnits = listOf(UnitSelector.GridCell(3, 3)),
                expectedActions = listOf(tap(3, 3, Buttons.RIGHT_BUTTON)),
                isStepSatisfied = cellContains(3, 3, "marked"),
                wrongMoveHintKey = TextKey("tut_hint_use_flag"),
                gestureCoach = GestureCoach.LongPress(UnitSelector.GridCell(3, 3)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_mines_s2_title"),
                bodyKey = TextKey("tut_mines_s2_body"),
                explainKey = TextKey("tut_mines_s2_explain"),
                spotlightUnits = listOf(
                    UnitSelector.GridCell(2, 3),
                    UnitSelector.GridCell(3, 3),
                    UnitSelector.GridCell(3, 4),
                ),
                allowedInputUnits = listOf(UnitSelector.GridCell(3, 4)),
                expectedActions = listOf(tap(3, 4, Buttons.LEFT_BUTTON)),
                isStepSatisfied = cellContains(3, 4, "1 mines nearby"),
                wrongMoveHintKey = TextKey("tut_hint_tap_spotlight"),
                fadeScaffold = true,
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(3, 4)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_mines_s3_title"),
                bodyKey = TextKey("tut_mines_s3_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(tap(4, 3), tap(4, 4)),
    )

    val loopy = TutorialLesson(
        id = "tutorial_loopy",
        backendName = "loopy",
        frozenGameId = "3x3t0:a3b0b3a",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_loopy_s1_title"),
                bodyKey = TextKey("tut_loopy_s1_body"),
                explainKey = TextKey("tut_loopy_s1_explain"),
                spotlightUnits = listOf(
                    UnitSelector.ByTextPrefix("clue 3 at row 1, column 2"),
                    UnitSelector.ByTextPrefix("clue 0 at row 2, column 2"),
                    UnitSelector.ByTextPrefix("edge from row 1, column 2 to row 1, column 3"),
                ),
                allowedInputUnits = listOf(UnitSelector.ByTextPrefix("edge from row 1, column 2 to row 1, column 3")),
                expectedActions = listOf(tapPrefix("edge from row 1, column 2 to row 1, column 3")),
                isStepSatisfied = { board, _ ->
                    UnitSelector.ByTextPrefix("edge from row 1, column 2 to row 1, column 3")
                        .resolve(board)?.textWithoutCursor?.endsWith(", line") == true
                },
                wrongMoveHintKey = TextKey("tut_hint_tap_spotlight"),
                gestureCoach = GestureCoach.Tap(UnitSelector.ByTextPrefix("edge from row 1, column 2 to row 1, column 3")),
            ),
            TutorialStep(
                titleKey = TextKey("tut_loopy_s2_title"),
                bodyKey = TextKey("tut_loopy_s2_body"),
                explainKey = TextKey("tut_loopy_s2_explain"),
                spotlightUnits = listOf(
                    UnitSelector.ByTextPrefix("clue 3 at row 1, column 2"),
                    UnitSelector.ByTextPrefix("edge from row 1, column 1 to row 1, column 2"),
                ),
                allowedInputUnits = listOf(UnitSelector.ByTextPrefix("edge from row 1, column 1 to row 1, column 2")),
                expectedActions = listOf(tapPrefix("edge from row 1, column 1 to row 1, column 2", Buttons.RIGHT_BUTTON)),
                isStepSatisfied = { board, _ ->
                    UnitSelector.ByTextPrefix("edge from row 1, column 1 to row 1, column 2")
                        .resolve(board)?.text?.contains("crossed out") == true
                },
                wrongMoveHintKey = TextKey("tut_hint_use_flag"),
                fadeScaffold = true,
                gestureCoach = GestureCoach.LongPress(UnitSelector.ByTextPrefix("edge from row 1, column 1 to row 1, column 2")),
            ),
            TutorialStep(
                titleKey = TextKey("tut_loopy_s3_title"),
                bodyKey = TextKey("tut_loopy_s3_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            tapPrefix("edge from row 1, column 2 to row 2, column 2"),
            tapPrefix("edge from row 2, column 2 to row 2, column 1"),
            tapPrefix("edge from row 1, column 3 to row 2, column 3"),
            tapPrefix("edge from row 2, column 4 to row 2, column 3"),
            tapPrefix("edge from row 3, column 2 to row 3, column 1"),
            tapPrefix("edge from row 3, column 1 to row 2, column 1"),
            tapPrefix("edge from row 2, column 4 to row 3, column 4"),
            tapPrefix("edge from row 3, column 4 to row 3, column 3"),
            tapPrefix("edge from row 3, column 2 to row 4, column 2"),
            tapPrefix("edge from row 4, column 3 to row 4, column 2"),
            tapPrefix("edge from row 3, column 3 to row 4, column 3"),
        ),
    )

    val bridges = TutorialLesson(
        id = "tutorial_bridges",
        backendName = "bridges",
        frozenGameId = "4x4m2:a1a2h1b2",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_bridges_s1_title"),
                bodyKey = TextKey("tut_bridges_s1_body"),
                explainKey = TextKey("tut_bridges_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 2), UnitSelector.GridCell(1, 4)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 2), UnitSelector.GridCell(1, 4)),
                expectedActions = listOf(drag(1, 2, 1, 4)),
                isStepSatisfied = cellContains(1, 2, "1 bridge"),
                wrongMoveHintKey = TextKey("tut_hint_drag_islands"),
                gestureCoach = GestureCoach.Drag(UnitSelector.GridCell(1, 2), UnitSelector.GridCell(1, 4)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_bridges_s2_title"),
                bodyKey = TextKey("tut_bridges_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(drag(1, 4, 4, 4), drag(4, 1, 4, 4)),
    )

    val net = TutorialLesson(
        id = "tutorial_net",
        backendName = "net",
        frozenGameId = "3x3:493b78161",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_net_s1_title"),
                bodyKey = TextKey("tut_net_s1_body"),
                explainKey = TextKey("tut_net_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 1)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 1)),
                expectedActions = listOf(tap(1, 1, Buttons.LEFT_BUTTON)),
                isStepSatisfied = cellContains(1, 1, "wires down"),
                wrongMoveHintKey = TextKey("tut_hint_tap_spotlight"),
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(1, 1)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_net_s2_title"),
                bodyKey = TextKey("tut_net_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            tap(1, 3), tap(1, 3),
            tap(2, 2),
            tap(2, 3), tap(2, 3),
            tap(3, 1),
            tap(3, 2), tap(3, 2), tap(3, 2),
            tap(3, 3), tap(3, 3),
        ),
    )

    val solo = TutorialLesson(
        id = "tutorial_solo",
        backendName = "solo",
        frozenGameId = "2x2:3f1_2f2",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_solo_s1_title"),
                bodyKey = TextKey("tut_solo_s1_body"),
                explainKey = TextKey("tut_solo_s1_explain"),
                spotlightUnits = listOf(
                    UnitSelector.GridCell(1, 1),
                    UnitSelector.GridCell(1, 2),
                    UnitSelector.GridCell(2, 4),
                ),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 2)),
                expectedActions = listOf(
                    tap(1, 2, Buttons.LEFT_BUTTON),
                    ExpectedTutorialAction(UnitSelector.GridCell(1, 2), '1'.code),
                ),
                isStepSatisfied = cellContains(1, 2, "1"),
                wrongMoveHintKey = TextKey("tut_hint_select_and_type"),
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(1, 2)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_solo_s2_title"),
                bodyKey = TextKey("tut_solo_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            tap(1, 3), ExpectedTutorialAction(UnitSelector.GridCell(1, 3), '2'.code),
            tap(1, 4), ExpectedTutorialAction(UnitSelector.GridCell(1, 4), '4'.code),
            tap(2, 1), ExpectedTutorialAction(UnitSelector.GridCell(2, 1), '4'.code),
            tap(2, 2), ExpectedTutorialAction(UnitSelector.GridCell(2, 2), '2'.code),
            tap(2, 3), ExpectedTutorialAction(UnitSelector.GridCell(2, 3), '3'.code),
            tap(3, 2), ExpectedTutorialAction(UnitSelector.GridCell(3, 2), '4'.code),
            tap(3, 3), ExpectedTutorialAction(UnitSelector.GridCell(3, 3), '1'.code),
            tap(3, 4), ExpectedTutorialAction(UnitSelector.GridCell(3, 4), '3'.code),
            tap(4, 1), ExpectedTutorialAction(UnitSelector.GridCell(4, 1), '1'.code),
            tap(4, 2), ExpectedTutorialAction(UnitSelector.GridCell(4, 2), '3'.code),
            tap(4, 3), ExpectedTutorialAction(UnitSelector.GridCell(4, 3), '4'.code),
        ),
    )

    val tents = TutorialLesson(
        id = "tutorial_tents",
        backendName = "tents",
        frozenGameId = "4x4:aecd,1,0,1,1,1,1,0,1",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_tents_s1_title"),
                bodyKey = TextKey("tut_tents_s1_body"),
                explainKey = TextKey("tut_tents_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 1), UnitSelector.GridCell(1, 2)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 1)),
                expectedActions = listOf(tap(1, 1, Buttons.LEFT_BUTTON)),
                isStepSatisfied = cellContains(1, 1, "tent"),
                wrongMoveHintKey = TextKey("tut_hint_tap_spotlight"),
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(1, 1)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_tents_s2_title"),
                bodyKey = TextKey("tut_tents_s2_body"),
                explainKey = TextKey("tut_tents_s2_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(2, 1)),
                allowedInputUnits = listOf(UnitSelector.GridCell(2, 1)),
                expectedActions = listOf(tap(2, 1, Buttons.RIGHT_BUTTON)),
                isStepSatisfied = cellContains(2, 1, "marked"),
                wrongMoveHintKey = TextKey("tut_hint_use_flag"),
                fadeScaffold = true,
                gestureCoach = GestureCoach.LongPress(UnitSelector.GridCell(2, 1)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_tents_s3_title"),
                bodyKey = TextKey("tut_tents_s3_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(tap(2, 3), tap(4, 4)),
    )

    val slant = TutorialLesson(
        id = "tutorial_slant",
        backendName = "slant",
        frozenGameId = "3x3:b0a0e1b01a",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_slant_s1_title"),
                bodyKey = TextKey("tut_slant_s1_body"),
                explainKey = TextKey("tut_slant_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 1)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 1)),
                expectedActions = listOf(tap(1, 1, Buttons.LEFT_BUTTON)),
                isStepSatisfied = cellContains(1, 1, "backslash"),
                wrongMoveHintKey = TextKey("tut_hint_tap_spotlight"),
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(1, 1)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_slant_s2_title"),
                bodyKey = TextKey("tut_slant_s2_body"),
                explainKey = TextKey("tut_slant_s2_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 3)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 3)),
                expectedActions = listOf(tap(1, 3, Buttons.RIGHT_BUTTON)),
                isStepSatisfied = cellContains(1, 3, "slash"),
                wrongMoveHintKey = TextKey("tut_hint_use_flag"),
                fadeScaffold = true,
                gestureCoach = GestureCoach.LongPress(UnitSelector.GridCell(1, 3)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_slant_s3_title"),
                bodyKey = TextKey("tut_slant_s3_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            tap(1, 2, Buttons.LEFT_BUTTON),
            tap(2, 1, Buttons.RIGHT_BUTTON),
            tap(2, 2, Buttons.RIGHT_BUTTON),
            tap(2, 3, Buttons.LEFT_BUTTON),
            tap(3, 1, Buttons.RIGHT_BUTTON),
            tap(3, 2, Buttons.LEFT_BUTTON),
            tap(3, 3, Buttons.LEFT_BUTTON),
        ),
    )

    val galaxies = TutorialLesson(
        id = "tutorial_galaxies",
        backendName = "galaxies",
        frozenGameId = "3x3:all",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_galaxies_s1_title"),
                bodyKey = TextKey("tut_galaxies_s1_body"),
                explainKey = TextKey("tut_galaxies_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 1), UnitSelector.GridCell(1, 2)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 1), UnitSelector.GridCell(1, 2)),
                expectedActions = listOf(wallBetween(1, 1, 1, 2)),
                isStepSatisfied = cellContains(1, 1, "wall right"),
                wrongMoveHintKey = TextKey("tut_hint_tap_border"),
                gestureCoach = GestureCoach.TapEdge(UnitSelector.GridCell(1, 1), UnitSelector.GridCell(1, 2)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_galaxies_s2_title"),
                bodyKey = TextKey("tut_galaxies_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            wallBetween(1, 1, 2, 1),
            wallBetween(2, 3, 3, 3),
            wallBetween(3, 2, 3, 3),
        ),
    )
}
