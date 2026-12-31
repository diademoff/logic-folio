package com.logicfolio.app

import com.logicfolio.app.ui.FrameSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AdaptiveGlassTierTest {
    @Test
    fun samplesOnlyActiveFramesAfterWarmup() {
        val sample = FrameSample(100f)
        fun record(ms: Long) = sample.record(ms * 1_000_000L, duration = 6_000_000L)
        for (ms in 0L..400L step 20L) assertNull(record(ms))
        assertNull(record(5_400L))
        repeat(19) { assertNull(record(5_410L + it * 10)) }
        assertEquals(false, record(5_600L))
    }

    @Test
    fun demotesOnlyBeyondSlowFrameShareOrMeanCostLimits() {
        fun lightTier(slow: Int, longMs: Int, regularMs: Int = 10): Boolean? {
            val sample = FrameSample(100f)
            var now = 0L
            sample.record(now, duration = 0L)
            now += 400_000_000L
            sample.record(now, duration = 10_000_000L)
            var result: Boolean? = null
            repeat(20) {
                val duration = (if (it < slow) longMs else regularMs) * 1_000_000L
                now += duration
                result = sample.record(now, duration)
            }
            return result
        }
        assertEquals(false, lightTier(4, 20))
        assertEquals(true, lightTier(5, 20))
        assertEquals(false, lightTier(0, 0, 13))
        assertEquals(true, lightTier(0, 0, 14))
    }
}
