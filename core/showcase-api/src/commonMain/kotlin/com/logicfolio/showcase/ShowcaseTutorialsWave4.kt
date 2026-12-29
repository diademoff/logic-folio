package com.logicfolio.showcase

import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.SpokenBoard

/** Wave 4 tutorials: Pearl, Tracks, Signpost, Black Box, Untangle, Netslide, Guess, Flood. */
object ShowcaseTutorialsWave4 {

    private fun pearlEdge(r1: Int, c1: Int, r2: Int, c2: Int) =
        ExpectedTutorialAction(UnitSelector.GridCell(r1, c1), Buttons.LEFT_BUTTON, UnitSelector.GridCell(r2, c2))

    private enum class PearlCorner { RIGHT, DOWN, BOTH }

    /** A single drag can pass through other cells and return to the highlighted corner. */
    private fun pearlCorner(board: SpokenBoard): PearlCorner? {
        var corner: String? = null
        var right: String? = null
        var below: String? = null
        for (cell in board.units) {
            val text = cell.textWithoutCursor
            when {
                cell.row == 1 && cell.column == 1 -> corner = text
                cell.row == 1 && cell.column == 2 -> right = text
                cell.row == 2 && cell.column == 1 -> below = text
                text != "empty" && text != "black clue" && text != "white clue" -> return null
            }
        }
        return when {
            corner == "black clue, line right" && right == "line left" && below == "empty" -> PearlCorner.RIGHT
            corner == "black clue, line down" && right == "empty" && below == "line up" -> PearlCorner.DOWN
            corner == "black clue, line right and down" && right == "line left" && below == "line up" ->
                PearlCorner.BOTH
            else -> null
        }
    }

    val pearl = TutorialLesson(
        id = "tut_pearl_v1",
        backendName = "pearl",
        frozenGameId = "5x5:BaWhWbWcWWBd",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_pearl_s1_title"),
                bodyKey = TextKey("tut_pearl_s1_body"),
                explainKey = TextKey("tut_pearl_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 1), UnitSelector.GridCell(1, 2), UnitSelector.GridCell(2, 1)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 1), UnitSelector.GridCell(1, 2), UnitSelector.GridCell(2, 1)),
                expectedActions = listOf(pearlEdge(1, 1, 1, 2), pearlEdge(1, 1, 2, 1)),
                isStepSatisfied = { board, _ -> pearlCorner(board) == PearlCorner.BOTH },
                remainingGesture = { board ->
                    val corner = UnitSelector.GridCell(1, 1)
                    when (pearlCorner(board)) {
                        PearlCorner.RIGHT -> GestureCoach.Drag(corner, UnitSelector.GridCell(2, 1))
                        PearlCorner.DOWN -> GestureCoach.Drag(corner, UnitSelector.GridCell(1, 2))
                        else -> null
                    }
                },
                wrongMoveHintKey = TextKey("tut_hint_drag_islands"),
                gestureCoach = GestureCoach.Drag(UnitSelector.GridCell(1, 1), UnitSelector.GridCell(1, 2)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_pearl_s2_title"),
                bodyKey = TextKey("tut_pearl_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            pearlEdge(1, 2, 1, 3), pearlEdge(1, 3, 1, 4), pearlEdge(1, 4, 2, 4),
            pearlEdge(2, 1, 3, 1), pearlEdge(2, 2, 2, 3), pearlEdge(2, 2, 3, 2),
            pearlEdge(2, 3, 3, 3), pearlEdge(2, 4, 2, 5), pearlEdge(2, 5, 3, 5),
            pearlEdge(3, 1, 4, 1), pearlEdge(3, 2, 4, 2), pearlEdge(3, 3, 3, 4),
            pearlEdge(3, 4, 4, 4), pearlEdge(3, 5, 4, 5), pearlEdge(4, 1, 5, 1),
            pearlEdge(4, 2, 4, 3), pearlEdge(4, 3, 5, 3), pearlEdge(4, 4, 5, 4),
            pearlEdge(4, 5, 5, 5), pearlEdge(5, 1, 5, 2), pearlEdge(5, 2, 5, 3),
            pearlEdge(5, 4, 5, 5),
        ),
    )

    private fun trackEdge(r1: Int, c1: Int, r2: Int, c2: Int) =
        ExpectedTutorialAction(
            UnitSelector.GridCell(r1, c1),
            Buttons.LEFT_BUTTON,
            UnitSelector.GridCell(r2, c2),
            clickEdgeMidpoint = true,
        )

    val tracks = TutorialLesson(
        id = "tut_tracks_v1",
        backendName = "tracks",
        frozenGameId = "4x4:dCjA,3,3,4,S4,2,S4,4,4",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_tracks_s1_title"),
                bodyKey = TextKey("tut_tracks_s1_body"),
                explainKey = TextKey("tut_tracks_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(3, 1), UnitSelector.GridCell(4, 1)),
                allowedInputUnits = listOf(UnitSelector.GridCell(3, 1), UnitSelector.GridCell(4, 1)),
                expectedActions = listOf(trackEdge(3, 1, 4, 1)),
                isStepSatisfied = cellContains(4, 1, "track up"),
                wrongMoveHintKey = TextKey("tut_hint_tap_border"),
                gestureCoach = GestureCoach.TapEdge(UnitSelector.GridCell(3, 1), UnitSelector.GridCell(4, 1)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_tracks_s2_title"),
                bodyKey = TextKey("tut_tracks_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            trackEdge(4, 1, 4, 2), trackEdge(4, 2, 4, 3), trackEdge(4, 3, 3, 3),
            trackEdge(3, 3, 3, 2), trackEdge(3, 2, 2, 2), trackEdge(2, 2, 2, 3),
            trackEdge(2, 3, 1, 3), trackEdge(1, 3, 1, 4), trackEdge(1, 4, 2, 4),
            trackEdge(2, 4, 3, 4),
        ),
    )

    val signpost = TutorialLesson(
        id = "tut_signpost_v1",
        backendName = "signpost",
        frozenGameId = "3x3:9adeaaa1bhg",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_signpost_s1_title"),
                bodyKey = TextKey("tut_signpost_s1_body"),
                explainKey = TextKey("tut_signpost_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(3, 1), UnitSelector.GridCell(2, 2)),
                allowedInputUnits = listOf(UnitSelector.GridCell(3, 1), UnitSelector.GridCell(2, 2)),
                expectedActions = listOf(
                    ExpectedTutorialAction(UnitSelector.GridCell(3, 1), Buttons.LEFT_BUTTON, UnitSelector.GridCell(2, 2)),
                ),
                isStepSatisfied = cellContains(2, 2, "number 2"),
                wrongMoveHintKey = TextKey("tut_hint_drag_islands"),
                gestureCoach = GestureCoach.Drag(UnitSelector.GridCell(3, 1), UnitSelector.GridCell(2, 2)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_signpost_s2_title"),
                bodyKey = TextKey("tut_signpost_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            ExpectedTutorialAction(UnitSelector.GridCell(2, 2), Buttons.LEFT_BUTTON, UnitSelector.GridCell(1, 2)),
            ExpectedTutorialAction(UnitSelector.GridCell(1, 2), Buttons.LEFT_BUTTON, UnitSelector.GridCell(2, 3)),
            ExpectedTutorialAction(UnitSelector.GridCell(2, 3), Buttons.LEFT_BUTTON, UnitSelector.GridCell(1, 3)),
            ExpectedTutorialAction(UnitSelector.GridCell(1, 3), Buttons.LEFT_BUTTON, UnitSelector.GridCell(3, 3)),
            ExpectedTutorialAction(UnitSelector.GridCell(3, 3), Buttons.LEFT_BUTTON, UnitSelector.GridCell(3, 2)),
            ExpectedTutorialAction(UnitSelector.GridCell(3, 2), Buttons.LEFT_BUTTON, UnitSelector.GridCell(2, 1)),
            ExpectedTutorialAction(UnitSelector.GridCell(2, 1), Buttons.LEFT_BUTTON, UnitSelector.GridCell(1, 1)),
        ),
    )

    val blackbox = TutorialLesson(
        id = "tut_blackbox_v1",
        backendName = "blackbox",
        frozenGameId = "w3h3m1M1:8da45c2e",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_blackbox_s1_title"),
                bodyKey = TextKey("tut_blackbox_s1_body"),
                explainKey = TextKey("tut_blackbox_s1_explain"),
                spotlightUnits = listOf(UnitSelector.ByTextPrefix("Top edge, column 1")),
                allowedInputUnits = listOf(UnitSelector.ByTextPrefix("Top edge, column 1")),
                expectedActions = listOf(
                    ExpectedTutorialAction(UnitSelector.ByTextPrefix("Top edge, column 1"), Buttons.LEFT_BUTTON),
                ),
                isStepSatisfied = { board, _ ->
                    UnitSelector.ByTextPrefix("Top edge, column 1").resolve(board)?.text.orEmpty().contains("hit")
                },
                wrongMoveHintKey = TextKey("tut_hint_tap_spotlight"),
                gestureCoach = GestureCoach.Tap(UnitSelector.ByTextPrefix("Top edge, column 1")),
            ),
            TutorialStep(
                titleKey = TextKey("tut_blackbox_s2_title"),
                bodyKey = TextKey("tut_blackbox_s2_body"),
                spotlightUnits = listOf(UnitSelector.GridCell(2, 1), UnitSelector.ByTextPrefix("Reveal")),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            ExpectedTutorialAction(UnitSelector.GridCell(2, 1), Buttons.LEFT_BUTTON),
            ExpectedTutorialAction(UnitSelector.ByTextPrefix("Reveal"), Buttons.LEFT_BUTTON),
        ),
    )

    private val triangleCenter = UnitSelector.Centroid(
        listOf(UnitSelector.ByIndex(1), UnitSelector.ByIndex(2), UnitSelector.ByIndex(3)),
    )

    val untangle = TutorialLesson(
        id = "tut_untangle_v1",
        backendName = "untangle",
        frozenGameId = "4:0-1,0-2,1-2,1-3,2-3",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_untangle_s1_title"),
                bodyKey = TextKey("tut_untangle_s1_body"),
                explainKey = TextKey("tut_untangle_s1_explain"),
                spotlightUnits = listOf(UnitSelector.ByIndex(0)),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
                gestureCoach = GestureCoach.Drag(UnitSelector.ByIndex(0), triangleCenter),
            ),
        ),
        freeFinishSolution = listOf(
            ExpectedTutorialAction(
                target = UnitSelector.ByIndex(0),
                button = Buttons.LEFT_BUTTON,
                dragTo = triangleCenter,
            ),
        ),
    )

    val netslide = TutorialLesson(
        id = "tut_netslide_v1",
        backendName = "netslide",
        frozenGameId = "3x3m1:c159d6234",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_netslide_s1_title"),
                bodyKey = TextKey("tut_netslide_s1_body"),
                explainKey = TextKey("tut_netslide_s1_explain"),
                spotlightUnits = listOf(UnitSelector.ByTextPrefix("Row 1, left band")),
                allowedInputUnits = listOf(
                    UnitSelector.ByTextPrefix("Row 1, left band"),
                    UnitSelector.ByTextPrefix("Row 1, right band"),
                ),
                expectedActions = listOf(
                    ExpectedTutorialAction(UnitSelector.ByTextPrefix("Row 1, left band"), Buttons.LEFT_BUTTON),
                ),
                isStepSatisfied = { _, status -> status == 1 },
                wrongMoveHintKey = TextKey("tut_hint_tap_spotlight"),
                gestureCoach = GestureCoach.Tap(UnitSelector.ByTextPrefix("Row 1, left band")),
            ),
        ),
    )

    val guess = TutorialLesson(
        id = "tut_guess_v1",
        backendName = "guess",
        frozenGameId = "c3p3g5Bm:670e5d",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_guess_s1_title"),
                bodyKey = TextKey("tut_guess_s1_body"),
                explainKey = TextKey("tut_guess_s1_explain"),
                spotlightUnits = listOf(UnitSelector.ByTextPrefix("red"), UnitSelector.ByIndex(3)),
                allowedInputUnits = listOf(UnitSelector.ByTextPrefix("red"), UnitSelector.ByIndex(3)),
                expectedActions = listOf(
                    ExpectedTutorialAction(UnitSelector.ByTextPrefix("red"), Buttons.LEFT_BUTTON, UnitSelector.ByIndex(3)),
                ),
                isStepSatisfied = { board, _ ->
                    UnitSelector.ByIndex(3).resolve(board)?.text.orEmpty().contains("red")
                },
                wrongMoveHintKey = TextKey("tut_hint_drag_islands"),
                gestureCoach = GestureCoach.Drag(UnitSelector.ByTextPrefix("red"), UnitSelector.ByIndex(3)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_guess_s2_title"),
                bodyKey = TextKey("tut_guess_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            ExpectedTutorialAction(UnitSelector.ByTextPrefix("yellow"), Buttons.LEFT_BUTTON, UnitSelector.ByIndex(4)),
            ExpectedTutorialAction(UnitSelector.ByTextPrefix("yellow"), Buttons.LEFT_BUTTON, UnitSelector.ByIndex(5)),
            ExpectedTutorialAction(UnitSelector.ByTextPrefix("current row"), Buttons.LEFT_BUTTON),
        ),
    )

    val flood = TutorialLesson(
        id = "tut_flood_v1",
        backendName = "flood",
        frozenGameId = "4x4:0111021122012020,4",
        steps = listOf(
            TutorialStep(
                titleKey = TextKey("tut_flood_s1_title"),
                bodyKey = TextKey("tut_flood_s1_body"),
                explainKey = TextKey("tut_flood_s1_explain"),
                spotlightUnits = listOf(UnitSelector.GridCell(1, 2)),
                allowedInputUnits = listOf(UnitSelector.GridCell(1, 2)),
                expectedActions = listOf(ExpectedTutorialAction(UnitSelector.GridCell(1, 2), Buttons.LEFT_BUTTON)),
                isStepSatisfied = { board, _ ->
                    val c11 = UnitSelector.GridCell(1, 1).resolve(board)?.textWithoutCursor
                    val c12 = UnitSelector.GridCell(1, 2).resolve(board)?.textWithoutCursor
                    c11 != null && c11 == c12
                },
                wrongMoveHintKey = TextKey("tut_hint_tap_spotlight"),
                gestureCoach = GestureCoach.Tap(UnitSelector.GridCell(1, 2)),
            ),
            TutorialStep(
                titleKey = TextKey("tut_flood_s2_title"),
                bodyKey = TextKey("tut_flood_s2_body"),
                spotlightUnits = emptyList(),
                allowAnyValidMove = true,
                isStepSatisfied = { _, status -> status == 1 },
            ),
        ),
        freeFinishSolution = listOf(
            ExpectedTutorialAction(UnitSelector.GridCell(3, 3), Buttons.LEFT_BUTTON),
            ExpectedTutorialAction(UnitSelector.GridCell(2, 2), Buttons.LEFT_BUTTON),
            ExpectedTutorialAction(UnitSelector.GridCell(4, 2), Buttons.LEFT_BUTTON),
        ),
    )
}
