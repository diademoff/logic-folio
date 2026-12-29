package com.logicfolio.app

import android.content.Context
import android.view.View
import com.logicfolio.app.audio.PuzzleSoundEngine
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.session.PuzzleSessionController
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.showcase.ShowcaseRegistry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.robolectric.RuntimeEnvironment

internal class SessionFixture(
    backend: String,
    worker: CoroutineDispatcher = Dispatchers.Main.immediate,
) : AutoCloseable {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sound = PuzzleSoundEngine(context)
    val storage = FolioStorage(context).apply {
        updateSettings { it.copy(hapticsEnabled = false, soundEnabled = false, reducedMotion = true) }
    }
    val view = View(context)
    val showcase = requireNotNull(ShowcaseRegistry.byBackend(backend))
    val controller = PuzzleSessionController(
        showcase, showcase.paletteMapper.resolve(showcase.game, false),
        storage, PuzzleHapticsEngine(context), sound, scope, worker,
    )

    fun loadLesson() {
        check(controller.loadFromGameIdOrSave(showcase.tutorial.frozenGameId) == null)
    }

    override fun close() {
        controller.dispose()
        scope.cancel()
        sound.release()
    }
}
