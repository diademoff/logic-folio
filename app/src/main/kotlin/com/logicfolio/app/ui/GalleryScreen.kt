package com.logicfolio.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.logicfolio.app.R
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.storage.GameStats
import com.logicfolio.showcase.PuzzleCategory
import com.logicfolio.showcase.ShowcaseGame
import com.logicfolio.showcase.ShowcaseRegistry

@Composable
fun GalleryScreen(
    storage: FolioStorage,
    onOpenGame: (ShowcaseGame, Boolean) -> Unit,
    onOpenTutorial: (ShowcaseGame) -> Unit,
) {
    var selectedCategory by rememberSaveable { mutableStateOf<PuzzleCategory?>(null) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    val stats = remember(storage, storage.statsVersion) {
        ShowcaseRegistry.all.associate { it.backendName to storage.loadStats(it.backendName) }
    }
    val totalSolved = remember(stats) { stats.values.sumOf { it.solvedCount } }
    val todayIso = currentChallengeDate()
    val dailyIndex = remember(todayIso) {
        (todayIso.hashCode() and 0x7FFFFFFF) % ShowcaseRegistry.all.size
    }
    val dailyGame = ShowcaseRegistry.all[dailyIndex]
    val dailySolved = storage.isDailySolved(dailyGame.backendName, todayIso)

    val visibleGames = remember(selectedCategory) {
        if (selectedCategory == null) ShowcaseRegistry.all
        else ShowcaseRegistry.all.filter { it.category == selectedCategory }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(modifier = Modifier.fillMaxSize()) {
        StaticPaperBackdrop()
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.gallery_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (totalSolved > 0) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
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
                    QuietGlyphButton(
                        glyph = FolioGlyph.SETTINGS,
                        accessibilityLabel = stringResource(R.string.cd_settings),
                        onClick = { showSettings = true },
                    )
                }
            },
        ) { innerPadding ->
            BoxWithConstraints(Modifier.fillMaxSize().padding(innerPadding)) {
                val margin = 16.dp
                val gap = 12.dp
                // Scale the space for text while keeping the card's two 14 dp insets fixed.
                val minCardWidth = 28.dp + 136.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
                val columns = ((maxWidth - margin * 2 + gap) / (minCardWidth + gap)).toInt().coerceAtLeast(1)
                val rows = remember(visibleGames, columns) { visibleGames.chunked(columns) }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = navBottom + 24.dp),
                    verticalArrangement = Arrangement.spacedBy(gap),
                ) {
                    item {
                        DailyChallengeCard(
                            game = dailyGame,
                            solvedToday = dailySolved,
                            onPlay = { onOpenGame(dailyGame, true) },
                            stacked = columns == 1,
                            modifier = Modifier.padding(horizontal = margin),
                        )
                    }
                    item {
                        CategoryFilterRow(
                            selected = selectedCategory,
                            onSelect = { selectedCategory = it },
                        )
                    }
                    items(rows, key = { it.first().backendName }) { games ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem()
                                .padding(horizontal = margin)
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(gap),
                        ) {
                            for (game in games) {
                                GameShelfCard(
                                    game = game,
                                    stats = stats.getValue(game.backendName),
                                    onOpen = { onOpenGame(game, false) },
                                    onLearn = { onOpenTutorial(game) },
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                )
                            }
                            repeat(columns - games.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        SettingsBottomSheet(
            settings = storage.settings,
            onUpdate = storage::updateSettings,
            onDismiss = { showSettings = false },
        )
    }
}

@Composable
private fun DailyChallengeCard(
    game: ShowcaseGame,
    solvedToday: Boolean,
    onPlay: () -> Unit,
    stacked: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onPlay,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        val content = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)
        if (stacked) {
            Column(content, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DailySummary(game, solvedToday, Modifier.fillMaxWidth())
                DailyPlayLabel(Modifier.align(Alignment.End))
            }
        } else {
            Row(content, verticalAlignment = Alignment.CenterVertically) {
                DailySummary(game, solvedToday, Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                DailyPlayLabel()
            }
        }
    }
}

@Composable
private fun DailySummary(game: ShowcaseGame, solvedToday: Boolean, modifier: Modifier) {
    Row(modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        PuzzleEmblem(game.backendName, size = 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.daily_title) + " · " +
                    stringResource(TextKeyResolver.resolve(game.displayTitleKey)),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(if (solvedToday) R.string.daily_solved else R.string.daily_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = if (solvedToday) MaterialTheme.colorScheme.tertiary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DailyPlayLabel(modifier: Modifier = Modifier) {
    // The full card owns the click and focus action, including this label.
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(13.dp))
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.daily_play),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimary,
        )
    }
}

@Composable
private fun CategoryFilterRow(
    selected: PuzzleCategory?,
    onSelect: (PuzzleCategory?) -> Unit,
) {
    val cats = listOf(
        null to R.string.cat_all,
        PuzzleCategory.DEDUCTION to R.string.cat_deduction,
        PuzzleCategory.LOOPS_AND_LINKS to R.string.cat_loops,
        PuzzleCategory.NUMBERS to R.string.cat_numbers,
        PuzzleCategory.REGIONS to R.string.cat_regions,
        PuzzleCategory.SPATIAL to R.string.cat_spatial,
    )
    val scroll = rememberScrollState()
    val fadeBg = MaterialTheme.colorScheme.background

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawWithContent {
                drawContent()
                // Keep the fade inside a fully visible chip's 13 dp label inset.
                val fadeW = 12.dp.toPx()
                val isRtl = layoutDirection == LayoutDirection.Rtl
                val fadeLeft = if (isRtl) scroll.value < scroll.maxValue - 4 else scroll.value > 4
                val fadeRight = if (isRtl) scroll.value > 4 else scroll.value < scroll.maxValue - 4
                if (fadeLeft) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(fadeBg, Color.Transparent),
                            startX = 0f,
                            endX = fadeW,
                        ),
                        topLeft = Offset.Zero,
                        size = Size(fadeW, size.height),
                    )
                }
                if (fadeRight) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, fadeBg),
                            startX = size.width - fadeW,
                            endX = size.width,
                        ),
                        topLeft = Offset(size.width - fadeW, 0f),
                        size = Size(fadeW, size.height),
                    )
                }
            }
            .horizontalScroll(scroll)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for ((cat, labelRes) in cats) {
            val isSel = selected == cat
            Surface(
                selected = isSel,
                onClick = { onSelect(cat) },
                shape = RoundedCornerShape(12.dp),
                color = if (isSel) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(
                    1.dp,
                    if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
            ) {
                Text(
                    text = stringResource(labelRes),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    // Bound text layout even inside the unbounded horizontal scrolling row.
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp).width(IntrinsicSize.Max),
                )
            }
        }
    }
}

/** The tutorial badge sits above a single full-size play target. */
@Composable
private fun GameShelfCard(
    game: ShowcaseGame,
    stats: GameStats,
    onOpen: () -> Unit,
    onLearn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isNew = !stats.tutorialCompleted && stats.solvedCount == 0
    val title = stringResource(TextKeyResolver.resolve(game.displayTitleKey))
    val playLabel = stringResource(R.string.daily_play) + " · " + title
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Box {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .semantics { if (isNew) contentDescription = playLabel }
                    .clickable(role = Role.Button, onClick = onOpen)
                    .padding(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    PuzzleEmblem(game.backendName, size = 36.dp)
                    if (!isNew) LiveStatusBadge(stats = stats, onClick = null)
                }
                Spacer(Modifier.height(12.dp))
                GameCardText(game, title)
            }
            if (isNew) {
                val tutorialLabel = stringResource(R.string.cd_tutorial) + " · " + title
                LiveStatusBadge(
                    stats = stats,
                    onClick = onLearn,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 8.dp, end = 12.dp)
                        .semantics { contentDescription = tutorialLabel },
                )
            }
        }
    }
}

@Composable
private fun GameCardText(game: ShowcaseGame, title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(Modifier.height(3.dp))
    Text(
        text = stringResource(TextKeyResolver.resolve(game.taglineKey)),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun LiveStatusBadge(stats: GameStats, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val isNew = !stats.tutorialCompleted && stats.solvedCount == 0
    val chipBg = when {
        stats.solvedCount > 0 -> MaterialTheme.colorScheme.tertiaryContainer
        isNew -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val chipFg = when {
        stats.solvedCount > 0 -> MaterialTheme.colorScheme.onTertiaryContainer
        isNew -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val label = when {
        stats.bestSeconds != null -> TextKeyResolver.formatElapsed(stats.bestSeconds)
        stats.solvedCount > 0 -> "★ ${stats.solvedCount}"
        isNew -> stringResource(R.string.badge_new)
        else -> ""
    }

    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(horizontal = if (label.isEmpty()) 8.dp else 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (stats.tutorialCompleted && !isNew) {
                FolioIcon(FolioGlyph.CHECK, size = 13.dp, tint = chipFg)
                if (label.isNotEmpty()) Spacer(Modifier.width(4.dp))
            }
            if (label.isNotEmpty()) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = chipFg,
                )
            }
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = RoundedCornerShape(10.dp),
            color = chipBg,
            content = content,
        )
    } else {
        Surface(modifier = modifier, shape = RoundedCornerShape(10.dp), color = chipBg, content = content)
    }
}
