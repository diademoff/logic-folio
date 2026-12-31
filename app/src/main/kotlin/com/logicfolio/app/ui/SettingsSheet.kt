package com.logicfolio.app.ui

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
    previewSavedSgtp: String? = null,
) {
    FolioSheet(onDismiss = onDismiss) { _ ->
        val scroll = rememberScrollState()
        val colors = MaterialTheme.colorScheme
        val fontScale = LocalDensity.current.fontScale
        val contentWidth = minOf(LocalConfiguration.current.screenWidthDp, 560) - 40
        val textWidth = contentWidth / fontScale
        val besidePreview = (contentWidth - 80 - 16) / fontScale
        val compactHeader = besidePreview < 208f
        val compact = textWidth < 272f
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .preferredFrameRate(if (scroll.isScrollInProgress) FrameRateCategory.High else FrameRateCategory.Normal)
                .verticalScroll(scroll)
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // At large sizes let the heading use the full line and keep the preview with Theme.
                if (compactHeader) SettingsHeading(textWidth = textWidth)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (compactHeader) {
                        SettingsLabel(R.string.settings_theme, Modifier.weight(1f))
                    } else {
                        SettingsHeading(besidePreview, Modifier.weight(1f))
                    }
                    PuzzleCoverPreview(
                        showcase = previewGame,
                        savedSgtp = previewSavedSgtp,
                        demoActive = false,
                        onDemoFinished = {},
                        zoom = 1.28f,
                        modifier = Modifier
                            .size(if (compactHeader) 60.dp else 80.dp)
                            .clip(FolioShapes.lg)
                            .background(colors.surfaceContainerLowest),
                    )
                }
                if (!compactHeader) SettingsLabel(R.string.settings_theme, Modifier.padding(top = 8.dp))
                InkPillRow(
                    labels = listOf(
                        stringResource(R.string.theme_short_light),
                        stringResource(R.string.theme_short_auto),
                        stringResource(R.string.theme_short_dark),
                    ),
                    selectedIndex = themeModes.indexOf(settings.themeMode),
                    onSelect = { index -> onUpdate { it.copy(themeMode = themeModes[index]) } },
                    pillColor = { colors.onSurface },
                    activeTextColor = colors.surface,
                    scrollable = textWidth < 252f,
                    pillTestTag = "themeInkPill",
                    trackColor = colors.surfaceContainerHigh,
                )
            }
            LanguageSelectorRow(
                selectedTag = settings.localeTag,
                onSelect = { tag -> onUpdate { it.copy(localeTag = tag) } },
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceContainer, FolioShapes.xl)
                    .padding(vertical = 6.dp),
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    ToggleRow(
                        icon = SettingIcon.PALETTE,
                        compact = compact,
                        title = stringResource(R.string.settings_dynamic_color),
                        subtitle = stringResource(R.string.settings_dynamic_color_desc),
                        checked = settings.dynamicColor,
                        onCheckedChange = { v -> onUpdate { it.copy(dynamicColor = v) } },
                    )
                }
                ToggleRow(
                    icon = SettingIcon.VIBRATION,
                    compact = compact,
                    title = stringResource(R.string.settings_haptics),
                    subtitle = stringResource(R.string.settings_haptics_desc),
                    checked = settings.hapticsEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(hapticsEnabled = v) } },
                )
                ToggleRow(
                    icon = SettingIcon.SOUND,
                    compact = compact,
                    title = stringResource(R.string.settings_sound),
                    subtitle = stringResource(R.string.settings_sound_desc),
                    checked = settings.soundEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(soundEnabled = v) } },
                )
                ToggleRow(
                    icon = SettingIcon.MOTION,
                    compact = compact,
                    title = stringResource(R.string.settings_reduced_motion),
                    subtitle = stringResource(R.string.settings_reduced_motion_desc),
                    checked = settings.reducedMotion,
                    onCheckedChange = { v -> onUpdate { it.copy(reducedMotion = v) } },
                )
            }
        }
    }
}

private val themeModes = listOf(ThemeMode.LIGHT, ThemeMode.SYSTEM, ThemeMode.DARK)

@Composable
private fun SettingsHeading(textWidth: Float, modifier: Modifier = Modifier) {
    val type = MaterialTheme.typography
    Text(
        text = stringResource(R.string.settings_title),
        style = when {
            textWidth < 152f -> type.titleLarge
            textWidth < 180f -> type.headlineSmall
            textWidth < 208f -> type.headlineMedium
            else -> type.displaySmall
        },
        modifier = modifier.semantics { heading() },
    )
}

@Composable
private fun SettingsLabel(@StringRes title: Int, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
private fun ToggleRow(
    icon: SettingIcon,
    compact: Boolean,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 40.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!compact) SettingMedallion(icon)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (!compact) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = colors.onSurface,
                    checkedThumbColor = colors.surface,
                    uncheckedTrackColor = colors.surfaceContainerHighest,
                    uncheckedThumbColor = colors.onSurfaceVariant,
                    uncheckedBorderColor = Color.Transparent,
                ),
            )
        }
        if (compact) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
    }
}

private enum class SettingIcon { PALETTE, VIBRATION, SOUND, MOTION }

/** Decorative only. The row owns the label, toggle state and hit area. */
@Composable
private fun SettingMedallion(icon: SettingIcon) {
    val ink = MaterialTheme.colorScheme.onSurface
    val disc = MaterialTheme.colorScheme.surfaceContainerHighest
    Spacer(
        Modifier.size(36.dp).drawWithCache {
            val stroke = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val glyph = Path().apply {
                when (icon) {
                    SettingIcon.PALETTE -> {
                        moveTo(18f, 27f)
                        cubicTo(13f, 27f, 9f, 23f, 9f, 18f)
                        cubicTo(9f, 13f, 13f, 9f, 18f, 9f)
                        cubicTo(23f, 9f, 27f, 13f, 27f, 17f)
                        cubicTo(27f, 21f, 24f, 21f, 21f, 21f)
                        cubicTo(17f, 21f, 23f, 27f, 18f, 27f)
                    }
                    SettingIcon.VIBRATION -> {
                        moveTo(14f, 12f)
                        quadraticTo(14f, 10f, 16f, 10f)
                        lineTo(20f, 10f)
                        quadraticTo(22f, 10f, 22f, 12f)
                        lineTo(22f, 24f)
                        quadraticTo(22f, 26f, 20f, 26f)
                        lineTo(16f, 26f)
                        quadraticTo(14f, 26f, 14f, 24f)
                        close()
                        for (x in listOf(8f, 11f, 25f, 28f)) {
                            val reach = if (x == 8f || x == 28f) 2f else 4f
                            moveTo(x, 18f - reach)
                            lineTo(x, 18f + reach)
                        }
                    }
                    SettingIcon.SOUND -> {
                        moveTo(9f, 15f)
                        lineTo(13f, 15f)
                        lineTo(18f, 11f)
                        lineTo(18f, 25f)
                        lineTo(13f, 21f)
                        lineTo(9f, 21f)
                        close()
                        arcTo(Rect(13f, 13f, 23f, 23f), -40f, 80f, true)
                        arcTo(Rect(9f, 9f, 27f, 27f), -43f, 86f, true)
                    }
                    SettingIcon.MOTION -> {
                        addOval(Rect(15f, 12f, 27f, 24f))
                        moveTo(10f, 14f)
                        lineTo(12f, 14f)
                        moveTo(8f, 18f)
                        lineTo(11f, 18f)
                        moveTo(10f, 22f)
                        lineTo(12f, 22f)
                    }
                }
            }
            onDrawBehind {
                drawCircle(disc)
                scale(size.width / 36f, pivot = Offset.Zero) {
                    drawPath(glyph, ink, style = stroke)
                    if (icon == SettingIcon.PALETTE) {
                        drawCircle(ink, 1.25f, Offset(13.5f, 17f))
                        drawCircle(ink, 1.25f, Offset(17.5f, 13.5f))
                        drawCircle(ink, 1.25f, Offset(22.5f, 15.5f))
                    }
                }
            }
        },
    )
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
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SettingsLabel(R.string.settings_language)
        val colors = MaterialTheme.colorScheme
        InkPillRow(
            labels = SUPPORTED_LANGUAGES.map { (tag, label) -> if (tag.isEmpty()) autoLabel else label },
            selectedIndex = SUPPORTED_LANGUAGES.indexOfFirst { it.first == selectedTag }.coerceAtLeast(0),
            onSelect = { onSelect(SUPPORTED_LANGUAGES[it].first) },
            pillColor = { colors.onSurface },
            activeTextColor = colors.surface,
            pillTestTag = "languageInkPill",
            trackColor = colors.surfaceContainerHigh,
        )
    }
}
