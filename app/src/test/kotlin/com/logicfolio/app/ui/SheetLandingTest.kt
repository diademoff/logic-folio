package com.logicfolio.app.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SheetLandingTest {
    @Test
    fun projectionAndFastThrowsUseSheetUnitsInBothDirections() {
        assertFalse(sheetLanding(0.38f, 0f).dismiss)
        assertTrue(sheetLanding(0.28f, 0.8f).dismiss)
        assertFalse(sheetLanding(0.45f, -0.8f).dismiss)
        assertTrue(sheetLanding(0.01f, 1.41f).dismiss)
        assertFalse(sheetLanding(0.9f, -1.41f).dismiss)
        assertEquals(4.5f, sheetLanding(0.4f, 100f).velocity)
        assertEquals(-4.5f, sheetLanding(0.4f, -100f).velocity)
    }

    @Test
    fun landingStiffnessIsContinuousAndBounded() {
        assertEquals(15.5f * 15.5f, sheetLanding(0.15f, 0f).stiffness)
        assertEquals(400f, sheetLanding(0.1f, -2f).stiffness, 0.01f)
        assertEquals(400f, sheetLanding(0.9f, 2f).stiffness, 0.01f)
        assertEquals(42f * 42f, sheetLanding(1f, 3f).stiffness)
        assertEquals(42f * 42f, sheetLanding(0f, -3f).stiffness)
    }

    @Test
    fun upwardPullIsBoundedAndIndependentOfEventFrequency() {
        val single = dragSheet(0f, -0.4f, 0.1f)
        assertTrue(single > -0.1f && single < 0f)
        var many = 0f
        repeat(40) { many = dragSheet(many, -0.01f, 0.1f) }
        assertEquals(single, many, 0.0001f)
        assertEquals(0.02f, dragSheet(many, 0.42f, 0.1f), 0.0001f)
        assertEquals(1f, dragSheet(0.99f, 0.1f, 0.1f))
    }
}
