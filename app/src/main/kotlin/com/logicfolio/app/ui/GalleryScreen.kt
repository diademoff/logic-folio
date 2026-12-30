package com.logicfolio.app.ui

import androidx.compose.animation.Animatable
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.logicfolio.app.R
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.storage.GameStats
import com.logicfolio.app.theme.FolioCategoryAccents
import com.logicfolio.app.theme.FolioMotion
import com.logicfolio.app.theme.LocalDarkFraction
import com.logicfolio.app.theme.LocalReducedMotion
import com.logicfolio.showcase.PuzzleCategory
import com.logicfolio.showcase.ShowcaseGame
import com.logicfolio.showcase.ShowcaseRegistry
import kotlinx.coroutines.launch

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun GalleryScreen(
    storage: FolioStorage,
    onOpenGame: (ShowcaseGame, Boolean) -> Unit,
    onOpenTutorial: (ShowcaseGame) -> Unit,
    gridState: LazyGridState = rememberLazyGridState(),
) {
    val probe = LocalRecomposeProbe.current
    SideEffect { probe?.invoke("gallery") }

    val sharedTransitionScope = LocalSharedTransitionScope.current
    val animatedVisibilityScope = LocalAnimatedVisibilityScope.current
    val scope = rememberCoroutineScope()

    var selectedCategory by rememberSaveable { mutableStateOf<PuzzleCategory?>(null) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var appearingIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var filterGeneration by remember { mutableIntStateOf(0) }

    val stats = remember(storage, storage.statsVersion) {
        ShowcaseRegistry.all.associate { it.backendName to storage.loadStats(it.backendName) }
    }
    val savedGames = remember(storage, storage.statsVersion) {
        ShowcaseRegistry.all.associate { it.backendName to storage.loadGameSave(it.backendName) }
    }
    val totalSolved = remember(stats) { stats.values.sumOf { it.solvedCount } }
    val todayIso = currentChallengeDate()
    val dailyIndex = remember(todayIso) {
        (todayIso.hashCode() and 0x7FFFFFFF) % ShowcaseRegistry.all.size
    }
    val dailyGame = ShowcaseRegistry.all[dailyIndex]
    val dailySolved = storage.isDailySolved(dailyGame.backendName, todayIso)
    val dailySaved = remember(storage, storage.statsVersion, todayIso) {
        storage.loadGameSession(dailyGame.backendName, todayIso)?.sgtpText
    }

    val visibleGames = remember(selectedCategory) {
        if (selectedCategory == null) ShowcaseRegistry.all
        else ShowcaseRegistry.all.filter { it.category == selectedCategory }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val density = LocalDensity.current
    val view = LocalView.current
    val reducedMotion = LocalReducedMotion.current
    val darkFractionState = LocalDarkFraction.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val targetAura = selectedCategory?.let { FolioCategoryAccents.accent(it, darkFractionState.value) } ?: primaryColor
    val categoryAura = remember { Animatable(targetAura) }
    var previousCategory by remember { mutableStateOf<PuzzleCategory?>(null) }
    val auraBlend = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(targetAura, reducedMotion) {
        if (reducedMotion) {
            categoryAura.animateTo(targetAura, snap())
        } else {
            categoryAura.animateTo(targetAura, tween(durationMillis = 420, easing = FastOutSlowInEasing))
        }
    }
    LaunchedEffect(selectedCategory, reducedMotion) {
        if (reducedMotion) {
            auraBlend.animateTo(1f, snap())
        } else {
            auraBlend.animateTo(0f, snap())
            auraBlend.animateTo(1f, tween(durationMillis = 420, easing = FastOutSlowInEasing))
        }
    }

    fun selectCategory(next: PuzzleCategory?) {
        if (next == selectedCategory) return
        val oldIds = visibleGames.mapTo(HashSet()) { it.backendName }
        val nextGames = if (next == null) ShowcaseRegistry.all else ShowcaseRegistry.all.filter { it.category == next }
        previousCategory = selectedCategory
        appearingIds = nextGames.mapNotNullTo(HashSet()) { g -> g.backendName.takeIf { it !in oldIds } }
        filterGeneration++
        scope.launch {
            if (gridState.firstVisibleItemIndex > 6) gridState.scrollToItem(0)
        }
        selectedCategory = next
    }

    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    // SubcomposeLayout measures the header + sticky category dock first so frame 1 places the Daily
    // card with exact >= 8 dp clearance at any status bar height or fontScale (zero layout jump).
    SubcomposeLayout(modifier = Modifier.fillMaxSize()) { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val headerPlaceables = subcompose("header") {
            GalleryCollapsibleHeader(
                totalSolved = totalSolved,
                gridState = gridState,
                isRtl = isRtl,
                onOpenSettings = { showSettings = true },
                categoryBar = {
                    CategoryFilterRow(
                        selected = selectedCategory,
                        pillColor = { categoryAura.value },
                        onSelect = ::selectCategory,
                    )
                },
            )
        }.map { it.measure(loose.copy(minWidth = constraints.maxWidth, maxWidth = constraints.maxWidth)) }

        val expandedHeaderPx = headerPlaceables.maxOfOrNull { it.height } ?: 0
        val headerHeightDp = expandedHeaderPx.toDp()
        val bodyPlaceables = subcompose("body") {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                StaticPaperBackdrop()
                // Pre-cached ambient category brushes blended strictly in onDrawBehind (0 draw allocs).
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val center = Offset(size.width * 0.85f, 0f)
                            val radius = size.width * 1.15f
                            fun radial(col: Color) = Brush.radialGradient(
                                colors = listOf(col.copy(alpha = 0.14f), Color.Transparent),
                                center = center,
                                radius = radius,
                            )
                            val lightBrushes = mapOf<PuzzleCategory?, Brush>(
                                null to radial(com.logicfolio.app.theme.PaperLightScheme.primary),
                                PuzzleCategory.DEDUCTION to radial(FolioCategoryAccents.of(PuzzleCategory.DEDUCTION).lightAura),
                                PuzzleCategory.LOOPS_AND_LINKS to radial(FolioCategoryAccents.of(PuzzleCategory.LOOPS_AND_LINKS).lightAura),
                                PuzzleCategory.NUMBERS to radial(FolioCategoryAccents.of(PuzzleCategory.NUMBERS).lightAura),
                                PuzzleCategory.REGIONS to radial(FolioCategoryAccents.of(PuzzleCategory.REGIONS).lightAura),
                                PuzzleCategory.SPATIAL to radial(FolioCategoryAccents.of(PuzzleCategory.SPATIAL).lightAura),
                            )
                            val darkBrushes = mapOf<PuzzleCategory?, Brush>(
                                null to radial(com.logicfolio.app.theme.SlateDarkScheme.primary),
                                PuzzleCategory.DEDUCTION to radial(FolioCategoryAccents.of(PuzzleCategory.DEDUCTION).darkAura),
                                PuzzleCategory.LOOPS_AND_LINKS to radial(FolioCategoryAccents.of(PuzzleCategory.LOOPS_AND_LINKS).darkAura),
                                PuzzleCategory.NUMBERS to radial(FolioCategoryAccents.of(PuzzleCategory.NUMBERS).darkAura),
                                PuzzleCategory.REGIONS to radial(FolioCategoryAccents.of(PuzzleCategory.REGIONS).darkAura),
                                PuzzleCategory.SPATIAL to radial(FolioCategoryAccents.of(PuzzleCategory.SPATIAL).darkAura),
                            )
                            onDrawBehind {
                                val table = if (darkFractionState.value > 0.5f) darkBrushes else lightBrushes
                                val t = auraBlend.value.coerceIn(0f, 1f)
                                if (t < 0.99f) {
                                    table[previousCategory]?.let { drawRect(brush = it, alpha = 1f - t) }
                                }
                                table[selectedCategory]?.let { drawRect(brush = it, alpha = t) }
                            }
                        },
                )
                val margin = 16.dp
                val gap = 12.dp
                val minCardWidth = 28.dp + 136.dp * density.fontScale.coerceAtLeast(1f)
                val columns = ((maxWidth - margin * 2 + gap) / (minCardWidth + gap)).toInt().coerceAtLeast(1)

                GalleryVerticalGrid(
                    gridState = gridState,
                    topPadding = headerHeightDp + 8.dp,
                    bottomPadding = navBottom + 24.dp,
                    margin = margin,
                    gap = gap,
                    columns = columns,
                    games = visibleGames,
                    appearingIds = appearingIds,
                    filterGeneration = filterGeneration,
                    stats = stats,
                    savedGames = savedGames,
                    dailyGame = dailyGame,
                    dailySolved = dailySolved,
                    dailySaved = dailySaved,
                    reducedMotion = reducedMotion,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    onOpenGame = onOpenGame,
                    onOpenTutorial = onOpenTutorial,
                )
            }
        }.map { it.measure(constraints) }

        layout(constraints.maxWidth, constraints.maxHeight) {
            bodyPlaceables.forEach { it.placeRelative(0, 0) }
            headerPlaceables.forEach { it.placeRelative(0, 0) }
        }
    }

    if (showSettings) {
        SettingsBottomSheet(
            settings = storage.settings,
            previewGame = dailyGame,
            onUpdate = storage::updateSettings,
            onDismiss = { showSettings = false },
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun GalleryVerticalGrid(
    gridState: LazyGridState,
    topPadding: Dp,
    bottomPadding: Dp,
    margin: Dp,
    gap: Dp,
    columns: Int,
    games: List<ShowcaseGame>,
    appearingIds: Set<String>,
    filterGeneration: Int,
    stats: Map<String, GameStats>,
    savedGames: Map<String, String?>,
    dailyGame: ShowcaseGame,
    dailySolved: Boolean,
    dailySaved: String?,
    reducedMotion: Boolean,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    onOpenGame: (ShowcaseGame, Boolean) -> Unit,
    onOpenTutorial: (ShowcaseGame) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        modifier = Modifier
            .fillMaxSize()
            .preferredFrameRate(
                if (gridState.isScrollInProgress) FrameRateCategory.High else FrameRateCategory.Normal,
            ),
        contentPadding = PaddingValues(start = margin, end = margin, top = topPadding, bottom = bottomPadding),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        item(key = "daily", span = { GridItemSpan(maxLineSpan) }, contentType = "daily") {
            val dailyShared = if (sharedTransitionScope != null && animatedVisibilityScope != null && !reducedMotion) {
                with(sharedTransitionScope) {
                    Modifier.sharedBounds(
                        sharedContentState = rememberSharedContentState(key = "board_daily_${dailyGame.backendName}"),
                        animatedVisibilityScope = animatedVisibilityScope,
                        enter = androidx.compose.animation.fadeIn(spring(dampingRatio = 1.0f, stiffness = 750f)),
                        exit = androidx.compose.animation.fadeOut(spring(dampingRatio = 1.0f, stiffness = 750f)),
                        boundsTransform = { _, _ ->
                            spring(dampingRatio = 0.95f, stiffness = 950f, visibilityThreshold = Rect(1.5f, 1.5f, 1.5f, 1.5f))
                        },
                    )
                }
            } else Modifier
            val parallaxMod = if (reducedMotion) Modifier else Modifier.graphicsLayer {
                if (gridState.firstVisibleItemIndex == 0) {
                    translationY = (gridState.firstVisibleItemScrollOffset * 0.35f).coerceAtMost(44.dp.toPx())
                }
            }
            DailyChallengeCard(
                game = dailyGame,
                solvedToday = dailySolved,
                savedSgtp = dailySaved,
                onPlay = { onOpenGame(dailyGame, true) },
                stacked = columns == 1,
                sharedCoverModifier = dailyShared,
                coverParallaxModifier = parallaxMod,
            )
        }
        itemsIndexed(
            items = games,
            key = { _, g -> g.backendName },
            contentType = { _, _ -> "game" },
        ) { idx, game ->
            val coverShared = if (sharedTransitionScope != null && animatedVisibilityScope != null && !reducedMotion) {
                with(sharedTransitionScope) {
                    Modifier.sharedBounds(
                        sharedContentState = rememberSharedContentState(key = "board_${game.backendName}"),
                        animatedVisibilityScope = animatedVisibilityScope,
                        enter = androidx.compose.animation.fadeIn(spring(dampingRatio = 1.0f, stiffness = 750f)),
                        exit = androidx.compose.animation.fadeOut(spring(dampingRatio = 1.0f, stiffness = 750f)),
                        boundsTransform = { _, _ ->
                            spring(dampingRatio = 0.95f, stiffness = 950f, visibilityThreshold = Rect(1.5f, 1.5f, 1.5f, 1.5f))
                        },
                    )
                }
            } else Modifier
            val appearing = game.backendName in appearingIds
            GameShelfCard(
                game = game,
                stats = stats.getValue(game.backendName),
                savedSgtp = savedGames[game.backendName],
                onOpen = { onOpenGame(game, false) },
                onLearn = { onOpenTutorial(game) },
                modifier = Modifier
                    .animateItem(
                        fadeInSpec = null,
                        placementSpec = if (reducedMotion) snap() else FolioMotion.placement,
                        fadeOutSpec = if (reducedMotion) snap() else tween(110),
                    )
                    .cascadeIn(appearing = appearing, order = idx, generation = filterGeneration, reducedMotion = reducedMotion)
                    .scrollDepth(state = gridState, key = game.backendName, reducedMotion = reducedMotion),
                sharedCoverModifier = coverShared,
            )
        }
    }
}

@Composable
private fun CategoryFilterRow(
    selected: PuzzleCategory?,
    pillColor: () -> Color,
    onSelect: (PuzzleCategory?) -> Unit,
) {
    val cats = remember {
        listOf(
            null to R.string.cat_all,
            PuzzleCategory.DEDUCTION to R.string.cat_deduction,
            PuzzleCategory.LOOPS_AND_LINKS to R.string.cat_loops,
            PuzzleCategory.NUMBERS to R.string.cat_numbers,
            PuzzleCategory.REGIONS to R.string.cat_regions,
            PuzzleCategory.SPATIAL to R.string.cat_spatial,
        )
    }
    val labels = cats.map { (_, res) -> stringResource(res) }
    val selectedIdx = cats.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    InkPillRow(
        labels = labels,
        selectedIndex = selectedIdx,
        onSelect = { idx -> onSelect(cats[idx].first) },
        pillColor = pillColor,
        scrollable = true,
        pillTestTag = "inkPill",
        chipTagPrefix = "catChip_",
    )
}
