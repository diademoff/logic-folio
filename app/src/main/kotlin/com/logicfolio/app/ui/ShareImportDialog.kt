package com.logicfolio.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.logicfolio.app.R
import com.logicfolio.app.theme.FolioShapes

// Limit text layout work before line breaking. Copy and load always use the full string.
private const val PreviewLength = 128
// Leave space for clipboard metadata and concurrent transactions when sending UTF-16 text.
private const val MaxClipboardCharacters = 384 * 1024

private fun String.preview(): String = if (length <= PreviewLength) this else take(PreviewLength) + "…"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShareImportDialog(
    currentGameId: String,
    exportSave: () -> String?,
    onImport: suspend (String) -> String?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = remember(context) { context.getSystemService(ClipboardManager::class.java) }
    var input by remember { mutableStateOf("") }
    val state = remember { SheetFormState() }
    val copiedMsg = stringResource(R.string.dialog_copied)
    val copyFailedMsg = stringResource(R.string.dialog_copy_failed)

    fun copy(label: String, text: String?) {
        if (!state.editable) return
        state.error = clipboard == null || text.isNullOrEmpty() || text.length > MaxClipboardCharacters || try {
            clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
            false
        } catch (_: RuntimeException) {
            true
        }
        state.message = if (state.error) copyFailedMsg else copiedMsg
    }

    FolioFormSheet(
        state = state,
        title = R.string.dialog_share_title,
        action = R.string.btn_load,
        cancel = R.string.btn_close,
        invalid = R.string.invalid_save,
        onDismiss = onDismiss,
        onSubmit = { onImport(input) },
        valid = input.isNotBlank(),
    ) {
        val codeStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr)
        Text(
            text = currentGameId.preview(),
            style = codeStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        val copyColors = ButtonDefaults.textButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        )
        val copyPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(
                modifier = Modifier.heightIn(min = 48.dp),
                colors = copyColors,
                shape = CircleShape,
                contentPadding = copyPadding,
                enabled = state.editable && clipboard != null && currentGameId.isNotBlank(),
                onClick = { copy("Game ID", currentGameId) },
            ) {
                Text(stringResource(R.string.btn_copy_id))
            }
            TextButton(
                modifier = Modifier.heightIn(min = 48.dp),
                colors = copyColors,
                shape = CircleShape,
                contentPadding = copyPadding,
                enabled = state.editable && clipboard != null,
                onClick = { copy("Logic Folio Save", exportSave()) },
            ) {
                Text(stringResource(R.string.btn_copy_save))
            }
        }
        val label = stringResource(R.string.dialog_share_label)
        Text(
            label,
            style = MaterialTheme.typography.titleMedium,
            modifier = if (input.length > PreviewLength) Modifier else Modifier.clearAndSetSemantics {},
        )
        if (input.length > PreviewLength) {
            // Never feed an abbreviated preview back into the text editor.
            Text(input.preview(), style = codeStyle, maxLines = 4, overflow = TextOverflow.Ellipsis)
            TextButton(
                enabled = state.editable,
                onClick = {
                    input = ""
                    state.message = null
                },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.action_clear))
            }
        } else {
            TextField(
                value = input,
                onValueChange = {
                    // Ignore a final editor echo after pasting a full save.
                    if (state.editable && input.length <= PreviewLength) {
                        input = it
                        state.message = null
                    }
                },
                enabled = state.editable,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, autoCorrectEnabled = false),
                shape = FolioShapes.lg,
                colors = sheetFieldColors(),
                textStyle = codeStyle,
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label }.initialSheetFocus(),
            )
        }
    }
}
