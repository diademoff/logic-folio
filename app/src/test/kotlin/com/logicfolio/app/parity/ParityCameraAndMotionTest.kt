package com.logicfolio.app.parity

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.logicfolio.app.R
import com.logicfolio.app.board.BOARD_FIT_FRACTION
import com.logicfolio.app.board.BoardCameraState
import com.logicfolio.app.board.RASTER_ZOOM_MAX_SIDE_PX
import com.logicfolio.app.board.computeCrispTileSize
import com.logicfolio.app.board.computeZoomTileSize
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.theme.FolioMotion
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.showcase.ShowcaseRegistry
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import name.boyle.chris.sgtpuzzles.engine.BoardSnapshotFactory
import name.boyle.chris.sgtpuzzles.engine.Midend
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ParityCameraAndMotionTest {

    @Test
    fun allBitmapGamesFitCrisplyWithoutOvershootingViewportBounds() {
        val viewports = listOf(
            IntSize(1080, 1500),
            IntSize(1500, 900),
            IntSize(1600, 2000),
        )
        val bitmapGames = ShowcaseRegistry.all.mapNotNull { entry ->
            val paramsText = entry.game.presets().firstOrNull()?.params
                ?: entry.game.encodeParams(entry.game.defaultParams(), true)
            val m = Midend.newGame(entry.game, paramsText, "12345")
            if (BoardSnapshotFactory.capture(entry.game, m.state, m.ui, 32) == null) entry to m else null
        }
        assertTrue(bitmapGames.size >= 30, "Expected 32 bitmap games, found ${bitmapGames.size}")

        for ((entry, m) in bitmapGames) {
            for (vp in viewports) {
                val ts = computeCrispTileSize(entry.game, m.params, m.ui, vp.width, vp.height)
                val size = entry.game.computeSize(m.params, m.ui, ts)
                val cam = BoardCameraState()
                cam.fitTo(vp, size.width, size.height)
                assertTrue(size.width <= RASTER_ZOOM_MAX_SIDE_PX && size.height <= RASTER_ZOOM_MAX_SIDE_PX)
                assertTrue(size.width * cam.fitScale <= vp.width * BOARD_FIT_FRACTION + 2f)
                assertTrue(size.height * cam.fitScale <= vp.height * BOARD_FIT_FRACTION + 2f)
                assertTrue(cam.fitScale <= 1.25f, "${entry.backendName} fitScale=${cam.fitScale} at $vp")
            }
        }
    }

    @Test
    fun bitmapZoomTileSizeRespects2048CapAndResizePreservesFullMaxZoomAndFocus() {
        val targets = listOf("pattern", "keen", "map").map { checkNotNull(ShowcaseRegistry.byBackend(it)) }
        val vp = IntSize(1080, 1500)
        for (entry in targets) {
            val paramsText = entry.game.presets().firstOrNull()?.params
                ?: entry.game.encodeParams(entry.game.defaultParams(), true)
            val m = Midend.newGame(entry.game, paramsText, "12345")
            val baseTs = computeCrispTileSize(entry.game, m.params, m.ui, vp.width, vp.height)
            val baseSize = entry.game.computeSize(m.params, m.ui, baseTs)
            val cam = BoardCameraState()
            cam.fitTo(vp, baseSize.width, baseSize.height)
            val maxZoom = cam.maxScale(isBitmap = true) / cam.fitScale

            for (zoom in listOf(2.0f, maxZoom)) {
                val zoomTs = computeZoomTileSize(entry.game, m.params, m.ui, baseTs, zoom)
                val zoomSize = entry.game.computeSize(m.params, m.ui, zoomTs)
                assertTrue(
                    zoomSize.width <= RASTER_ZOOM_MAX_SIDE_PX && zoomSize.height <= RASTER_ZOOM_MAX_SIDE_PX,
                    "${entry.backendName} zoom $zoom exceeded 2048 cap: ${zoomSize.width}x${zoomSize.height}",
                )
                assertTrue(zoomTs >= baseTs)

                cam.fitTo(vp, baseSize.width, baseSize.height)
                cam.zoomAt(Offset(vp.width * 0.5f, vp.height * 0.5f), zoom, isBitmap = true)
                val relBefore = cam.scale / cam.fitScale
                val beforeCenter = cam.screenToGame(Offset(vp.width * 0.5f, vp.height * 0.5f))
                val normX = beforeCenter.x / baseSize.width
                val normY = beforeCenter.y / baseSize.height

                cam.resize(vp, zoomSize.width, zoomSize.height, isBitmap = true)
                val relAfter = cam.scale / cam.fitScale
                val expectedRel = minOf(relBefore, cam.maxScale(isBitmap = true) / cam.fitScale)
                assertTrue(abs(relAfter - expectedRel) <= 0.01f, "${entry.backendName} zoom $relBefore -> $relAfter (expected $expectedRel)")
                assertTrue(relAfter >= relBefore * 0.97f, "${entry.backendName} zoom dropped >3%: $relBefore -> $relAfter")
                val afterCenter = cam.screenToGame(Offset(vp.width * 0.5f, vp.height * 0.5f))
                val driftPx = hypot(
                    (afterCenter.x - normX * zoomSize.width).toDouble(),
                    (afterCenter.y - normY * zoomSize.height).toDouble(),
                )
                assertTrue(driftPx <= 1.0, "${entry.backendName} focus drifted by $driftPx px")
            }
        }
    }

    @Test
    fun resizeClampsBitmapZoomTo2048CapOnLargeTabletViewport() {
        val phoneVp = IntSize(800, 1000)
        val tabletVp = IntSize(1600, 2000)
        val cam = BoardCameraState()
        cam.fitTo(phoneVp, 700, 700)
        cam.zoomAt(Offset(400f, 500f), 3.9f, isBitmap = true)
        assertTrue(cam.scale / cam.fitScale > 3.5f)

        // Unfolding/resizing onto a large tablet viewport where maxScale(true)/fitScale < 4.0
        // must clamp relative zoom to the 2048 px bitmap cap instead of allowing 4x.
        cam.resize(tabletVp, 1400, 1400, isBitmap = true)
        val maxRel = cam.maxScale(isBitmap = true) / cam.fitScale
        assertTrue(maxRel < 3.5f, "Expected tablet bitmap maxRel < 3.5, got $maxRel")
        assertTrue(
            cam.scale <= cam.maxScale(isBitmap = true) + 1e-4f,
            "resize() exceeded 2048 bitmap cap: scale=${cam.scale}, max=${cam.maxScale(isBitmap = true)}",
        )
    }

    @Test
    fun flingPinchAndSettleExecuteRealBoardCameraPhysicsWithinSpec() = runBlocking {
        var nowNs = 0L
        val clock = object : MonotonicFrameClock {
            override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
                nowNs += 16_000_000L
                return onFrame(nowNs)
            }
        }
        withContext(clock) {
            val cam = BoardCameraState()
            val vp = IntSize(1080, 1500)
            cam.fitTo(vp, 900, 900)
            cam.zoomAt(Offset(540f, 750f), 2.5f, isBitmap = false)
            val startX = cam.offsetX

            // Real BoardCameraState.fling must travel and settle within <= 600 ms.
            var settled = false
            val t0 = nowNs
            cam.fling(velocityX = 2000f, velocityY = 0f, scope = this, reducedMotion = false) { settled = true }
            while (!settled && (nowNs - t0) < 2_000_000_000L) yield()
            val elapsedMs = (nowNs - t0) / 1_000_000L
            assertTrue(settled, "BoardCameraState.fling did not settle")
            assertTrue(elapsedMs <= 600L, "Real fling settled in ${elapsedMs}ms (> 600ms)")
            assertTrue(cam.offsetX != startX, "Fling must move camera offset")

            // Real BoardCameraState.pinch past maxScale -> settle snaps cleanly back into [fitScale, maxScale].
            val focus = Offset(540f, 750f)
            cam.pinch(focus, focus, factor = 2.0f, isBitmap = false)
            assertTrue(cam.scale > cam.maxScale(isBitmap = false), "Pinch must allow temporary rubber-band overscale")
            var pinSettled = false
            cam.settle(Animatable(cam.scale), Animatable(cam.offsetX), Animatable(cam.offsetY), this, isBitmap = false) {
                pinSettled = true
            }
            while (!pinSettled && (nowNs - t0) < 4_000_000_000L) yield()
            assertTrue(pinSettled, "BoardCameraState.settle did not settle")
            assertTrue(cam.scale <= cam.maxScale(isBitmap = false) + 0.01f, "settle failed to clamp scale=${cam.scale}")
        }

        val decay = exponentialDecay<Float>(frictionMultiplier = 4.6f).vectorize(Float.VectorConverter)
        for (v in listOf(1000f, 2000f, 3000f)) {
            val durMs = decay.getDurationNanos(AnimationVector1D(0f), AnimationVector1D(v)) / 1_000_000L
            assertTrue(durMs in 150L..600L, "Fling duration for v=$v px/s was ${durMs}ms (limit <= 600ms)")
        }
        val zeta = FolioMotion.snappyTile.dampingRatio.toDouble()
        val overshoot = exp(-PI * zeta / sqrt(1.0 - zeta * zeta))
        assertTrue(overshoot <= 0.02, "snappyTile overshoot $overshoot exceeds 2%")
    }

    @Test
    fun animateFitWithReducedMotionSnapsImmediatelyAndResetsZoom() = runBlocking {
        val cam = BoardCameraState()
        val vp = IntSize(1080, 1500)
        cam.fitTo(vp, 900, 900)
        cam.zoomAt(Offset(540f, 750f), 2.2f, isBitmap = false)
        assertTrue(cam.isZoomed)
        var settled = false
        cam.animateFitTo(vp, 900, 900, this, reducedMotion = true) { settled = true }
        assertTrue(settled)
        assertTrue(!cam.isZoomed)
        assertEquals(cam.fitScale, cam.scale, 1e-4f)
    }

    @Test
    fun peekThemeModeMatchesStoredSelectionAcrossAllModes() {
        val ctx = RuntimeEnvironment.getApplication()
        val storage = FolioStorage(ctx)
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM)) {
            storage.updateSettings { it.copy(themeMode = mode) }
            assertEquals(mode, FolioStorage.peekThemeMode(ctx))
        }
        assertTrue(R.style.Theme_LogicFolio_Light != 0)
        assertTrue(R.style.Theme_LogicFolio_Dark != 0)
    }
}
