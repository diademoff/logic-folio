package com.logicfolio.app.ui

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.logicfolio.app.R
import com.logicfolio.app.storage.UserSettings
import com.logicfolio.app.theme.FolioShapes
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.showcase.ShowcaseGame
import com.logicfolio.showcase.ShowcaseRegistry

@Composable
internal fun SettingsBottomSheet(
    settings: UserSettings,
    onUpdate: ((UserSettings) -> UserSettings) -> Unit,
    onDismiss: () -> Unit,
    previewGame: ShowcaseGame = ShowcaseRegistry.all.first(),
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val themeModes = listOf(ThemeMode.LIGHT, ThemeMode.SYSTEM, ThemeMode.DARK)
    val selectedThemeIdx = themeModes.indexOf(settings.themeMode).coerceAtLeast(0)

    FolioSheet(onDismiss = onDismiss) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(text = stringResource(R.string.settings_title), style = MaterialTheme.typography.titleLarge)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(108.dp)
                    .clip(FolioShapes.lg)
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
            ) {
                PuzzleCoverPreview(
                    showcase = previewGame,
                    savedSgtp = null,
                    demoActive = false,
                    onDemoFinished = {},
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleMedium)
                InkPillRow(
                    labels = listOf(
                        stringResource(R.string.theme_short_light),
                        stringResource(R.string.theme_short_auto),
                        stringResource(R.string.theme_short_dark),
                    ),
                    selectedIndex = selectedThemeIdx,
                    onSelect = { idx -> onUpdate { it.copy(themeMode = themeModes[idx]) } },
                    pillColor = { primaryColor },
                    scrollable = false,
                    pillTestTag = "themeInkPill",
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            LanguageSelectorRow(
                selectedTag = settings.localeTag,
                onSelect = { tag -> onUpdate { it.copy(localeTag = tag) } },
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ToggleRow(
                    title = stringResource(R.string.settings_dynamic_color),
                    subtitle = stringResource(R.string.settings_dynamic_color_desc),
                    checked = settings.dynamicColor,
                    onCheckedChange = { v -> onUpdate { it.copy(dynamicColor = v) } },
                )
            }
            ToggleRow(
                title = stringResource(R.string.settings_haptics),
                subtitle = stringResource(R.string.settings_haptics_desc),
                checked = settings.hapticsEnabled,
                onCheckedChange = { v -> onUpdate { it.copy(hapticsEnabled = v) } },
            )
            ToggleRow(
                title = stringResource(R.string.settings_sound),
                subtitle = stringResource(R.string.settings_sound_desc),
                checked = settings.soundEnabled,
                onCheckedChange = { v -> onUpdate { it.copy(soundEnabled = v) } },
            )
            ToggleRow(
                title = stringResource(R.string.settings_reduced_motion),
                subtitle = stringResource(R.string.settings_reduced_motion_desc),
                checked = settings.reducedMotion,
                onCheckedChange = { v -> onUpdate { it.copy(reducedMotion = v) } },
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

private val SUPPORTED_LANGUAGES: List<Pair<String, String>> = listOf(
    "" to "",
    "en" to "English",
    "ru" to "Русский",
    "de" to "Deutsch",
    "es" to "Español",
    "fr" to "Français",
    "ar" to "العربية",
    "zh-Hans" to "简体中文",
    "pt-BR" to "Português (BR)",
)

@Composable
private fun LanguageSelectorRow(
    selectedTag: String,
    onSelect: (String) -> Unit,
) {
    val autoLabel = stringResource(R.string.settings_theme_system)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = stringResource(R.string.settings_language), style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for ((tag, endonym) in SUPPORTED_LANGUAGES) {
                val isSelected = selectedTag == tag
                val label = if (tag.isEmpty()) autoLabel else endonym
                Surface(
                    shape = FolioShapes.sm,
                    color = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.selectable(
                        selected = isSelected,
                        role = Role.Tab,
                        onClick = { onSelect(tag) },
                    ),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }
}
