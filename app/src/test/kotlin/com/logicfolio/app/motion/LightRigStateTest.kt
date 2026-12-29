package com.logicfolio.app.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LightRigStateTest {
    @Test
    fun stationaryNoiseLeavesTheDisplayedLightUnchanged() {
        val rig = LightRigState()
        rig.updateTarget(0f, 0f)
        val start = listOf(rig.x, rig.y, rig.z)
        repeat(500) { sample ->
            val noise = if (sample % 2 == 0) 0.002f else -0.002f
            rig.updateTarget(noise, -noise)
            assertEquals(start, listOf(rig.x, rig.y, rig.z))
        }
    }

    @Test
    fun aSlowTiltAccumulatesAndTheLightSettlesAfterReturningToCenter() {
        val rig = LightRigState()
        rig.updateTarget(0f, 0f)
        val x = rig.x
        val y = rig.y
        repeat(500) { sample ->
            val tilt = sample / 1000f
            val beforeX = rig.x
            val beforeY = rig.y
            val beforeZ = rig.z
            rig.updateTarget(tilt, -tilt)
            val dx = rig.x - beforeX
            val dy = rig.y - beforeY
            val dz = rig.z - beforeZ
            assertTrue(dx * dx + dy * dy + dz * dz < 0.006f * 0.006f)
            if (sample == 250) assertTrue(rig.x > x + 0.1f)
        }
        assertTrue(rig.x > x + 0.2f)
        assertTrue(rig.y < y - 0.1f)
        assertEquals(1f, rig.x * rig.x + rig.y * rig.y + rig.z * rig.z, 1e-5f)

        repeat(100) { rig.updateTarget(0f, 0f) }
        assertEquals(x, rig.x, 0.005f)
        assertEquals(y, rig.y, 0.005f)
        val settled = listOf(rig.x, rig.y, rig.z)
        repeat(500) {
            rig.updateTarget(0f, 0f)
            assertEquals(settled, listOf(rig.x, rig.y, rig.z))
        }
    }
}
