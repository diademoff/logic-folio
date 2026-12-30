package com.logicfolio.app.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Keep the board fixed while the controls scroll in a short, wide window. */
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
        val sideBySide = maxHeight < 480.dp && maxWidth > maxHeight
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
                Row(content) {
                    Column(Modifier.weight(1f).fillMaxHeight()) { board(true) }
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(scroll)) {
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
