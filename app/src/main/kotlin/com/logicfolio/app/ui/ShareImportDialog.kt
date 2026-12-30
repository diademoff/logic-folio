package com.logicfolio.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.logicfolio.app.R
import com.logicfolio.app.theme.FolioMotion
import com.logicfolio.app.theme.FolioShapes
import com.logicfolio.app.theme.GlassRole
import com.logicfolio.app.theme.LocalReducedMotion
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

// Limit text layout work before line breaking. Copy and load always use the full string.
private const val PreviewLength = 128
// Leave space for clipboard metadata and concurrent transactions when sending UTF-16 text.
private const val MaxClipboardCharacters = 384 * 1024

private fun String.preview(): String = if (length <= PreviewLength) this else take(PreviewLength) + "…"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareImportDialog(
    currentGameId: String,
    exportSave: () -> String?,
    onImport: suspend (String) -> String?,
    onDismiss: () -> Unit,
) {
    val importScope = rememberCoroutineScope()
    BasicAlertDialog(onDismissRequest = { importScope.cancelImportAndDismiss(onDismiss) }) {
        ShareImportContent(currentGameId, exportSave, onImport, onDismiss, importScope)
    }
}

private fun CoroutineScope.cancelImportAndDismiss(onDismiss: () -> Unit) {
    // Cancel before recomposition can race a completed parse.
    coroutineContext.cancelChildren()
    onDismiss()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShareImportContent(
    currentGameId: String,
    exportSave: () -> String?,
    onImport: suspend (String) -> String?,
    onDismiss: () -> Unit,
    importScope: CoroutineScope = rememberCoroutineScope(),
) {
    val context = LocalContext.current
    val clipboard = remember(context) { context.getSystemService(ClipboardManager::class.java) }
    var input by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    val copiedMsg = stringResource(R.string.dialog_copied)
    val copyFailedMsg = stringResource(R.string.dialog_copy_failed)
    val longInput = input.length > PreviewLength

    fun copy(label: String, text: String?) {
        if (clipboard == null || text.isNullOrEmpty()) return
        isError = text.length > MaxClipboardCharacters || try {
            clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
            false
        } catch (_: RuntimeException) {
            true
        }
        feedback = if (isError) copyFailedMsg else copiedMsg
    }

    fun close() = importScope.cancelImportAndDismiss(onDismiss)
    val reducedMotion = LocalReducedMotion.current
    val backProgress = remember { Animatable(0f) }
    var backEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    PredictiveBackHandler { progressFlow ->
        try {
            progressFlow.collect { event ->
                backEdge = event.swipeEdge
                if (!reducedMotion) backProgress.snapTo(event.progress.coerceIn(0f, 1f))
            }
            close()
        } catch (_: CancellationException) {
            if (reducedMotion) backProgress.snapTo(0f)
            else backProgress.animateTo(0f, FolioMotion.settle)
        }
    }
    ApplyModalWindowBlur(GlassRole.SHEET)

    fun submit() {
        if (importing || input.isBlank()) return
        val submitted = input
        importing = true
        feedback = null
        importScope.launch {
            val error = onImport(submitted)
            ensureActive()
            if (error == null) {
                onDismiss()
            } else {
                feedback = error
                isError = true
                importing = false
            }
        }
    }

    Surface(
        shape = FolioShapes.xl,
        color = modalGlassContainerColor(GlassRole.SHEET),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.graphicsLayer {
            val p = if (reducedMotion) 0f else backProgress.value
            val s = 1f - 0.10f * p
            scaleX = s
            scaleY = s
            val dir = if (backEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
            translationX = dir * 8.dp.toPx() * p
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.dialog_share_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = currentGameId.preview(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        enabled = !importing && clipboard != null && currentGameId.isNotBlank(),
                        onClick = { copy("Game ID", currentGameId) },
                    ) {
                        Text(stringResource(R.string.btn_copy_id))
                    }
                    OutlinedButton(
                        enabled = !importing && clipboard != null,
                        onClick = { copy("Logic Folio Save", exportSave()) },
                    ) {
                        Text(stringResource(R.string.btn_copy_save))
                    }
                }
                if (longInput) {
                    // Never feed an abbreviated preview back into the text editor.
                    Text(stringResource(R.string.dialog_share_label), style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = input.preview(),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(
                        enabled = !importing,
                        onClick = {
                            input = ""
                            feedback = null
                        },
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text(stringResource(R.string.action_clear))
                    }
                } else {
                    OutlinedTextField(
                        value = input,
                        onValueChange = {
                            // Closing the editor after a paste can echo its previous value.
                            // Only Clear may leave the full-payload preview.
                            if (input.length <= PreviewLength) {
                                input = it
                                feedback = null
                            }
                        },
                        enabled = !importing,
                        label = { Text(stringResource(R.string.dialog_share_label)) },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                feedback?.let {
                    Text(
                        text = it.preview(),
                        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                TextButton(onClick = ::close) {
                    Text(stringResource(R.string.btn_close))
                }
                Button(enabled = !importing && input.isNotBlank(), onClick = ::submit) {
                    if (importing) {
                        CircularProgressIndicator(modifier = Modifier.padding(end = 8.dp).size(18.dp), strokeWidth = 2.dp)
                    }
                    Text(stringResource(R.string.btn_load))
                }
            }
        }
    }
}
