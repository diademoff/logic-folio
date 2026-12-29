package com.logicfolio.app.audio

import android.media.SoundPool
import java.util.concurrent.ConcurrentHashMap
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadows.ShadowSoundPool

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [CountingSoundPool::class])
class PuzzleSoundLifecycleTest {
    private val sound = PuzzleSoundEngine(RuntimeEnvironment.getApplication())

    @After
    fun reset() {
        sound.release()
        CountingSoundPool.loadedPools.clear()
        CountingSoundPool.loads = 0
        CountingSoundPool.releases = 0
        CountingSoundPool.onFirstLoad = {}
    }

    @Test
    fun lateWarmupDoesNotStartAfterRelease() {
        sound.release()
        sound.warmUpOffMainThread()
        assertEquals(0, CountingSoundPool.loads)
    }

    @Test
    fun releaseDuringWarmupClosesThePendingPoolExactlyOnce() {
        CountingSoundPool.onFirstLoad = sound::release
        sound.warmUpOffMainThread()
        assertEquals(1, CountingSoundPool.releases)
        sound.release()
        assertEquals(1, CountingSoundPool.releases)
    }

    @Test
    fun releasingAnotherPoolDoesNotCountAsEngineCleanup() {
        val other = SoundPool.Builder().setMaxStreams(1).build()
        sound.warmUpOffMainThread()
        other.release()
        assertEquals(0, CountingSoundPool.releases)
        sound.release()
        assertEquals(1, CountingSoundPool.releases)
    }

    @Test
    fun failedWarmupClosesThePendingPoolAndAllowsRetry() {
        CountingSoundPool.onFirstLoad = { error("Unavailable audio output") }
        sound.warmUpOffMainThread()
        assertEquals(1, CountingSoundPool.releases)
        sound.warmUpOffMainThread()
        val loaded = CountingSoundPool.loads
        assertTrue(loaded > 1)
        sound.warmUpOffMainThread()
        assertEquals(loaded, CountingSoundPool.loads)
        sound.release()
        assertEquals(2, CountingSoundPool.releases)
    }
}

@Implements(SoundPool::class)
class CountingSoundPool : ShadowSoundPool() {
    @RealObject private lateinit var pool: SoundPool

    companion object {
        // Android finalizes each pool by calling release. Hold this test's sampled pools
        // until teardown and ignore cleanup of any older instance.
        val loadedPools = ConcurrentHashMap.newKeySet<SoundPool>()
        var loads = 0
        var releases = 0
        var onFirstLoad: () -> Unit = {}
    }

    @Implementation
    override fun load(path: String, priority: Int): Int {
        loadedPools.add(pool)
        if (++loads == 1) onFirstLoad()
        return loads
    }

    @Implementation
    protected fun release() {
        if (pool in loadedPools) releases++
    }
}
