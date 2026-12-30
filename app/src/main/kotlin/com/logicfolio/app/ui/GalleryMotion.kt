package com.logicfolio.app.ui

import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.logicfolio.app.R
import com.logicfolio.app.theme.FolioMotion
import com.logicfolio.app.theme.FolioSerifFontFamily
import com.logicfolio.app.theme.FolioShapes
import com.logicfolio.app.theme.LocalReducedMotion
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * Quantized RenderEffect blur cache for dissolving header typography on Android 12+.
 *
 * Uses 1 px quantized steps (at most 24 cached objects) with [Shader.TileMode.DECAL] so blur
 * halos fade cleanly without edge streaking, and returns `null` when radius <= 0.5 px to drop
 * the offscreen render target.
 */
internal object FolioElementBlurCache {
    private val cache = ConcurrentHashMap<Int, RenderEffect>()

    fun element(radiusPx: Float): RenderEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !(radiusPx > 0.5f)) return null
        val step = radiusPx.coerceAtMost(24f).roundToInt().coerceAtLeast(1)
        return cache.getOrPut(step) {
            android.graphics.RenderEffect
                .createBlurEffect(step.toFloat(), step.toFloat(), Shader.TileMode.DECAL)
                .asComposeRenderEffect()
        }
    }
}

/**
 * Hysteresis-latched collapse progress for the Gallery header.
 *
 * Flips to collapsed once scroll passes [enterDp] (or item 0 leaves) and expands again only when
 * scrolled back above [exitDp], driving a soft spring ([FolioMotion.headerDissolve]) that always
 * settles cleanly without fighting the finger's scroll inertia.
 */
@Composable
internal fun rememberGridCollapseProgress(
    gridState: LazyGridState,
    enterDp: Dp = 24.dp,
    exitDp: Dp = 6.dp,
): Pair<State<Float>, Boolean> {
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val enterPx = with(density) { enterDp.toPx() }
    val exitPx = with(density) { exitDp.toPx() }
    var collapsed by remember(gridState) {
        val initial = Snapshot.withoutReadObservation {
            gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > enterPx
        }
        mutableStateOf(initial)
    }
    LaunchedEffect(gridState, enterPx, exitPx) {
        snapshotFlow {
            gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
        }.collect { (index, offset) ->
            when {
                index > 0 || offset > enterPx -> if (!collapsed) collapsed = true
                offset < exitPx -> if (collapsed) collapsed = false
            }
        }
    }
    val progress = animateFloatAsState(
        targetValue = if (collapsed) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else FolioMotion.headerDissolve,
        label = "galleryHeaderDissolve",
    )
    return progress to collapsed
}

/**
 * Layer-only scroll depth entrance for grid cards entering from the bottom viewport edge.
 * Reads [LazyGridState.layoutInfo] strictly inside [graphicsLayer] (zero recompositions).
 */
internal fun Modifier.scrollDepth(
    state: LazyGridState,
    key: Any,
    reducedMotion: Boolean,
): Modifier = if (reducedMotion) {
    this
} else {
    graphicsLayer {
        val info = state.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.key == key } ?: return@graphicsLayer
        val h = item.size.height.coerceAtLeast(1)
        val raw = ((info.viewportEndOffset - item.offset.y).toFloat() / h).coerceIn(0f, 1f)
        if (raw >= 0.999f) return@graphicsLayer
        val eased = FastOutSlowInEasing.transform(raw)
        val s = lerp(0.94f, 1f, eased)
        scaleX = s
        scaleY = s
        alpha = lerp(0.55f, 1f, eased)
        translationY = (1f - eased) * 20.dp.toPx()
    }
}

/**
 * Layer-only staggered entrance cascade for cards newly revealed by a category switch.
 */
internal fun Modifier.cascadeIn(
    appearing: Boolean,
    order: Int,
    generation: Int,
    reducedMotion: Boolean,
): Modifier = if (!appearing || reducedMotion) {
    this
} else {
    composed {
        val progress = remember(generation) { Animatable(0f) }
        LaunchedEffect(generation) {
            delay(order.coerceIn(0, 7) * 24L)
            progress.animateTo(1f, spring(dampingRatio = 0.80f, stiffness = 420f))
        }
        graphicsLayer {
            val v = progress.value
            if (v < 0.999f) {
                val s = lerp(0.92f, 1f, v)
                scaleX = s
                scaleY = s
                alpha = v.coerceIn(0f, 1f)
                translationY = (1f - v) * 16.dp.toPx()
            }
        }
    }
}

/**
 * Editorial Gallery header with optical title dissolve and gliding sticky category dock.
 *
 * As scroll crosses the hysteresis latch (`24 dp / 6 dp`), the serif title fades rapidly
 * (`1 - 1.6p`), scales down from the leading edge (`1 -> 0.82`), and softly defocuses via
 * [FolioElementBlurCache] (dropping the RenderEffect once alpha hits 0), while the [categoryBar]
 * glides smoothly up to dock below the status bar over a 4-stop docked vertical scrim and
 * smoothly reserves trailing room for the settings button.
 */
@Composable
internal fun GalleryCollapsibleHeader(
    totalSolved: Int,
    gridState: LazyGridState,
    isRtl: Boolean,
    onOpenSettings: () -> Unit,
    categoryBar: @Composable () -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    val (collapseState, isCollapsed) = rememberGridCollapseProgress(gridState = gridState)
    val progressProvider = remember(collapseState) { { collapseState.value } }
    val pageColor = MaterialTheme.colorScheme.background
    val density = LocalDensity.current
    val defaultTitlePx = with(density) { 64.dp.toPx() }
    val defaultBarPx = with(density) { 42.dp.toPx() }
    var measuredTitlePx by rememberSaveable { mutableFloatStateOf(0f) }
    var measuredBarPx by rememberSaveable { mutableFloatStateOf(0f) }
    val titleTravelPx = if (measuredTitlePx > 0f) measuredTitlePx else defaultTitlePx
    val barHeightPx = if (measuredBarPx > 0f) measuredBarPx else defaultBarPx
    val settingsReservePx = with(density) { 48.dp.toPx() }
    val barTopPadPx = with(density) { 2.dp.toPx() }

    Box(modifier = Modifier.fillMaxWidth().testTag("galleryHeader")) {
        // 4-stop vertical scrim anchored at y=0 and sized to the live docked height so status bar
        // keeps full 0.96 opacity and the docked InkPill sits cleanly over high-contrast backing.
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawWithCache {
                    val dockedHeight = (size.height - titleTravelPx).coerceAtLeast(1f)
                    val scrim = Brush.verticalGradient(
                        0.00f to pageColor.copy(alpha = 0.96f),
                        0.68f to pageColor.copy(alpha = 0.88f),
                        0.90f to pageColor.copy(alpha = 0.45f),
                        1.00f to Color.Transparent,
                        startY = 0f,
                        endY = dockedHeight,
                    )
                    onDrawBehind {
                        val p = progressProvider().coerceIn(0f, 1f)
                        if (p > 0.001f) {
                            val h = (size.height - titleTravelPx * p).coerceAtLeast(0f)
                            drawRect(brush = scrim, size = Size(size.width, h), alpha = p)
                        }
                    }
                },
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 10.dp),
        ) {
            // Dissolving editorial title + subtitle block: graphicsLayer sits BEFORE padding so
            // the DECAL blur halo has room inside the 8..64 dp padding with zero edge clipping.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { if (it.height > 0) measuredTitlePx = it.height.toFloat() }
                    .testTag("galleryTitleBlock")
                    .then(if (isCollapsed) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        val p = progressProvider().coerceIn(0f, 1f)
                        val a = (1f - p * 1.6f).coerceIn(0f, 1f)
                        alpha = a
                        translationY = -p * titleTravelPx
                        val s = 1f - p * 0.18f
                        scaleX = s
                        scaleY = s
                        transformOrigin = TransformOrigin(if (isRtl) 1f else 0f, 0.5f)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !reducedMotion) {
                            renderEffect = if (a > 0.001f) {
                                FolioElementBlurCache.element(p * 14f)
                            } else {
                                null
                            }
                        }
                    }
                    .padding(start = 18.dp, end = 64.dp, bottom = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FolioSerifFontFamily),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.gallery_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (totalSolved > 0) {
                            Box(
                                modifier = Modifier.background(
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    shape = FolioShapes.xs,
                                ),
                            ) {
                                OdometerText(
                                    text = "★ $totalSolved",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Gliding sticky category dock reserving trailing room for settings when collapsed
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val p = progressProvider().coerceIn(0f, 1f)
                        translationY = -p * titleTravelPx
                    }
                    .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .onSizeChanged { if (it.height > 0) measuredBarPx = it.height.toFloat() }
                        .layout { measurable, constraints ->
                            val p = progressProvider().coerceIn(0f, 1f)
                            val reserve = (settingsReservePx * p).roundToInt()
                            val w = (constraints.maxWidth - reserve).coerceAtLeast(0)
                            val placeable = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                            layout(constraints.maxWidth, placeable.height) {
                                placeable.placeRelative(0, 0)
                            }
                        },
                ) {
                    categoryBar()
                }
            }
        }

        // Trailing settings button smoothly aligning vertically with the docked category bar
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 10.dp, end = 12.dp)
                .height(with(density) { titleTravelPx.toDp() })
                .graphicsLayer {
                    val p = progressProvider().coerceIn(0f, 1f)
                    val dockedCenterPx = barTopPadPx + barHeightPx * 0.5f
                    val dropPx = dockedCenterPx - titleTravelPx * 0.5f
                    translationY = p * dropPx
                },
            contentAlignment = Alignment.Center,
        ) {
            QuietGlyphButton(
                glyph = FolioGlyph.SETTINGS,
                accessibilityLabel = stringResource(R.string.cd_settings),
                onClick = onOpenSettings,
                transparentSurface = true,
            )
        }
    }
}
