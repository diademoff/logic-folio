package com.logicfolio.app.ui

import android.util.LruCache
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import com.logicfolio.app.board.NativeBoardAnimator
import com.logicfolio.app.board.VectorDrawSink
import com.logicfolio.app.board.render.BoardTextPainter
import com.logicfolio.app.board.render.drawNativeBoard
import com.logicfolio.app.session.prepareSolution
import com.logicfolio.app.theme.BoardVisualThemes
import com.logicfolio.app.theme.FolioCategoryAccents
import com.logicfolio.app.theme.LocalBoardTypefaces
import com.logicfolio.app.theme.LocalDarkFraction
import com.logicfolio.showcase.ResolvedBoardPalette
import com.logicfolio.showcase.ShowcaseGame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import name.boyle.chris.sgtpuzzles.engine.BoardGeometry
import name.boyle.chris.sgtpuzzles.engine.BoardSnapshotFactory
import name.boyle.chris.sgtpuzzles.engine.Buttons
import name.boyle.chris.sgtpuzzles.engine.Cancellation
import name.boyle.chris.sgtpuzzles.engine.GameBoardSnapshot
import name.boyle.chris.sgtpuzzles.engine.GenerationCancelled
import name.boyle.chris.sgtpuzzles.engine.Midend
import name.boyle.chris.sgtpuzzles.engine.SgtpSave
import com.logicfolio.showcase.ExpectedTutorialAction

internal class CoverBoardModel(
    val geometry: BoardGeometry,
    val snapshot: GameBoardSnapshot?,
    val vectorSink: VectorDrawSink?,
    val lightPalette: ResolvedBoardPalette,
    val darkPalette: ResolvedBoardPalette,
    val isInProgress: Boolean,
)

/** Bounded in-memory LRU of pre-rendered vector cover models so scrolling incurs zero rebuild cost. */
internal object CoverModelCache {
    private val cache = LruCache<String, CoverBoardModel>(48)

    fun get(key: String): CoverBoardModel? = synchronized(cache) { cache.get(key) }

    fun put(key: String, model: CoverBoardModel) {
        synchronized(cache) { cache.put(key, model) }
    }

    fun buildModel(showcase: ShowcaseGame, savedSgtp: String?): CoverBoardModel {
        val game = showcase.game
        val lightPal = showcase.paletteMapper.resolve(game, false)
        val darkPal = showcase.paletteMapper.resolve(game, true)
        val (midend, liveProgress) = runCatching {
            if (!savedSgtp.isNullOrBlank()) {
                Midend.fromSave(game, SgtpSave.parse(savedSgtp)) to true
            } else {
                Midend.fromGameId(game, showcase.tutorial.frozenGameId) to false
            }
        }.getOrElse {
            Midend.fromGameId(game, showcase.tutorial.frozenGameId) to false
        }
        return try {
            captureMidendModel(showcase, midend, lightPal, darkPal, liveProgress)
        } finally {
            midend.freeDrawState()
        }
    }

    /**
     * Builds a multi-step (up to 5-move) silent deductive demo sequence by replaying curated
     * tutorial moves with cooperative cancellation, falling back to the cancellable solver if needed.
     */
    fun buildDemoFrames(
        showcase: ShowcaseGame,
        isCancelled: () -> Boolean = { false },
    ): List<CoverBoardModel> {
        if (isCancelled()) return emptyList()
        val game = showcase.game
        val lightPal = showcase.paletteMapper.resolve(game, false)
        val darkPal = showcase.paletteMapper.resolve(game, true)
        val midend = runCatching { Midend.fromGameId(game, showcase.tutorial.frozenGameId) }.getOrNull()
            ?: return emptyList()
        val frames = ArrayList<CoverBoardModel>(6)
        try {
            val ts = game.preferredTileSize.coerceIn(28, 48)
            frames.add(captureMidendModel(showcase, midend, lightPal, darkPal, false))
            val actions = showcase.tutorial.steps.flatMap { it.expectedActions } + showcase.tutorial.freeFinishSolution
            for (action in actions) {
                if (isCancelled()) return emptyList()
                if (frames.size >= 5) break
                val beforePos = midend.statePos
                if (applyDemoAction(midend, action, ts) && midend.statePos != beforePos) {
                    frames.add(captureMidendModel(showcase, midend, lightPal, darkPal, false))
                }
            }
            if (frames.size <= 1 && game.canSolve && !isCancelled()) {
                val beforePos = midend.statePos
                val token = object : Cancellation() {
                    override fun check() {
                        if (isCancelled()) throw GenerationCancelled()
                    }
                }
                runCatching { midend.prepareSolution(token) }
                if (!isCancelled() && midend.statePos > beforePos) {
                    frames.add(captureMidendModel(showcase, midend, lightPal, darkPal, false))
                }
            }
        } finally {
            midend.freeDrawState()
        }
        return if (isCancelled()) emptyList() else frames
    }

    private fun applyDemoAction(midend: Midend, action: ExpectedTutorialAction, ts: Int): Boolean {
        val board = runCatching { midend.game.spokenBoard(midend.state, midend.ui, ts) }.getOrNull() ?: return false
        val from = action.target.resolve(board)
        val btn = action.button
        return when {
            !Buttons.isMouseDown(btn) -> {
                if (from != null) {
                    val cx = from.left + from.width / 2
                    val cy = from.top + from.height / 2
                    midend.processKey(cx, cy, Buttons.LEFT_BUTTON, ts)
                    midend.processKey(cx, cy, Buttons.LEFT_RELEASE, ts)
                }
                midend.processKey(0, 0, btn, ts)
                true
            }
            from == null -> false
            action.dragTo != null && action.clickEdgeMidpoint -> {
                val to = action.dragTo!!.resolve(board) ?: return false
                val mx = (from.left + from.width / 2 + to.left + to.width / 2) / 2
                val my = (from.top + from.height / 2 + to.top + to.height / 2) / 2
                midend.processKey(mx, my, btn, ts)
                midend.processKey(mx, my, btn + Buttons.LEFT_RELEASE - Buttons.LEFT_BUTTON, ts)
                true
            }
            action.dragTo != null -> {
                val to = action.dragTo!!.resolve(board) ?: return false
                val fx = from.left + from.width / 2
                val fy = from.top + from.height / 2
                val tx = to.left + to.width / 2
                val ty = to.top + to.height / 2
                val dragBtn = btn + Buttons.LEFT_DRAG - Buttons.LEFT_BUTTON
                val relBtn = btn + Buttons.LEFT_RELEASE - Buttons.LEFT_BUTTON
                midend.processKey(fx, fy, btn, ts)
                midend.processKey((fx + tx) / 2, (fy + ty) / 2, dragBtn, ts)
                midend.processKey(tx, ty, dragBtn, ts)
                midend.processKey(tx, ty, relBtn, ts)
                true
            }
            else -> {
                val cx = from.left + from.width / 2
                val cy = from.top + from.height / 2
                midend.processKey(cx, cy, btn, ts)
                midend.processKey(cx, cy, btn + Buttons.LEFT_RELEASE - Buttons.LEFT_BUTTON, ts)
                true
            }
        }
    }

    private fun captureMidendModel(
        showcase: ShowcaseGame,
        midend: Midend,
        lightPal: ResolvedBoardPalette,
        darkPal: ResolvedBoardPalette,
        isInProgress: Boolean,
    ): CoverBoardModel {
        val game = showcase.game
        val ts = game.preferredTileSize.coerceIn(28, 48)
        val size = game.computeSize(midend.params, midend.ui, ts)
        val geom = BoardGeometry(ts, 0, 0, size.width, size.height)
        val snap = BoardSnapshotFactory.capture(game, midend.state, midend.ui, ts)
        val vec = if (snap == null) {
            VectorDrawSink().apply {
                updateTileScale(ts)
                ensureSurface(size.width, size.height)
                val ds = midend.ensureDrawState(ts, this)
                midend.takeFirstDraw()
                startDraw()
                rect(0, 0, size.width, size.height, 0)
                game.redraw(midend.state, midend.ui, ds, this, ts)
                update(0, 0, size.width, size.height)
                endDraw()
            }
        } else null
        return CoverBoardModel(geom, snap, vec, lightPal, darkPal, isInProgress)
    }
}

/**
 * Renders a live, resolution-independent miniature vector puzzle board directly inside a gallery
 * card, cached into a [GraphicsLayer] for zero-allocation scrolling. Supports a 3-second silent
 * deductive demo playback when [demoActive] is triggered via long-press.
 */
@Composable
internal fun PuzzleCoverPreview(
    showcase: ShowcaseGame,
    savedSgtp: String?,
    demoActive: Boolean,
    onDemoFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cacheKey = remember(showcase.backendName, savedSgtp) {
        "${showcase.backendName}:${savedSgtp.orEmpty()}"
    }
    var baseModel by remember(cacheKey) { mutableStateOf(CoverModelCache.get(cacheKey)) }
    var demoFrames by remember(showcase.backendName) { mutableStateOf<List<CoverBoardModel>>(emptyList()) }
    var demoIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(cacheKey) {
        if (baseModel == null) {
            val built = withContext(Dispatchers.Default) {
                CoverModelCache.buildModel(showcase, savedSgtp)
            }
            CoverModelCache.put(cacheKey, built)
            baseModel = built
        }
    }

    LaunchedEffect(demoActive, showcase.backendName) {
        if (!demoActive) {
            demoIndex = 0
            demoFrames = emptyList()
            return@LaunchedEffect
        }
        try {
            val built = withContext(Dispatchers.Default) {
                CoverModelCache.buildDemoFrames(showcase) { !isActive }
            }
            if (built.size <= 1) {
                delay(1200L)
                onDemoFinished()
                return@LaunchedEffect
            }
            demoFrames = built
            val stepDelay = (2600L / built.size.coerceAtLeast(1)).coerceIn(420L, 650L)
            for (i in built.indices) {
                demoIndex = i
                delay(stepDelay)
            }
            delay(450L)
            onDemoFinished()
        } finally {
            demoFrames = emptyList()
            demoIndex = 0
        }
    }

    val activeModel = if (demoActive && demoFrames.isNotEmpty()) {
        demoFrames[demoIndex.coerceIn(0, demoFrames.lastIndex)]
    } else {
        baseModel
    }

    val darkFractionState = LocalDarkFraction.current
    val boardTypefaces = LocalBoardTypefaces.current
    val textPainter = remember { BoardTextPainter() }
    val idleAnimator = remember { NativeBoardAnimator() }
    val coverLayer = rememberGraphicsLayer()
    val accentSpec = remember(showcase.category) { FolioCategoryAccents.of(showcase.category) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                if (boardTypefaces != null) textPainter.setTypefaces(boardTypefaces.first, boardTypefaces.second)
                val center = Offset(size.width * 0.5f, size.height * 0.52f)
                val radius = maxOf(size.width, size.height) * 0.68f
                val lightWash = Brush.radialGradient(
                    colors = listOf(accentSpec.lightAura.copy(alpha = 0.12f), Color.Transparent),
                    center = center,
                    radius = radius,
                )
                val darkWash = Brush.radialGradient(
                    colors = listOf(accentSpec.darkAura.copy(alpha = 0.16f), Color.Transparent),
                    center = center,
                    radius = radius,
                )
                var recordedModel: CoverBoardModel? = null
                var recordedDarkBucket = -1
                onDrawBehind {
                    val liveDf = darkFractionState.value
                    drawRect(if (liveDf > 0.5f) darkWash else lightWash)
                    val m = activeModel ?: return@onDrawBehind
                    val darkBucket = (liveDf * 20f).toInt()
                    if (recordedModel !== m || recordedDarkBucket != darkBucket) {
                        recordedModel = m
                        recordedDarkBucket = darkBucket
                        val bw = m.geometry.width.toFloat().coerceAtLeast(1f)
                        val bh = m.geometry.height.toFloat().coerceAtLeast(1f)
                        val pad = minOf(size.width, size.height) * 0.08f
                        val scale = minOf((size.width - pad * 2f) / bw, (size.height - pad * 2f) / bh)
                        val dx = (size.width - bw * scale) * 0.5f
                        val dy = (size.height - bh * scale) * 0.5f
                        coverLayer.record {
                            withTransform({
                                translate(left = dx, top = dy)
                                scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
                            }) {
                                if (m.snapshot != null) {
                                    drawNativeBoard(
                                        snapshot = m.snapshot,
                                        geometry = m.geometry,
                                        theme = BoardVisualThemes.lerp(liveDf),
                                        anim = idleAnimator,
                                        textPainter = textPainter,
                                        nowMs = 0L,
                                    )
                                } else if (m.vectorSink != null) {
                                    m.vectorSink.drawTo(
                                        scope = this,
                                        lightPalette = m.lightPalette,
                                        darkPalette = m.darkPalette,
                                        darkFraction = liveDf,
                                        textPainter = textPainter,
                                    )
                                }
                            }
                        }
                    }
                    drawLayer(coverLayer)
                }
            },
    )
}
