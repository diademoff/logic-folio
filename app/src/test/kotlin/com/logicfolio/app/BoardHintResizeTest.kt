package com.logicfolio.app

import kotlin.coroutines.CoroutineContext
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineDispatcher
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BoardHintResizeTest {
    @Test
    fun cursorOnlyBoardDoesNotOfferOrRunAnUnavailableHint() {
        var jobs = 0
        val worker = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                jobs++
                block.run()
            }
        }
        SessionFixture("pattern", worker).use { fixture ->
            val controller = fixture.controller
            val clues = List(50) { "25" }.joinToString("/")
            assertNull(controller.loadFromGameIdOrSave("25x25:$clues"))
            assertEquals(0, controller.hud.status)
            assertEquals(1, assertNotNull(controller.spokenBoard).units.size)
            assertFalse(controller.hud.canHint)

            controller.requestHint(fixture.view)

            assertEquals(0, jobs)
            assertNull(controller.hintHighlight)
            assertNull(controller.hud.hintMessage)
        }
    }

    @Test
    fun resizingNeverLeavesAHintAtTheOldPixelCoordinates() {
        SessionFixture("solo").use { fixture ->
            fixture.loadLesson()
            val controller = fixture.controller
            val initialTile = controller.boardGeometry.tileSize
            controller.requestHint(fixture.view)
            val target = assertNotNull(controller.hintHighlight)
            assertNotNull(controller.hud.hintMessage)

            controller.updateViewportSize(480)

            assertNotEquals(initialTile, controller.boardGeometry.tileSize)
            val highlight = controller.hintHighlight
            if (highlight == null) {
                assertNull(controller.hud.hintMessage)
            } else {
                val cell = assertNotNull(controller.spokenBoard).units.single {
                    it.row == target.row && it.column == target.column
                }
                assertEquals(target.text, controller.hud.hintMessage)
                assertEquals(cell.row, highlight.row)
                assertEquals(cell.column, highlight.column)
                assertEquals(cell.left, highlight.left)
                assertEquals(cell.top, highlight.top)
                assertEquals(cell.width, highlight.width)
                assertEquals(cell.height, highlight.height)
            }
        }
    }
}
