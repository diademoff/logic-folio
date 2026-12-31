package com.logicfolio.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.logicfolio.app.R
import com.logicfolio.app.theme.GlassRole
import com.logicfolio.app.theme.LocalFolioFeedback
import com.logicfolio.app.theme.LocalReducedMotion
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

@Stable
internal class SheetFormState {
    var busy by mutableStateOf(false)
    var accepted by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var error by mutableStateOf(false)
    val editable get() = !busy && !accepted
}

/** Only focus an attached editor once the sheet is in place. */
@Composable
internal fun Modifier.initialSheetFocus(): Modifier {
    val ready = LocalFolioSheetReady.current
    val keyboard = LocalSoftwareKeyboardController.current
    val requester = remember { FocusRequester() }
    LaunchedEffect(ready) {
        snapshotFlow { ready.value }.collect { landed ->
            if (landed && requester.requestFocus()) keyboard?.show()
        }
    }
    return focusRequester(requester)
}

@Composable
internal fun sheetFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    disabledIndicatorColor = Color.Transparent,
)

/** The actions are measured first, so fields scroll in the space left above them and the IME. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FolioFormSheet(
    state: SheetFormState,
    @StringRes title: Int,
    @StringRes action: Int,
    @StringRes cancel: Int,
    @StringRes invalid: Int,
    onDismiss: () -> Unit,
    onSubmit: suspend () -> String?,
    valid: Boolean = true,
    fields: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    FolioSheet(onDismiss = onDismiss, dismissEnabled = { !state.busy }) { requestDismiss ->
        val frame = LocalSheetFrame.current
        val scroll = rememberScrollState()
        val surface = modalGlassContainerColor(GlassRole.SHEET)
        val keyboard = LocalSoftwareKeyboardController.current
        val reduced = LocalReducedMotion.current
        val config = LocalConfiguration.current
        val english = config.locales[0]?.language == "en"
        val narrow = (minOf(config.screenWidthDp, 560) - 48) / LocalDensity.current.fontScale < 200f
        val sizeError = stringResource(R.string.board_too_large)
        val invalidInput = stringResource(invalid)
        var showProgress by remember { mutableStateOf(false) }
        LaunchedEffect(state.busy) {
            if (state.busy) delay(180)
            showProgress = state.busy
        }

        fun submit() {
            if (frame?.closing == true || !valid || !state.editable) return
            state.busy = true
            state.message = null
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                val error = try {
                    onSubmit().also { ensureActive() }
                } finally {
                    state.busy = false
                }
                if (error == null) {
                    state.accepted = true
                    keyboard?.hide()
                    requestDismiss()
                } else {
                    state.error = true
                    // Engine validation messages are English. Size limits already have localized copy.
                    state.message = if (english || error == sizeError) error.take(256) else invalidInput
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .preferredFrameRate(if (scroll.isScrollInProgress) FrameRateCategory.High else FrameRateCategory.Normal)
                .drawWithCache {
                    val fade = Brush.verticalGradient(
                        0f to surface.copy(alpha = 0f), 0.8f to surface.copy(alpha = 0.85f), 1f to surface,
                        startY = size.height - 24.dp.toPx(), endY = size.height,
                    )
                    onDrawWithContent {
                        drawContent()
                        if (scroll.maxValue in 1 until Int.MAX_VALUE && scroll.canScrollForward) drawRect(fade)
                    }
                }
                .verticalScroll(scroll)
                .padding(horizontal = 24.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(title),
                style = if (narrow) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(bottom = 6.dp).semantics { heading() },
            )
            fields()
            val style = MaterialTheme.typography.bodyMedium
            val message = state.message
            val height = with(LocalDensity.current) { style.lineHeight.toDp() * 2 + 4.dp }
            Box(Modifier.fillMaxWidth().height(height)) {
                if (showProgress && state.busy && !reduced) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center).size(20.dp).preferredFrameRate(FrameRateCategory.High),
                        strokeWidth = 2.dp,
                    )
                } else if (message != null) {
                    val textScroll = rememberScrollState()
                    LaunchedEffect(message) {
                        textScroll.scrollTo(0)
                        if (reduced) scroll.scrollTo(scroll.maxValue) else scroll.animateScrollTo(scroll.maxValue)
                    }
                    Text(
                        text = message,
                        color = if (state.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                        style = style,
                        modifier = Modifier
                            .preferredFrameRate(
                                if (textScroll.isScrollInProgress) FrameRateCategory.High else FrameRateCategory.Normal,
                            )
                            .verticalScroll(textScroll)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
            maxItemsInEachRow = if (narrow) 1 else 2,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(
                enabled = state.editable,
                modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                shape = CircleShape,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                onClick = {
                    if (state.editable) {
                        keyboard?.hide()
                        requestDismiss()
                    }
                },
            ) {
                Text(stringResource(cancel), textAlign = TextAlign.Center)
            }
            FormSubmitButton(
                label = stringResource(action),
                enabled = state.editable && valid,
                onClick = ::submit,
                modifier = Modifier.weight(1.3f),
            )
        }
    }
}

/** Keep key feedback on submit without starting the board's lighting sensor. */
@Composable
private fun FormSubmitButton(label: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val view = LocalView.current
    val feedback = LocalFolioFeedback.current
    val source = remember { MutableInteractionSource() }
    LaunchedEffect(source, feedback, view) {
        source.interactions.collect { event ->
            when (event) {
                is PressInteraction.Press -> feedback.keyDown(view)
                is PressInteraction.Release -> feedback.keyUp()
            }
        }
    }
    Box(
        modifier = modifier
            .heightIn(min = 50.dp)
            .clickable(
                interactionSource = source,
                indication = PressScale,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .background(if (enabled) colors.primary else colors.surfaceContainerHigh, CircleShape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            color = if (enabled) colors.onPrimary else colors.onSurfaceVariant.copy(alpha = 0.6f),
        )
    }
}
