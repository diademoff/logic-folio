package com.logicfolio.app.board

import androidx.compose.ui.graphics.asAndroidBitmap
import com.logicfolio.showcase.WarmPaperPaletteMapper
import name.boyle.chris.sgtpuzzles.engine.Fifteen
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class RetainedDrawSinkTest {
    private val sink = RetainedDrawSink(WarmPaperPaletteMapper.resolve(Fifteen, isDark = false))

    @Test
    fun resizingKeepsThePreviousFrameDrawable() {
        sink.ensureSurface(32, 32)
        val frame = requireNotNull(sink.imageBitmap)
        assertTrue(sink.ensureSurface(64, 64))
        assertNotSame(frame, sink.imageBitmap)
        assertFalse(frame.asAndroidBitmap().isRecycled)
    }

    @Test
    fun releaseDropsReferencesAndAllowsRecreation() {
        sink.ensureSurface(32, 32)
        val frame = requireNotNull(sink.imageBitmap)
        sink.release()
        assertNull(sink.imageBitmap)
        assertFalse(frame.asAndroidBitmap().isRecycled)
        assertTrue(sink.ensureSurface(32, 32))
        assertNotSame(frame, sink.imageBitmap)
    }

    @Test
    fun invalidDimensionsLeaveTheLastFrameIntact() {
        sink.ensureSurface(32, 32)
        val frame = requireNotNull(sink.imageBitmap)
        for ((width, height) in listOf(2049 to 8, 8 to 2049, 0 to 8, 8 to -1)) {
            assertThrows(IllegalArgumentException::class.java) { sink.ensureSurface(width, height) }
            assertThrows(IllegalArgumentException::class.java) { sink.blitterNew(width, height) }
            assertSame(frame, sink.imageBitmap)
            assertFalse(frame.asAndroidBitmap().isRecycled)
        }
    }
}
