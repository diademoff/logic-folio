package com.logicfolio.app.ui

import androidx.compose.animation.Animatable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable as FloatAnimatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.logicfolio.app.theme.FolioMotion
import com.logicfolio.app.theme.LocalReducedMotion
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface IslandState {
    data object Hidden : IslandState
    data class Counter(val glyph: FolioGlyph?, val text: String) : IslandState
    data class Hint(val text: String) : IslandState
    data class Error(val text: String) : IslandState
}

private val IslandMarkedRe = Regex("""^Marked:\s*(\d+)\s*/\s*(\d+)(.*)$""")
private val IslandFloodMovesRe = Regex("""^(?:COMPLETED!\s*|FAILED!\s*|Auto-solved\.\s*|Auto-solver used\.\s*)?(\d+)\s*/\s*(\d+)\s*moves$""")
private val IslandSimpleMovesRe = Regex("""^(?:COMPLETED!\s*|Auto-solved\.\s*)?Moves:\s*(\d+)(.*)$""")

internal fun resolveIslandState(
    rawStatus: String,
    localizedStatus: String,
    errorBanner: String?,
    hintText: String?,
): IslandState {
    if (!errorBanner.isNullOrBlank()) return IslandState.Error(errorBanner)
    if (!hintText.isNullOrBlank()) return IslandState.Hint(hintText)
    val trimmed = rawStatus.trim()
    if (trimmed.isEmpty() && localizedStatus.isBlank()) return IslandState.Hidden

    IslandMarkedRe.matchEntire(trimmed)?.let { m ->
        return IslandState.Counter(FolioGlyph.FLAG, "${m.groupValues[1]}/${m.groupValues[2]}")
    }
    IslandFloodMovesRe.matchEntire(trimmed)?.let { m ->
        return IslandState.Counter(FolioGlyph.MOVES, "${m.groupValues[1]}/${m.groupValues[2]}")
    }
    IslandSimpleMovesRe.matchEntire(trimmed)?.let { m ->
        return IslandState.Counter(FolioGlyph.MOVES, m.groupValues[1])
    }
    return if (localizedStatus.isNotBlank()) IslandState.Counter(null, localizedStatus) else IslandState.Hidden
}

/**
 * Floating dynamic status capsule replacing the rigid top status bar strip.
 *
 * Uses `contentKey = { it::class }` so counter updates animate only individual odometer digits
 * without remorphing the capsule, while class transitions (`Counter -> Hint -> Error`) physically
 * resize the island via [SizeTransform] and [FolioMotion.islandSize]. Zero idle frame churn.
 */
@Composable
internal fun StatusIsland(
    state: IslandState,
    modifier: Modifier = Modifier,
    allowMultiLine: Boolean = false,
) {
    val reducedMotion = LocalReducedMotion.current
    val shakeX = remember { FloatAnimatable(0f) }
    val errorFlashColor = MaterialTheme.colorScheme.error.copy(alpha = 0.28f)
    val errorFlash = remember { Animatable(Color.Transparent) }

    LaunchedEffect(state, reducedMotion) {
        if (state is IslandState.Error && !reducedMotion) {
            try {
                coroutineScope {
                    launch {
                        shakeX.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.32f, stiffness = 900f),
                            initialVelocity = 2200f,
                        )
                    }
                    launch {
                        errorFlash.animateTo(errorFlashColor, tween(90))
                        errorFlash.animateTo(Color.Transparent, tween(550))
                    }
                }
            } finally {
                withContext(NonCancellable) {
                    shakeX.animateTo(0f, snap())
                    errorFlash.animateTo(Color.Transparent, snap())
                }
            }
        } else {
            shakeX.animateTo(0f, snap())
            errorFlash.animateTo(Color.Transparent, snap())
        }
    }

    val capsuleBg = MaterialTheme.colorScheme.surfaceContainerHigh

    Box(
        modifier = modifier
            .testTag("statusIsland")
            .graphicsLayer { translationX = shakeX.value },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = state,
            contentKey = { it::class },
            transitionSpec = {
                val contentAnim = if (reducedMotion) {
                    fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                } else {
                    (fadeIn(tween(140, delayMillis = 50)) + scaleIn(initialScale = 0.92f)) togetherWith
                        fadeOut(tween(80))
                }
                contentAnim using SizeTransform(clip = false) { _, _ ->
                    if (reducedMotion) snap() else FolioMotion.islandSize
                }
            },
            label = "statusIsland",
        ) { current ->
            if (current is IslandState.Hidden) {
                Box(Modifier.testTag("islandHidden"))
            } else {
                val isHint = current is IslandState.Hint
                val isError = current is IslandState.Error
                val bg = when {
                    isError -> MaterialTheme.colorScheme.errorContainer
                    isHint -> MaterialTheme.colorScheme.primaryContainer
                    else -> capsuleBg
                }
                val fg = when {
                    isError -> MaterialTheme.colorScheme.onErrorContainer
                    isHint -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }
                Box(
                    modifier = Modifier
                        .testTag("islandContent")
                        .widthIn(max = 312.dp)
                        .drawBehind {
                            val r = CornerRadius(size.height * 0.5f, size.height * 0.5f)
                            drawRoundRect(color = bg, cornerRadius = r)
                            val flash = errorFlash.value
                            if (flash.alpha > 0.01f) {
                                drawRoundRect(color = flash, cornerRadius = r)
                            }
                        }
                        .padding(horizontal = 13.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    when (current) {
                        is IslandState.Counter -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (current.glyph != null) {
                                    FolioIcon(
                                        glyph = current.glyph,
                                        size = 15.dp,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                if (current.text.length <= 12 && current.text.any { it.isDigit() }) {
                                    OdometerText(
                                        text = current.text,
                                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                        color = fg,
                                    )
                                } else {
                                    Text(
                                        text = current.text,
                                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                        color = fg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        is IslandState.Hint -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                FolioIcon(glyph = FolioGlyph.HINT, size = 15.dp, tint = fg)
                                Text(
                                    text = current.text,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = fg,
                                    maxLines = if (allowMultiLine) Int.MAX_VALUE else 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        is IslandState.Error -> {
                            Text(
                                text = current.text,
                                style = MaterialTheme.typography.labelLarge,
                                color = fg,
                                maxLines = if (allowMultiLine) Int.MAX_VALUE else 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IslandState.Hidden -> Unit
                    }
                }
            }
        }
    }
}
