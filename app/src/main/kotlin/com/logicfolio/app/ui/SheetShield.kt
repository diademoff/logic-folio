package com.logicfolio.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/** Prevent touches from reaching closing or obscured content in the sheet stack. */
@Composable
internal fun SheetShield(
    frame: FolioSheetState.Frame,
    state: FolioSheetState,
    modifier: Modifier,
) {
    Box(
        modifier
            .drawBehind { if (!frame.closing) drawRect(Color.Black.copy(alpha = 0.24f)) }
            .pointerInput(frame, frame.closing) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val down = event.changes.any { it.pressed && !it.previousPressed }
                        event.changes.forEach { it.consume() }
                        if (down && !frame.closing) state.dismissFromOutside()
                    }
                }
            },
    )
}
