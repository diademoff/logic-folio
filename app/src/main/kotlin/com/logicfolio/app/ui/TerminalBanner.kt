package com.logicfolio.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.logicfolio.app.R
import com.logicfolio.showcase.PuzzleCategory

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
    category: PuzzleCategory = PuzzleCategory.DEDUCTION,
) {
    val colors = MaterialTheme.colorScheme
    val offerUndo = !won && !solutionShown && canUndo
    val title = when {
        solutionShown -> R.string.solution_shown
        won -> R.string.solved_banner_title
        mineTriggered -> R.string.lost_banner_title
        else -> R.string.game_over
    }
    FlowRow(
        modifier = modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.align(Alignment.CenterVertically).padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (won && !solutionShown) {
                HankoSealStamp(
                    category = category,
                    primaryText = "✓",
                    compact = true,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(title),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (won || solutionShown) colors.onSurface else colors.error,
                )
                if (won && !solutionShown) {
                    Text(
                        text = stringResource(R.string.solved_banner_time, TextKeyResolver.formatElapsed(elapsedSeconds)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                } else if (offerUndo) {
                    Text(
                        stringResource(R.string.lost_banner_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
        TactileKey3D(
            modifier = Modifier.align(Alignment.CenterVertically).heightIn(min = 48.dp),
            onClick = if (offerUndo) onUndo else onNewGame,
            faceColor = if (offerUndo) colors.surfaceContainerLowest else colors.primary,
            contentColor = if (offerUndo) colors.onSurface else colors.onPrimary,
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
