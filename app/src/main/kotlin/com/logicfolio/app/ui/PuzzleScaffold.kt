package com.logicfolio.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Keep the board fixed while controls scroll beside it in landscape and expanded windows. */
@Composable
internal fun PuzzleScaffold(
    topBar: @Composable () -> Unit,
    bottomBar: @Composable () -> Unit,
    aboveBoard: @Composable ColumnScope.(sideHeight: Dp?) -> Unit,
    belowBoard: @Composable ColumnScope.() -> Unit = {},
    sideScrollKey: Int = 0,
    board: @Composable ColumnScope.(sideBySide: Boolean) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sideBySide = maxWidth >= 840.dp ||
            (maxWidth > maxHeight && (maxWidth >= 600.dp || maxHeight < 480.dp))
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = topBar,
            bottomBar = { if (!sideBySide) bottomBar() },
        ) { insets ->
            val content = Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets)
            if (sideBySide) {
                val sideHeight = (maxHeight - insets.calculateTopPadding() - insets.calculateBottomPadding())
                    .coerceAtLeast(0.dp)
                val scroll = key(sideScrollKey) { rememberScrollState() }
                val direction = LocalLayoutDirection.current
                val width = (maxWidth - insets.calculateLeftPadding(direction) - insets.calculateRightPadding(direction))
                    .coerceAtLeast(0.dp)
                // Narrow windows may have less than two minimum pane widths after cutouts.
                val boardWidth = (width * 0.46f).coerceIn(minOf(280.dp, width * 0.5f), 560.dp)
                val controlWidth = minOf(width - boardWidth, 480.dp)
                Row(content, horizontalArrangement = Arrangement.Center) {
                    Column(Modifier.width(boardWidth).fillMaxHeight()) { board(true) }
                    Column(
                        Modifier.width(controlWidth).fillMaxHeight().playMotionRate(scroll.isScrollInProgress).verticalScroll(scroll),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        aboveBoard(sideHeight)
                        belowBoard()
                        bottomBar()
                    }
                }
            } else {
                Column(content) {
                    aboveBoard(null)
                    board(false)
                    belowBoard()
                }
            }
        }
    }
}
