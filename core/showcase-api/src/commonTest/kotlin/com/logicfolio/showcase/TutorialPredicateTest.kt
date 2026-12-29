package com.logicfolio.showcase

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.Midend

class TutorialPredicateTest {
    @Test
    fun guidedStepsRequireTheLastAction() {
        val early = mutableListOf<String>()
        for (item in ShowcaseRegistry.all) {
            val game = item.game
            val ts = game.preferredTileSize
            val midend = Midend.fromGameId(game, item.tutorial.frozenGameId)
            for (step in item.tutorial.steps.filterNot { it.allowAnyValidMove }) {
                for ((i, action) in step.expectedActions.withIndex()) {
                    if (step.isStepSatisfied(game.spokenBoard(midend.state, midend.ui, ts), midend.status())) {
                        early += "${step.titleKey.value} before action ${i + 1}"
                    }
                    TutorialLivenessVerifier.applyAction(midend, game, action, ts)
                }
                assertTrue(step.isStepSatisfied(game.spokenBoard(midend.state, midend.ui, ts), midend.status()))
            }
        }
        assertTrue(early.isEmpty(), "Steps accepted too soon: $early")
    }

    @Test
    fun oppositeMarksAndPencilNotesDoNotCountAsAnswers() {
        val accepted = mutableListOf<String>()
        for (name in listOf("slant", "lightup", "tracks", "keen", "towers", "unequal", "undead")) {
            val item = requireNotNull(ShowcaseRegistry.byBackend(name))
            val game = item.game
            val ts = game.preferredTileSize
            val midend = Midend.fromGameId(game, item.tutorial.frozenGameId)
            val index = if (name == "slant") 1 else 0
            for (step in item.tutorial.steps.take(index)) {
                step.expectedActions.forEach { TutorialLivenessVerifier.applyAction(midend, game, it, ts) }
            }
            val step = item.tutorial.steps[index]
            for ((i, action) in step.expectedActions.withIndex()) {
                val alternate = if (action.button == Buttons.LEFT_BUTTON) Buttons.RIGHT_BUTTON else Buttons.LEFT_BUTTON
                val input = if (i == 0) action.copy(button = alternate) else action
                TutorialLivenessVerifier.applyAction(midend, game, input, ts)
            }
            val spoken = game.spokenBoard(midend.state, midend.ui, ts)
            if (step.isStepSatisfied(spoken, midend.status())) accepted += name
        }
        assertTrue(accepted.isEmpty(), "An opposite mark or pencil note passed for $accepted")
    }

    @Test
    fun aTrackSquareDoesNotConnectTwoSquares() {
        val item = requireNotNull(ShowcaseRegistry.byBackend("tracks"))
        val game = item.game
        val ts = game.preferredTileSize
        val midend = Midend.fromGameId(game, item.tutorial.frozenGameId)
        val step = item.tutorial.steps.first()
        val center = ExpectedTutorialAction(UnitSelector.GridCell(4, 1), Buttons.LEFT_BUTTON)
        TutorialLivenessVerifier.applyAction(midend, game, center, ts)
        val spoken = game.spokenBoard(midend.state, midend.ui, ts)
        assertFalse(step.isStepSatisfied(spoken, midend.status()))
    }
}
