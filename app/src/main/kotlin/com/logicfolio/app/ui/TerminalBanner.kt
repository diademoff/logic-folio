package com.logicfolio.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.logicfolio.app.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TerminalBanner(
    won: Boolean,
    elapsedSeconds: Int,
    onNewGame: () -> Unit,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
    mineTriggered: Boolean = false,
    solutionShown: Boolean = false,
    canUndo: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val offerUndo = !won && !solutionShown && canUndo
    val title = when {
        solutionShown -> R.string.solution_shown
        won -> R.string.solved_banner_title
        mineTriggered -> R.string.lost_banner_title
        else -> R.string.game_over
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = when {
            solutionShown -> colors.secondaryContainer
            won -> colors.tertiaryContainer
            else -> colors.errorContainer
        },
        contentColor = when {
            solutionShown -> colors.onSecondaryContainer
            won -> colors.onTertiaryContainer
            else -> colors.onErrorContainer
        },
        border = BorderStroke(1.dp, colors.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        FlowRow(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.align(Alignment.CenterVertically).padding(end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (won && !solutionShown) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.tertiary,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            FolioIcon(glyph = FolioGlyph.CHECK, size = 18.dp, tint = colors.onTertiary)
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                    if (won && !solutionShown) {
                        Text(
                            text = stringResource(R.string.solved_banner_time, TextKeyResolver.formatElapsed(elapsedSeconds)),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else if (offerUndo) {
                        Text(stringResource(R.string.lost_banner_hint), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            TactileKey3D(
                modifier = Modifier.align(Alignment.CenterVertically).heightIn(min = 48.dp),
                onClick = if (offerUndo) onUndo else onNewGame,
                faceColor = if (offerUndo) colors.surfaceContainerLowest else colors.primary,
                contentColor = if (offerUndo) colors.onSurface else colors.onPrimary,
                cornerRadius = 13.dp,
                depth = 3.dp,
                contentPadding = PaddingValues(horizontal = 15.dp, vertical = 10.dp),
            ) {
                Text(
                    stringResource(if (offerUndo) R.string.btn_undo else R.string.btn_new_puzzle),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
