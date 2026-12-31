package com.logicfolio.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.logicfolio.app.R
import name.boyle.chris.sgtpuzzles.engine.ConfigItem

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomConfigDialog(
    initialItems: List<ConfigItem>,
    onApply: suspend (List<ConfigItem>) -> String?,
    onDismiss: () -> Unit,
) {
    val items = remember(initialItems) { mutableStateListOf<ConfigItem>().apply { addAll(initialItems) } }
    val first = initialItems.indexOfFirst { it is ConfigItem.Text }
    val last = initialItems.indexOfLast { it is ConfigItem.Text }
    val state = remember(initialItems) { SheetFormState() }

    fun edit(index: Int, item: ConfigItem) {
        if (!state.editable) return
        items[index] = item
        state.message = null
    }

    FolioFormSheet(
        state = state,
        title = R.string.dialog_custom_title,
        action = R.string.btn_apply,
        cancel = R.string.btn_cancel,
        invalid = R.string.invalid_custom,
        onDismiss = onDismiss,
        onSubmit = { onApply(items.map { it.forEngineInput() }) },
    ) {
        items.forEachIndexed { index, item ->
            val label = configLabel(item.name)
            when (item) {
                is ConfigItem.Text -> {
                    // Long labels must wrap outside the editor at large font scales.
                    Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.clearAndSetSemantics {})
                    TextField(
                        value = item.value,
                        onValueChange = { edit(index, item.copy(value = it)) },
                        enabled = state.editable,
                        singleLine = true,
                        shape = CircleShape,
                        colors = sheetFieldColors(),
                        keyboardOptions = KeyboardOptions(
                            // The mine count also accepts percentages.
                            keyboardType = when (item.name) {
                                "Mines", "No. of balls" -> KeyboardType.Text
                                "Expansion factor", "Barrier probability" -> KeyboardType.Decimal
                                else -> KeyboardType.Number
                            },
                            imeAction = if (index == last) ImeAction.Done else ImeAction.Next,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = label }
                            .then(if (index == first) Modifier.initialSheetFocus() else Modifier),
                    )
                }
                is ConfigItem.Bool -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .toggleable(value = item.value, enabled = state.editable, role = Role.Checkbox) {
                                edit(index, item.copy(value = it))
                            },
                    ) {
                        Checkbox(checked = item.value, onCheckedChange = null, enabled = state.editable)
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                is ConfigItem.Choices -> {
                    val options = remember(item.choices) {
                        val raw = item.choices
                        if (raw.isEmpty()) emptyList() else raw.substring(1).split(raw[0])
                    }
                    Text(label, style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        modifier = Modifier.selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        options.forEachIndexed { choice, title ->
                            val selected = item.selected == choice
                            val colors = MaterialTheme.colorScheme
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .selectable(selected, enabled = state.editable, role = Role.RadioButton) {
                                        edit(index, item.copy(selected = choice))
                                    }
                                    .background(if (selected) colors.onSurface else colors.surfaceContainerHigh, CircleShape)
                                    .padding(horizontal = if (selected) 16.dp else 28.dp, vertical = 8.dp),
                            ) {
                                val color = if (selected) colors.surface else colors.onSurface
                                // The check occupies the same width as the spare insets when idle.
                                if (selected) FolioIcon(FolioGlyph.CHECK, size = 16.dp, tint = color)
                                Text(configLabel(title), style = MaterialTheme.typography.labelLarge, color = color)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Normalize the editor's numeric input only. Puzzle IDs and shared data are opaque. */
internal fun ConfigItem.forEngineInput(): ConfigItem {
    if (this !is ConfigItem.Text) return this
    val fractional = name == "Expansion factor" || name == "Barrier probability"
    return copy(value = buildString {
        for (c in value) {
            when {
                c.isDigit() -> append(c.digitToInt())
                fractional && (c == ',' || c == '\u066B') -> append('.')
                name == "Mines" && c == '\u066A' -> append('%')
                else -> append(c)
            }
        }
    })
}
