package com.logicfolio.showcase

import name.boyle.chris.sgtpuzzles.engine.Buttons

/** Wave 5 tutorials: Fifteen, Sixteen, Twiddle, Flip, Cube, Inertia, Pegs, Same Game. */
object ShowcaseTutorialsWave5 {

    val fifteen = TutorialLesson(
        id = "tut_fifteen_v1",
        backendName = "fifteen",
        frozenGameId = "3x3:1,2,3,4,5,6,0,7,8",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_fifteen_s1_title"),
                bodyKey = TextKey("tut_fifteen_s1_body"),
                explainKey = TextKey("tut_fifteen_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(3, 2)),
                allowedInputUnits = listOf(UnitSelector.GridCell(3, 2)),
                expectedActions = listOf(ExpectedTutorialAction(UnitSelector.GridCell(3, 2), Buttons.LEFT_BUTTON)),
                isStepSatisfied = { board, _ ->
                    UnitSelector.GridCell(3, 1).resolve(board)?.text.orEmpty().contains("7")
                },
                wrongMoveHintKey = TextKey("tut_hint_tap_spotlight"),
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(3, 2)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_fifteen_s2_title"),
                bodyKey = TextKey("tut_fifteen_s2_body"),
                spotlightUnits = listOf(UnitSelector.GridCell(3, 3)),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            ExpectedTutorialAction(UnitSelector.GridCell(3, 3), Buttons.LEFT_BUTTON),
        ),
    )

    private val topRightArrow = UnitSelector.Offset(UnitSelector.GridCell(1, 3), columns = 1)

    val sixteen = TutorialLesson(
        id = "tut_sixteen_v1",
        backendName = "sixteen",
        frozenGameId = "3x3:2,3,1,4,5,6,7,8,9",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_sixteen_s1_title"),
                bodyKey = TextKey("tut_sixteen_s1_body"),
                explainKey = TextKey("tut_sixteen_s1_explain"),
                spotlightUnits = listOf(topRightArrow),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
                gestureCoach = GestureCoach.Tap(topRightArrow),
            ),
        ),
        freeFinishSolution = listOf(
            ExpectedTutorialAction(topRightArrow, Buttons.LEFT_BUTTON),
        ),
    )

    val twiddle = TutorialLesson(
        id = "tut_twiddle_v1",
        backendName = "twiddle",
        frozenGameId = "3x3n2:4,1,3,5,2,6,7,8,9",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_twiddle_s1_title"),
                bodyKey = TextKey("tut_twiddle_s1_body"),
                explainKey = TextKey("tut_twiddle_s1_explain"),
                spotlightUnits = listOf(
                    UnitSelector.GridCell(1, 1),
                    UnitSelector.GridCell(1, 2),
                    UnitSelector.GridCell(2, 1),
                    UnitSelector.GridCell(2, 2),
                ),
                allowedInputUnits = listOf(
                    UnitSelector.GridCell(1, 1),
                    UnitSelector.GridCell(1, 2),
                    UnitSelector.GridCell(2, 1),
                    UnitSelector.GridCell(2, 2),
                ),
                expectedActions = listOf(
                    ExpectedTutorialAction(
                        UnitSelector.GridCell(1, 1),
                        Buttons.LEFT_BUTTON,
                        UnitSelector.GridCell(2, 2),
                        clickEdgeMidpoint = true,
                    ),
                ),
                isStepSatisfied = { _, status -> status == 1 },
                wrongMoveHintKey = TextKey("tut_hint_tap_spotlight"),
                gestureCoach = GestureCoach.TapEdge(UnitSelector.GridCell(1, 1), UnitSelector.GridCell(2, 2)),
            ),
        ),
    )

    val flip = TutorialLesson(
        id = "tut_flip_v1",
        backendName = "flip",
        frozenGameId = "3x3:d074191345d1644c17058,c40",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_flip_s1_title"),
                bodyKey = TextKey("tut_flip_s1_body"),
                explainKey = TextKey("tut_flip_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 3)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 3)),
                expectedActions = listOf(ExpectedTutorialAction(UnitSelector.GridCell(1, 3), Buttons.LEFT_BUTTON)),
                isStepSatisfied = { board, _ ->
                    UnitSelector.GridCell(1, 2).resolve(board)?.text.orEmpty().contains("light")
                },
                wrongMoveHintKey = TextKey("tut_hint_tap_spotlight"),
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(1, 3)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_flip_s2_title"),
                bodyKey = TextKey("tut_flip_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            ExpectedTutorialAction(UnitSelector.GridCell(2, 1), Buttons.LEFT_BUTTON),
            ExpectedTutorialAction(UnitSelector.GridCell(2, 3), Buttons.LEFT_BUTTON),
            ExpectedTutorialAction(UnitSelector.GridCell(3, 1), Buttons.LEFT_BUTTON),
            ExpectedTutorialAction(UnitSelector.GridCell(3, 3), Buttons.LEFT_BUTTON),
        ),
    )

    val cube = TutorialLesson(
        id = "tut_cube_v1",
        backendName = "cube",
        frozenGameId = "c4x4:4623,0",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_cube_s1_title"),
                bodyKey = TextKey("tut_cube_s1_body"),
                explainKey = TextKey("tut_cube_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 2)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 2)),
                expectedActions = listOf(ExpectedTutorialAction(UnitSelector.GridCell(1, 2), Buttons.LEFT_BUTTON)),
                isStepSatisfied = { board, _ ->
                    UnitSelector.GridCell(1, 2).resolve(board)?.text.orEmpty().contains("cursor")
                },
                wrongMoveHintKey = TextKey("tut_hint_tap_spotlight"),
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(1, 2)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_cube_s2_title"),
                bodyKey = TextKey("tut_cube_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            ExpectedTutorialAction(UnitSelector.GridCell(2, 2), Buttons.LEFT_BUTTON),
            ExpectedTutorialAction(UnitSelector.GridCell(2, 3), Buttons.LEFT_BUTTON),
            ExpectedTutorialAction(UnitSelector.GridCell(3, 3), Buttons.LEFT_BUTTON),
            ExpectedTutorialAction(UnitSelector.GridCell(4, 3), Buttons.LEFT_BUTTON),
            ExpectedTutorialAction(UnitSelector.GridCell(4, 4), Buttons.LEFT_BUTTON),
        ),
    )

    val inertia = TutorialLesson(
        id = "tut_inertia_v1",
        backendName = "inertia",
        frozenGameId = "4x4:Sbgwbbbbbbbbbgbw",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_inertia_s1_title"),
                bodyKey = TextKey("tut_inertia_s1_body"),
                explainKey = TextKey("tut_inertia_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 3)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 2), UnitSelector.GridCell(1, 3)),
                expectedActions = listOf(ExpectedTutorialAction(UnitSelector.GridCell(1, 3), Buttons.LEFT_BUTTON)),
                isStepSatisfied = { board, _ ->
                    UnitSelector.GridCell(1, 3).resolve(board)?.text.orEmpty().contains("player")
                },
                wrongMoveHintKey = TextKey("tut_hint_tap_spotlight"),
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(1, 3)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_inertia_s2_title"),
                bodyKey = TextKey("tut_inertia_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            ExpectedTutorialAction(UnitSelector.GridCell(4, 3), Buttons.LEFT_BUTTON),
            ExpectedTutorialAction(UnitSelector.GridCell(4, 2), Buttons.LEFT_BUTTON),
        ),
    )

    val pegs = TutorialLesson(
        id = "tut_pegs_v1",
        backendName = "pegs",
        frozenGameId = "5x5:OOOOOOOOOOOPPHOOOOOOOOOOO",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_pegs_s1_title"),
                bodyKey = TextKey("tut_pegs_s1_body"),
                explainKey = TextKey("tut_pegs_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(3, 2), UnitSelector.GridCell(3, 4)),
                allowedInputUnits = listOf(UnitSelector.GridCell(3, 2), UnitSelector.GridCell(3, 4)),
                expectedActions = listOf(
                    ExpectedTutorialAction(UnitSelector.GridCell(3, 2), Buttons.LEFT_BUTTON, UnitSelector.GridCell(3, 4)),
                ),
                isStepSatisfied = { _, status -> status == 1 },
                wrongMoveHintKey = TextKey("tut_hint_drag_islands"),
                gestureCoach = GestureCoach.Drag(UnitSelector.GridCell(3, 2), UnitSelector.GridCell(3, 4)),
            ),
        ),
    )

    val samegame = TutorialLesson(
        id = "tut_samegame_v1",
        backendName = "samegame",
        frozenGameId = "4x4c3s2:1,1,1,1,1,1,1,1,2,2,2,2,2,2,2,2",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_samegame_s1_title"),
                bodyKey = TextKey("tut_samegame_s1_body"),
                explainKey = TextKey("tut_samegame_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 1)),
                allowedInputUnits = listOf(
                    UnitSelector.GridCell(1, 1), UnitSelector.GridCell(1, 2),
                    UnitSelector.GridCell(1, 3), UnitSelector.GridCell(1, 4),
                    UnitSelector.GridCell(2, 1), UnitSelector.GridCell(2, 2),
                    UnitSelector.GridCell(2, 3), UnitSelector.GridCell(2, 4),
                ),
                expectedActions = listOf(
                    ExpectedTutorialAction(UnitSelector.GridCell(1, 1), Buttons.LEFT_BUTTON),
                    ExpectedTutorialAction(UnitSelector.GridCell(1, 1), Buttons.LEFT_BUTTON),
                ),
                isStepSatisfied = { board, _ ->
                    UnitSelector.GridCell(1, 1).resolve(board)?.text.orEmpty().contains("empty")
                },
                wrongMoveHintKey = TextKey("tut_hint_tap_spotlight"),
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(1, 1)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_samegame_s2_title"),
                bodyKey = TextKey("tut_samegame_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            ExpectedTutorialAction(UnitSelector.GridCell(4, 1), Buttons.LEFT_BUTTON),
            ExpectedTutorialAction(UnitSelector.GridCell(4, 1), Buttons.LEFT_BUTTON),
        ),
    )
}
