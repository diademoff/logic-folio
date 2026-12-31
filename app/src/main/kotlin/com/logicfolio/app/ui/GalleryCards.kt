package com.logicfolio.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import com.logicfolio.app.theme.FolioShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.logicfolio.app.R
import com.logicfolio.app.storage.GameStats
import com.logicfolio.app.theme.FolioCategoryAccents
import com.logicfolio.app.theme.LocalDarkFraction
import com.logicfolio.app.theme.LocalFolioFeedback
import com.logicfolio.showcase.ShowcaseGame

/** A single full-width action. The board fades into the page behind the title. */
@Composable
internal fun DailyChallengeCard(
    game: ShowcaseGame,
    solvedToday: Boolean,
    savedSgtp: String?,
    onPlay: () -> Unit,
    stacked: Boolean,
    modifier: Modifier = Modifier,
    sharedCoverModifier: Modifier = Modifier,
    coverParallaxModifier: Modifier = Modifier,
) {
    val page = MaterialTheme.colorScheme.background
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 176.dp)
            .clickable(role = Role.Button, onClick = onPlay),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.matchParentSize(), contentAlignment = Alignment.TopEnd) {
            val artwork = if (stacked) Modifier.fillMaxWidth().height(126.dp)
                else Modifier.fillMaxWidth(0.64f).fillMaxHeight()
            Box(
                modifier = artwork
                    .then(sharedCoverModifier)
                    .clipToBounds()
                    .drawWithCache {
                        val clear = page.copy(alpha = 0f)
                        val vertical = Brush.verticalGradient(
                            0f to page,
                            0.19f to clear,
                            0.54f to clear,
                            0.85f to page.copy(alpha = 0.72f),
                            1f to page,
                        )
                        val rtl = layoutDirection == LayoutDirection.Rtl
                        val horizontal = if (stacked) Brush.horizontalGradient(
                            0f to page, 0.16f to clear, 0.84f to clear, 1f to page,
                        ) else Brush.horizontalGradient(
                            0f to page,
                            0.16f to page.copy(alpha = 0.96f),
                            0.40f to page.copy(alpha = 0.42f),
                            0.67f to clear,
                            0.81f to clear,
                            1f to page,
                            startX = if (rtl) size.width else 0f,
                            endX = if (rtl) 0f else size.width,
                        )
                        onDrawWithContent {
                            drawContent()
                            drawRect(horizontal)
                            drawRect(vertical)
                        }
                    },
            ) {
                PuzzleCoverPreview(
                    showcase = game,
                    savedSgtp = savedSgtp,
                    demoActive = false,
                    onDemoFinished = {},
                    modifier = coverParallaxModifier,
                    zoom = 1.12f,
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth(if (stacked) 1f else 0.49f)
                .padding(start = 20.dp, end = 8.dp, top = if (stacked) 114.dp else 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.daily_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(TextKeyResolver.resolve(game.displayTitleKey)),
                style = MaterialTheme.typography.headlineMedium.copy(letterSpacing = (-0.03f).em),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (solvedToday) {
                Text(
                    text = stringResource(R.string.daily_solved),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            Spacer(Modifier.height(6.dp))
            DailyPlayPill()
        }
    }
}

@Composable
private fun DailyPlayPill() {
    Box(
        modifier = Modifier
            .background(MaterialTheme.colorScheme.onSurface, CircleShape)
            .heightIn(min = 48.dp)
            .padding(horizontal = 24.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.daily_play),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.surface,
        )
    }
}


/** A single hit target for the artwork and caption. Hold for a silent rule demo. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GameShelfCard(
    game: ShowcaseGame,
    stats: GameStats,
    savedSgtp: String?,
    onOpen: () -> Unit,
    onLearn: () -> Unit,
    modifier: Modifier = Modifier,
    sharedCoverModifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val feedback = LocalFolioFeedback.current
    val probe = LocalRecomposeProbe.current
    SideEffect { probe?.invoke("card:${game.backendName}") }
    val darkFraction = LocalDarkFraction.current
    val accent = FolioCategoryAccents.of(game.category)
    val title = stringResource(TextKeyResolver.resolve(game.displayTitleKey))
    val playLabel = stringResource(R.string.daily_play) + " · " + title
    val tutorialLabel = stringResource(R.string.cd_tutorial) + " · " + title
    val best = stats.bestSeconds?.let(TextKeyResolver::formatElapsed)
    val record = when {
        stats.solvedCount == 0 -> null
        best != null -> stringResource(R.string.badge_best_time, best)
        else -> stringResource(R.string.badge_solved_count, stats.solvedCount)
    }
    val saved = !savedSgtp.isNullOrBlank()
    val progress = if (saved) {
        val label = stringResource(R.string.badge_saved_game)
        if (record == null) label else "$label, $record"
    } else record
    var demoActive by remember(game.backendName) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = playLabel
                if (progress != null) stateDescription = progress
                customActions = listOf(CustomAccessibilityAction(tutorialLabel) {
                    onLearn()
                    true
                })
            }
            .combinedClickable(
                role = Role.Button,
                onClick = onOpen,
                onLongClick = {
                    feedback.keyDown(view)
                    demoActive = !demoActive
                },
            ),
    ) {
        Box(
            modifier = sharedCoverModifier
                .fillMaxWidth()
                .aspectRatio(1.12f)
                .clip(FolioShapes.lg)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            PuzzleCoverPreview(
                showcase = game,
                savedSgtp = savedSgtp,
                demoActive = demoActive,
                onDemoFinished = { demoActive = false },
            )
            if (stats.solvedCount > 0 && !demoActive) {
                val seal = best ?: "★${stats.solvedCount}"
                HankoSealStamp(
                    category = game.category,
                    primaryText = if (seal.length <= 4 && LocalDensity.current.fontScale <= 1f) seal else "✓",
                    compact = true,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 9.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (saved) {
                Box(Modifier.size(7.dp).drawBehind { drawCircle(accent.accent(darkFraction.value)) })
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
