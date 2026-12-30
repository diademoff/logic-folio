package com.logicfolio.app

import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import name.boyle.chris.sgtpuzzles.engine.Cancellation
import name.boyle.chris.sgtpuzzles.engine.Description
import name.boyle.chris.sgtpuzzles.engine.Game
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.RandomState
import name.boyle.chris.sgtpuzzles.engine.SaveRecord
import name.boyle.chris.sgtpuzzles.engine.SgtpSave
import name.boyle.chris.sgtpuzzles.engine.SpokenUnit
import name.boyle.chris.sgtpuzzles.engine.Untangle
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class UntangleHintTest {
    private val SpokenUnit.x get() = left + width / 2f
    private val SpokenUnit.y get() = top + height / 2f

    // Swapping two corners crosses the diagonals. Every symmetry of the answer
    // still uses the same four occupied points.
    private fun crossedSquare(): String {
        val square = object : Game by Untangle {
            override fun newDesc(params: Game.Params, random: RandomState, cancel: Cancellation) =
                Description("0-1,0-2,1-2,1-3,2-3", "S;P0:1,1/2;P1:5,1/2;P2:1,5/2;P3:5,5/2")
        }
        val records = Midend.newGame(square, "4", "42").serialise().records.map {
            if (it.key == "NSTATES" || it.key == "STATEPOS") it.copy(value = "2") else it
        }
        val swapped = SaveRecord("MOVE", "P0:1,1/2;P1:5,1/2;P2:5,5/2;P3:1,5/2")
        val save = SgtpSave.of(records + swapped)
        val solved = Midend.fromSave(Untangle, save)
        assertTrue(solved.solve())
        assertEquals(1, solved.status())
        return save.serialise()
    }

    @Test
    fun hintsFreeAnOccupiedCornerAndFinishTheSwap() = SessionFixture("untangle").use {
        with(it) {
            assertNull(controller.loadFromGameIdOrSave(crossedSquare()))
            assertEquals(0, controller.hud.status)
            for (step in 1..3) {
                if (controller.hud.status == 1) break
                assertTrue(controller.hud.canHint)
                val before = assertNotNull(controller.spokenBoard)
                val save = assertNotNull(controller.exportSgtp())
                controller.requestHint(view)
                assertNull(controller.hud.errorBanner)
                assertEquals(save, controller.exportSgtp())
                val source = assertNotNull(controller.hintSource, "Missing source on step $step")
                val target = assertNotNull(controller.hintHighlight)
                assertTrue(before.units.none { it.x == target.x && it.y == target.y })
                controller.onBeginStroke(source.x, source.y, target.x, target.y, view)
                controller.onCommitStroke(target.x, target.y, view)
                assertTrue(controller.spokenBoard != before)
            }
            assertEquals(1, controller.hud.status)
        }
    }
}
