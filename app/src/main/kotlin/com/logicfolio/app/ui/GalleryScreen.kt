package com.logicfolio.app.ui

import androidx.compose.animation.Animatable
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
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
import com.logicfolio.app.theme.LocalIsDark
import com.logicfolio.app.theme.LocalReducedMotion
import com.logicfolio.showcase.PuzzleCategory
import com.logicfolio.showcase.ShowcaseGame
import com.logicfolio.showcase.ShowcaseRegistry
import kotlinx.coroutines.delay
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
    val showSettings = rememberSaveable { mutableStateOf(false) }
    var appearingIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var filterGeneration by remember { mutableIntStateOf(0) }

    // Limit staggered entry to the filter change. Later lazy mounts must be visible immediately.
    LaunchedEffect(filterGeneration) {
        if (appearingIds.isNotEmpty()) {
            delay(600)
            appearingIds = emptySet()
        }
    }

    val stats = remember(storage, storage.statsVersion) {
        ShowcaseRegistry.all.associate { it.backendName to storage.loadStats(it.backendName) }
    }
    val savedGames = remember(storage, storage.statsVersion) {
        ShowcaseRegistry.all.associate { it.backendName to storage.loadGameSave(it.backendName) }
    }
    val todayIso = currentChallengeDate()
    val dailyIndex = remember(todayIso) {
        (todayIso.hashCode() and 0x7FFFFFFF) % ShowcaseRegistry.all.size
    }
    val dailyGame = ShowcaseRegistry.all[dailyIndex]
    val dailySolved = remember(storage, storage.statsVersion, todayIso) {
        storage.isDailySolved(dailyGame.backendName, todayIso)
    }
    val dailySaved = remember(storage, storage.statsVersion, todayIso) {
        storage.loadGameSession(dailyGame.backendName, todayIso)?.sgtpText
    }

    // Keep the hero's recording alive even when it scrolls out of the lazy grid.
    val dailyCover = rememberPreparedCover(dailyGame, dailySaved)
    val visibleGames = remember(selectedCategory) {
        if (selectedCategory == null) ShowcaseRegistry.all
        else ShowcaseRegistry.all.filter { it.category == selectedCategory }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val density = LocalDensity.current
    val reducedMotion = LocalReducedMotion.current
    val dark = LocalIsDark.current
    val targetAura = selectedCategory?.let { FolioCategoryAccents.accent(it, if (dark) 1f else 0f) }
        ?: MaterialTheme.colorScheme.primary
    val categoryAura = remember { Animatable(targetAura) }
    LaunchedEffect(targetAura, reducedMotion) {
        if (categoryAura.value == targetAura) return@LaunchedEffect
        if (reducedMotion) categoryAura.animateTo(targetAura, snap())
        else categoryAura.animateTo(targetAura, tween(durationMillis = 420, easing = FastOutSlowInEasing))
    }

    fun selectCategory(next: PuzzleCategory?) {
        if (next == selectedCategory) return
        val oldIds = visibleGames.mapTo(HashSet()) { it.backendName }
        val nextGames = if (next == null) ShowcaseRegistry.all else ShowcaseRegistry.all.filter { it.category == next }
        appearingIds = if (reducedMotion) emptySet() else nextGames.take(8).mapNotNullTo(HashSet()) { g ->
            g.backendName.takeIf { it !in oldIds }
        }
        filterGeneration++
        scope.launch {
            if (gridState.firstVisibleItemIndex > 6) gridState.scrollToItem(0)
        }
        selectedCategory = next
    }

    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    // SubcomposeLayout measures the header + sticky category dock first so frame 1 places the Daily
    // card with exact >= 8 dp clearance at any status bar height or fontScale (zero layout jump).
    SubcomposeLayout(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val headerPlaceables = subcompose("header") {
            GalleryCollapsibleHeader(
                gridState = gridState,
                isRtl = isRtl,
                onOpenSettings = { showSettings.value = true },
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
            CompositionLocalProvider(LocalDailyCover provides dailyCover) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val margin = 16.dp
                    val gap = 12.dp
                    val minWidth = if (maxWidth < 500.dp) 148.dp else 168.dp
                    val minCardWidth = minWidth * density.fontScale.coerceAtLeast(1f)
                    val columns = ((maxWidth - margin * 2 + gap) / (minCardWidth + gap)).toInt().coerceAtLeast(1)

                    GalleryVerticalGrid(
                        gridState = gridState,
                        topPadding = headerHeightDp + 12.dp,
                        bottomPadding = navBottom + 24.dp,
                        margin = margin,
                        gap = gap,
                        columns = columns,
                        games = visibleGames,
                        appearingIds = appearingIds,
                        filterGeneration = filterGeneration,
                        filtering = categoryAura.isRunning,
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
            }
        }.map { it.measure(constraints) }

        layout(constraints.maxWidth, constraints.maxHeight) {
            bodyPlaceables.forEach { it.placeRelative(0, 0) }
            headerPlaceables.forEach { it.placeRelative(0, 0) }
        }
    }

    GallerySettings(showSettings, storage, dailyGame, dailySaved, dailyCover)
}

// Reading visibility here keeps the gallery and its grid out of the sheet's first frame.
@Composable
private fun GallerySettings(
    showSettings: MutableState<Boolean>,
    storage: FolioStorage,
    dailyGame: ShowcaseGame,
    dailySaved: String?,
    dailyCover: PreparedCover,
) {
    if (showSettings.value) {
        CompositionLocalProvider(LocalDailyCover provides dailyCover) {
            SettingsBottomSheet(
                settings = storage.settings,
                previewGame = dailyGame,
                previewSavedSgtp = dailySaved,
                onUpdate = storage::updateSettings,
                onDismiss = { showSettings.value = false },
            )
        }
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
    filtering: Boolean,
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
    // Keep the full-span hero edge to edge. Distribute the two page margins over the
    // gallery slots so all covers remain equally wide, including in RTL.
    val gutter = if (columns > 5) margin else gap
    val step = (margin * 2 - gutter) / columns
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        modifier = Modifier
            .fillMaxSize()
            .preferredFrameRate(
                if (gridState.isScrollInProgress || filtering) FrameRateCategory.High else FrameRateCategory.Normal,
            ),
        contentPadding = PaddingValues(top = topPadding, bottom = bottomPadding),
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
                    translationY = (gridState.firstVisibleItemScrollOffset * 0.18f).coerceAtMost(12.dp.toPx())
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
            val column = idx % columns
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
                    .scrollDepth(state = gridState, key = game.backendName, reducedMotion = reducedMotion)
                    .padding(start = margin - step * column, end = margin - step * (columns - column - 1)),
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
        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        pillTestTag = "inkPill",
        chipTagPrefix = "catChip_",
    )
}
