package com.logicfolio.app.ui

import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.logicfolio.app.R
import com.logicfolio.app.theme.FolioMotion
import com.logicfolio.app.theme.LocalReducedMotion
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull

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

/** Two scroll thresholds prevent the dock from flickering during a change of direction. */
@Composable
private fun rememberGridCollapseProgress(gridState: LazyGridState): Pair<Animatable<Float, *>, Boolean> {
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val enterPx = with(density) { 24.dp.toPx() }
    val exitPx = with(density) { 6.dp.toPx() }
    var collapsed by remember(gridState) {
        mutableStateOf(Snapshot.withoutReadObservation {
            gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > enterPx
        })
    }
    val progress = remember(gridState) { Animatable(if (collapsed) 1f else 0f) }
    LaunchedEffect(gridState, enterPx, exitPx, reducedMotion) {
        snapshotFlow {
            when {
                gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > enterPx -> true
                gridState.firstVisibleItemScrollOffset < exitPx -> false
                else -> null
            }
        }.filterNotNull().collectLatest { next ->
            collapsed = next
            val target = if (next) 1f else 0f
            if (progress.value == target) return@collectLatest
            if (reducedMotion) progress.animateTo(target, snap())
            else progress.animateTo(target, FolioMotion.headerDissolve)
        }
    }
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
        val h = minOf(item.size.height.toFloat(), 76.dp.toPx()).coerceAtLeast(1f)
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
        preferredFrameRate(if (progress.isRunning) FrameRateCategory.High else FrameRateCategory.Normal)
            .graphicsLayer {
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

/** The gear stays reachable while the category strip glides up beside it. */
@Composable
internal fun GalleryCollapsibleHeader(
    gridState: LazyGridState,
    isRtl: Boolean,
    onOpenSettings: () -> Unit,
    categoryBar: @Composable () -> Unit,
) {
    val allowBlur = !LocalReducedMotion.current && resolveGlassTier(
        isHardwareAccelerated = LocalView.current.isHardwareAccelerated,
        override = LocalGlassTierOverride.current,
    ) != GlassTier.T_C
    val (collapse, collapsed) = rememberGridCollapseProgress(gridState)
    val page = MaterialTheme.colorScheme.background
    val density = LocalDensity.current
    var travelPx by remember(density) { mutableFloatStateOf(with(density) { 120.dp.toPx() }) }
    var barPx by remember(density) { mutableFloatStateOf(with(density) { 48.dp.toPx() }) }
    val titleSize = if (density.fontScale > 1.5f) 32.sp else 40.sp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("galleryHeader")
            .preferredFrameRate(if (collapse.isRunning) FrameRateCategory.High else FrameRateCategory.Normal),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawWithCache {
                    val dockedHeight = (size.height - travelPx).coerceAtLeast(1f)
                    val scrim = Brush.verticalGradient(
                        0f to page,
                        0.87f to page,
                        1f to page.copy(alpha = 0f),
                        endY = dockedHeight,
                    )
                    onDrawBehind {
                        val p = collapse.value.coerceIn(0f, 1f)
                        if (p > 0f) drawRect(scrim, size = Size(size.width, dockedHeight), alpha = p)
                    }
                },
        )
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { travelPx = it.height.toFloat() }
                    .testTag("galleryTitleBlock")
                    .then(if (collapsed) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        val p = collapse.value.coerceIn(0f, 1f)
                        alpha = (1f - p * 1.8f).coerceIn(0f, 1f)
                        translationY = -p * 20.dp.toPx()
                        scaleX = 1f - p * 0.12f
                        scaleY = scaleX
                        transformOrigin = TransformOrigin(if (isRtl) 1f else 0f, 0.7f)
                        renderEffect = if (allowBlur && alpha > 0f) FolioElementBlurCache.element(p * 14f) else null
                    }
                    .padding(start = 18.dp, end = 16.dp, top = 60.dp, bottom = 16.dp),
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = titleSize,
                        lineHeight = titleSize * 1.18f,
                        letterSpacing = (-0.04f).em,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { translationY = -collapse.value * travelPx }
                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                    .onSizeChanged { barPx = it.height.toFloat() }
                    .layout { measurable, constraints ->
                        val reserve = (58.dp.toPx() * collapse.value.coerceIn(0f, 1f)).roundToInt()
                        val w = (constraints.maxWidth - reserve).coerceAtLeast(0)
                        val placeable = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                        layout(constraints.maxWidth, placeable.height) {
                            placeable.placeRelative(reserve, 0)
                        }
                    },
            ) {
                categoryBar()
            }
        }
        QuietGlyphButton(
            glyph = FolioGlyph.SETTINGS,
            accessibilityLabel = stringResource(R.string.cd_settings),
            onClick = onOpenSettings,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 16.dp, top = 10.dp)
                .graphicsLayer { translationY = collapse.value * (barPx - 48.dp.toPx()) * 0.5f },
        )
    }
}
