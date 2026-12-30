package com.logicfolio.app.session

import com.logicfolio.app.board.BoardSizeException
import com.logicfolio.app.board.computeCrispTileSize
import com.logicfolio.app.board.requireBoardFits
import com.logicfolio.app.storage.SavedSession
import com.logicfolio.showcase.DailySeed
import java.util.concurrent.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import name.boyle.chris.sgtpuzzles.engine.Cancellation
import name.boyle.chris.sgtpuzzles.engine.Game
import name.boyle.chris.sgtpuzzles.engine.GenerationCancelled
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.SgtpSave

internal data class LoadedBoard(
    val midend: Midend,
    val saved: SavedSession? = null,
) {
    // Scan the imported history on the worker, including turns after the current position.
    val scoreClosed = saved?.scoreClosed == true || midend.hasSolutionInHistory()
}

/** Only invalid input should be reported to the player. */
internal inline fun <T> readPuzzleInput(read: () -> T): Result<T> = try {
    Result.success(read())
} catch (e: CancellationException) {
    throw e
} catch (e: GenerationCancelled) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}

/** Only the current request may replace the active board. */
internal class SessionLoader(
    private val game: Game,
    private val scope: CoroutineScope,
    private val worker: CoroutineDispatcher,
    private val sizeError: String,
    private val routeError: String,
) {
    private var job: Job? = null
    private var token: Cancellation? = null

    fun cancel() {
        token?.cancel()
        token = null
        job?.cancel()
        job = null
    }

    fun <T> submit(
        create: (Cancellation) -> T,
        onFailure: (String) -> Unit,
        onReady: (T) -> Unit,
    ) {
        cancel()
        val request = Cancellation()
        token = request
        job = scope.launch {
            try {
                val board = withContext(worker) { create(request) }
                if (token === request) onReady(board)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (token === request && e !is GenerationCancelled) onFailure(message(e))
            } finally {
                if (token === request) token = null
            }
        }
    }

    fun load(
        params: String,
        seed: String?,
        date: String?,
        saved: SavedSession?,
        cancel: Cancellation,
    ): LoadedBoard {
        if (saved != null) {
            // A failed resume must never overwrite the only copy of an earlier game.
            return LoadedBoard(restore(SgtpSave.parse(saved.sgtpText), imported = false), saved)
        }
        requireBoardFits(game, params, full = true)
        val effectiveSeed = seed ?: date?.let { DailySeed.forDate(game.backendName, it) }
            ?: "${System.currentTimeMillis()}-${System.nanoTime()}"
        return LoadedBoard(Midend.newGame(game, params, effectiveSeed, cancel = cancel))
    }

    private fun restore(save: SgtpSave, imported: Boolean): Midend {
        requireBoardFits(game, save, imported)
        return Midend.fromSave(game, save)
    }

    fun parse(input: String): LoadedBoard {
        val text = input.trim()
        require(text.isNotEmpty()) { "Empty input" }
        val board = if (text.startsWith("SAVEFILE")) {
            restore(SgtpSave.parse(text), imported = true)
        } else {
            val colon = text.indexOf(':')
            require(colon >= 0 && text.all { it.code in 32..126 }) { "Invalid game ID" }
            if (text.length - colon - 1 > SgtpSave.MAX_VALUE_LENGTH) throw BoardSizeException()
            requireBoardFits(game, text.substringBefore(':'), full = false)
            Midend.validateGameId(game, text, isSeed = false)?.let { throw IllegalArgumentException(it) }
            Midend.fromGameId(game, text)
        }
        // Some games adjust the final geometry using the imported UI state.
        computeCrispTileSize(game, board.params, board.ui, 1080)
        return LoadedBoard(board)
    }

    fun message(error: Throwable): String = when (error) {
        is BoardSizeException -> sizeError
        is RouteTooLongException -> routeError
        else -> error.message ?: "Invalid puzzle data"
    }
}
