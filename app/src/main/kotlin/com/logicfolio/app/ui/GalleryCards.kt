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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.logicfolio.app.R
import com.logicfolio.app.storage.GameStats
import com.logicfolio.app.theme.FolioCategoryAccents
import com.logicfolio.app.theme.FolioMotion
import com.logicfolio.app.theme.FolioSerifFontFamily
import com.logicfolio.app.theme.FolioShapes
import com.logicfolio.app.theme.LocalDarkFraction
import com.logicfolio.app.theme.LocalFolioFeedback
import com.logicfolio.app.theme.LocalReducedMotion
import com.logicfolio.showcase.ShowcaseGame

/** Editorial hero centerpiece for today's Daily Challenge with a live vector board cover. */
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
    val darkFractionState = LocalDarkFraction.current
    val accentSpec = remember(game.category) { FolioCategoryAccents.of(game.category) }

    Surface(
        shape = FolioShapes.xl,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onPlay),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawWithCache {
                    val center = Offset(size.width * 0.82f, size.height * 0.35f)
                    val radius = size.width * 0.72f
                    val lightWash = Brush.radialGradient(
                        colors = listOf(accentSpec.lightAura.copy(alpha = 0.16f), Color.Transparent),
                        center = center,
                        radius = radius,
                    )
                    val darkWash = Brush.radialGradient(
                        colors = listOf(accentSpec.darkAura.copy(alpha = 0.24f), Color.Transparent),
                        center = center,
                        radius = radius,
                    )
                    onDrawBehind {
                        drawRect(if (darkFractionState.value > 0.5f) darkWash else lightWash)
                    }
                },
        ) {
            val contentMod = Modifier.fillMaxWidth().padding(16.dp)
            if (stacked) {
                Column(contentMod, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = sharedCoverModifier
                            .fillMaxWidth()
                            .height(148.dp)
                            .clip(FolioShapes.lg)
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                    ) {
                        Box(modifier = Modifier.fillMaxSize().then(coverParallaxModifier)) {
                            PuzzleCoverPreview(game, savedSgtp, demoActive = false, onDemoFinished = {})
                        }
                        if (solvedToday) {
                            HankoSealStamp(
                                category = game.category,
                                primaryText = "✓",
                                compact = true,
                                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                            )
                        }
                    }
                    DailyEditorialText(game, solvedToday, Modifier.fillMaxWidth())
                    DailyPlayPill(game, Modifier.align(Alignment.End))
                }
            } else {
                Row(
                    contentMod,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        DailyEditorialText(game, solvedToday, Modifier.fillMaxWidth())
                        DailyPlayPill(game)
                    }
                    Box(
                        modifier = sharedCoverModifier
                            .size(116.dp)
                            .clip(FolioShapes.lg)
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                    ) {
                        Box(modifier = Modifier.fillMaxSize().then(coverParallaxModifier)) {
                            PuzzleCoverPreview(game, savedSgtp, demoActive = false, onDemoFinished = {})
                        }
                        if (solvedToday) {
                            HankoSealStamp(
                                category = game.category,
                                primaryText = "✓",
                                compact = true,
                                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyEditorialText(game: ShowcaseGame, solvedToday: Boolean, modifier: Modifier) {
    val accent = FolioCategoryAccents.accent(game.category, LocalDarkFraction.current.value)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = stringResource(R.string.daily_title),
            style = MaterialTheme.typography.labelMedium,
            color = accent,
        )
        Text(
            text = stringResource(TextKeyResolver.resolve(game.displayTitleKey)),
            style = MaterialTheme.typography.titleLarge.copy(fontFamily = FolioSerifFontFamily),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(if (solvedToday) R.string.daily_solved else R.string.daily_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = if (solvedToday) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DailyPlayPill(game: ShowcaseGame, modifier: Modifier = Modifier) {
    val accent = FolioCategoryAccents.accent(game.category, LocalDarkFraction.current.value)
    Box(
        modifier = modifier
            .background(accent, FolioShapes.sm)
            .heightIn(min = 48.dp)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.daily_play),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimary,
        )
    }
}

/**
 * Art-cover puzzle card: 65-70% real vector miniature board (live user progress if saved,
 * deterministic board otherwise), zero 1 dp borders, zero "New" badge noise, Hanko victory
 * seal on solved games, and a 3-second silent rule demo on long press.
 */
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
    val darkFractionState = LocalDarkFraction.current
    val accentSpec = remember(game.category) { FolioCategoryAccents.of(game.category) }
    val title = stringResource(TextKeyResolver.resolve(game.displayTitleKey))
    val playLabel = stringResource(R.string.daily_play) + " · " + title
    val hasActiveSave = !savedSgtp.isNullOrBlank()
    var demoActive by remember(game.backendName) { mutableStateOf(false) }

    Surface(
        shape = FolioShapes.lg,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = modifier,
    ) {
        Box {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .semantics { contentDescription = playLabel }
                    .combinedClickable(
                        role = Role.Button,
                        onClick = onOpen,
                        onLongClick = {
                            feedback.keyDown(view)
                            demoActive = !demoActive
                        },
                    )
                    .padding(10.dp),
            ) {
                // Live vector board cover occupying ~68% of the card
                Box(
                    modifier = sharedCoverModifier
                        .fillMaxWidth()
                        .aspectRatio(1.12f)
                        .clip(FolioShapes.md)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    PuzzleCoverPreview(
                        showcase = game,
                        savedSgtp = savedSgtp,
                        demoActive = demoActive,
                        onDemoFinished = { demoActive = false },
                    )
                    if (stats.solvedCount > 0 && !demoActive) {
                        val sealLabel = stats.bestSeconds?.let(TextKeyResolver::formatElapsed) ?: "★${stats.solvedCount}"
                        HankoSealStamp(
                            category = game.category,
                            primaryText = sealLabel,
                            compact = true,
                            modifier = Modifier.align(Alignment.TopEnd).padding(5.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = if (!stats.tutorialCompleted) 34.dp else 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (hasActiveSave) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .drawBehind { drawCircle(accentSpec.accent(darkFractionState.value)) },
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (!stats.tutorialCompleted) {
                val tutorialLabel = stringResource(R.string.cd_tutorial) + " · " + title
                Surface(
                    shape = FolioShapes.xs,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 10.dp, bottom = 9.dp)
                        .clickable(role = Role.Button, onClick = onLearn)
                        .semantics { contentDescription = tutorialLabel },
                ) {
                    Box(modifier = Modifier.padding(5.dp), contentAlignment = Alignment.Center) {
                        FolioIcon(
                            glyph = FolioGlyph.TUTORIAL,
                            size = 14.dp,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
