package com.logicfolio.app.ui

import android.graphics.Typeface
import android.util.LruCache
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntSize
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

/** Keep GPU resources in the composition. Only the immutable model enters the process LRU. */
internal class PreparedCover(
    val backendName: String,
    val savedSgtp: String?,
    val layer: GraphicsLayer,
) {
    val key = "$backendName:${savedSgtp.orEmpty()}"
    private val initialModel = CoverModelCache.get(key)
    val needsLoad = initialModel == null
    var model by mutableStateOf(initialModel)
    private var recorded: CoverBoardModel? = null
    private var recordedDark = -1
    private var fonts: Pair<Typeface, Typeface>? = null
    private val painter = BoardTextPainter()
    private val animator = NativeBoardAnimator()

    /** Record in board coordinates. A change of viewport never invalidates the artwork. */
    fun draw(
        scope: DrawScope,
        board: CoverBoardModel,
        typefaces: Pair<Typeface, Typeface>?,
        dark: Float,
        zoom: Float,
    ) = with(scope) {
        val w = board.geometry.width.coerceAtLeast(1)
        val h = board.geometry.height.coerceAtLeast(1)
        val bucket = (dark * 20f).toInt()
        if (recorded !== board || recordedDark != bucket || fonts != typefaces) {
            typefaces?.let { painter.setTypefaces(it.first, it.second) }
            layer.record(size = IntSize(w, h)) {
                if (board.snapshot != null) {
                    drawNativeBoard(
                        snapshot = board.snapshot,
                        geometry = board.geometry,
                        theme = BoardVisualThemes.lerp(dark),
                        anim = animator,
                        textPainter = painter,
                        nowMs = 0L,
                    )
                } else {
                    board.vectorSink?.drawTo(
                        scope = this,
                        lightPalette = board.lightPalette,
                        darkPalette = board.darkPalette,
                        darkFraction = dark,
                        textPainter = painter,
                    )
                }
            }
            recorded = board
            recordedDark = bucket
            fonts = typefaces
        }
        val scale = maxOf(size.width / w, size.height / h) * zoom
        val left = (size.width - w * scale) * 0.5f
        val top = (size.height - h * scale) * 0.5f
        withTransform({
            translate(left, top)
            scale(scale, scale, Offset.Zero)
        }) { drawLayer(layer) }
    }
}

internal val LocalDailyCover = compositionLocalOf<PreparedCover?> { null }

@Composable
internal fun rememberPreparedCover(
    showcase: ShowcaseGame,
    savedSgtp: String?,
    share: Boolean = true,
): PreparedCover {
    val daily = LocalDailyCover.current
    if (share && daily != null && daily.backendName == showcase.backendName && daily.savedSgtp == savedSgtp) {
        return daily
    }
    val layer = rememberGraphicsLayer()
    val cover = remember(showcase.backendName, savedSgtp, layer) {
        PreparedCover(showcase.backendName, savedSgtp, layer)
    }
    if (cover.needsLoad) {
        LaunchedEffect(cover) {
            val model = withContext(Dispatchers.Default) { CoverModelCache.buildModel(showcase, savedSgtp) }
            CoverModelCache.put(cover.key, model)
            cover.model = model
        }
    }
    return cover
}

/** The hero and settings share a recording, while a demo has a private, short-lived one. */
@Composable
internal fun PuzzleCoverPreview(
    showcase: ShowcaseGame,
    savedSgtp: String?,
    demoActive: Boolean,
    onDemoFinished: () -> Unit,
    modifier: Modifier = Modifier,
    zoom: Float = 1.14f,
) {
    val cover = rememberPreparedCover(showcase, savedSgtp, share = !demoActive)
    var demoFrame by remember(cover) { mutableStateOf<CoverBoardModel?>(null) }
    if (demoActive) {
        val covered = LocalFolioSheetState.current?.isVisible == true
        LaunchedEffect(cover, covered) {
            if (covered) {
                onDemoFinished()
                return@LaunchedEffect
            }
            try {
                val frames = withContext(Dispatchers.Default) {
                    CoverModelCache.buildDemoFrames(showcase) { !isActive }
                }
                if (frames.size > 1) {
                    val stepDelay = (2600L / frames.size).coerceIn(420L, 650L)
                    for (frame in frames) {
                        demoFrame = frame
                        delay(stepDelay)
                    }
                    delay(450L)
                }
                onDemoFinished()
            } finally {
                demoFrame = null
            }
        }
    }

    val darkFraction = LocalDarkFraction.current
    val typefaces = LocalBoardTypefaces.current
    val accent = FolioCategoryAccents.of(showcase.category)
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val center = Offset(size.width * 0.5f, size.height * 0.52f)
                val radius = maxOf(size.width, size.height).coerceAtLeast(1f) * 0.68f
                fun tint(color: Color) = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = 0.18f), color.copy(alpha = 0f)),
                    center = center,
                    radius = radius,
                )
                val lightWash = tint(accent.lightAura)
                val darkWash = tint(accent.darkAura)
                onDrawBehind {
                    val dark = darkFraction.value
                    drawRect(if (dark > 0.5f) darkWash else lightWash)
                    val board = demoFrame ?: cover.model ?: return@onDrawBehind
                    cover.draw(this, board, typefaces, dark, zoom)
                }
            },
    )
}
