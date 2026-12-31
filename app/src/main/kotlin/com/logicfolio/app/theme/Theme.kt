package com.logicfolio.app.theme

import android.database.ContentObserver
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import com.logicfolio.app.R
import com.logicfolio.app.audio.PuzzleSoundEngine
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.motion.LocalLightRig
import com.logicfolio.app.motion.rememberGyroLightRig
import com.logicfolio.app.ui.PressScale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val PaperLightScheme = lightColorScheme(
    primary = Color(0xFFC4452B),
    onPrimary = Color(0xFFFFFBF5),
    primaryContainer = Color(0xFFF6DCD5),
    onPrimaryContainer = Color(0xFF431309),
    secondary = Color(0xFF8C5E30),
    onSecondary = Color(0xFFFFFBF5),
    secondaryContainer = Color(0xFFF0E3CC),
    onSecondaryContainer = Color(0xFF3B2610),
    tertiary = Color(0xFF286E4A),
    onTertiary = Color(0xFFFFFBF5),
    tertiaryContainer = Color(0xFFD5ECDF),
    onTertiaryContainer = Color(0xFF0C301E),
    background = Color(0xFFF2ECE2),
    onBackground = Color(0xFF1C1A17),
    surface = Color(0xFFF2ECE2),
    onSurface = Color(0xFF1C1A17),
    surfaceVariant = Color(0xFFE7DFD2),
    onSurfaceVariant = Color(0xFF524C44),
    surfaceContainerLowest = Color(0xFFFFFCF7),
    surfaceContainerLow = Color(0xFFF9F4EC),
    surfaceContainer = Color(0xFFEDE6DA),
    surfaceContainerHigh = Color(0xFFE4DCCE),
    surfaceContainerHighest = Color(0xFFD8CEBD),
    outline = Color(0xFF787064),
    outlineVariant = Color(0xFFC8BEB0),
    error = Color(0xFFB82828),
    onError = Color(0xFFFFFBF5),
    errorContainer = Color(0xFFFADADA),
    onErrorContainer = Color(0xFF4A0A0A),
)

// Deep Warm Ink palette ("ink and paper at night"): rich tonal separation between
// #100E0C background, #1A1714 panels, and #221E1A cards without muddy grey borders.
internal val SlateDarkScheme = darkColorScheme(
    primary = Color(0xFFEA7E63),
    onPrimary = Color(0xFF2B0B05),
    primaryContainer = Color(0xFF5E2214),
    onPrimaryContainer = Color(0xFFFCE0D9),
    secondary = Color(0xFFD9AD74),
    onSecondary = Color(0xFF2E1E0C),
    secondaryContainer = Color(0xFF3A2D1E),
    onSecondaryContainer = Color(0xFFF5E3C8),
    tertiary = Color(0xFF6EC896),
    onTertiary = Color(0xFF082918),
    tertiaryContainer = Color(0xFF1A462F),
    onTertiaryContainer = Color(0xFFD8F3E3),
    background = Color(0xFF100E0C),
    onBackground = Color(0xFFF5EFE6),
    surface = Color(0xFF100E0C),
    onSurface = Color(0xFFF5EFE6),
    surfaceVariant = Color(0xFF231F1B),
    onSurfaceVariant = Color(0xFFB3AAA0),
    surfaceContainerLowest = Color(0xFF221E1A),
    surfaceContainerLow = Color(0xFF191613),
    surfaceContainer = Color(0xFF28231E),
    surfaceContainerHigh = Color(0xFF332D27),
    surfaceContainerHighest = Color(0xFF403932),
    outline = Color(0xFF8C8277),
    outlineVariant = Color(0xFF3A342D),
    error = Color(0xFFEF6B6B),
    onError = Color(0xFF380909),
    errorContainer = Color(0xFF5C1919),
    onErrorContainer = Color(0xFFFCDADA),
)

internal val FolioSerifFontFamily = FontFamily(
    Font(R.font.folio_serif_regular, FontWeight.Normal),
    Font(R.font.folio_serif_bold, FontWeight.SemiBold),
    Font(R.font.folio_serif_bold, FontWeight.Bold),
)

internal val FolioSansFontFamily = FontFamily(
    Font(R.font.folio_sans_regular, FontWeight.Normal),
    Font(R.font.folio_sans_medium, FontWeight.Medium),
    Font(R.font.folio_sans_bold, FontWeight.SemiBold),
    Font(R.font.folio_sans_bold, FontWeight.Bold),
)

internal val FolioArabicFontFamily = FontFamily(
    Font(R.font.folio_arabic_regular, FontWeight.Normal),
    Font(R.font.folio_arabic_medium, FontWeight.Medium),
    Font(R.font.folio_arabic_medium, FontWeight.SemiBold),
    Font(R.font.folio_arabic_medium, FontWeight.Bold),
)

private fun buildFolioTypography(displayFamily: FontFamily, bodyFamily: FontFamily): Typography = Typography(
    displaySmall = TextStyle(
        fontFamily = displayFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = displayFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.3).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = displayFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = displayFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = bodyFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = bodyFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = bodyFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = bodyFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum",
    ),
    labelMedium = TextStyle(
        fontFamily = bodyFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontFamily = bodyFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontFeatureSettings = "tnum",
    ),
)

private val FolioTypography = buildFolioTypography(FolioSerifFontFamily, FolioSansFontFamily)
private val FolioArabicTypography = buildFolioTypography(FolioArabicFontFamily, FolioArabicFontFamily)

/** Calibrated motion tokens (4 core specs). */
object FolioMotion {
    val press: SpringSpec<Float> = spring(dampingRatio = 0.55f, stiffness = 1500f, visibilityThreshold = 0.001f)
    val snappyTile: SpringSpec<Float> = spring(dampingRatio = 0.80f, stiffness = 460f, visibilityThreshold = 0.001f)
    val pillLead: SpringSpec<Float> = spring(dampingRatio = 0.82f, stiffness = 900f, visibilityThreshold = 0.5f)
    val pillTrail: SpringSpec<Float> = spring(dampingRatio = 0.78f, stiffness = 360f, visibilityThreshold = 0.5f)
    val islandSize: SpringSpec<IntSize> = spring(dampingRatio = 0.72f, stiffness = 520f, visibilityThreshold = IntSize(1, 1))
    val morphOpen: SpringSpec<Float> = spring(dampingRatio = 0.80f, stiffness = 480f, visibilityThreshold = 0.001f)
    val morphClose: SpringSpec<Float> = spring(dampingRatio = 1.00f, stiffness = 900f, visibilityThreshold = 0.001f)
    val placement: SpringSpec<IntOffset> = spring(dampingRatio = 0.82f, stiffness = 380f, visibilityThreshold = IntOffset(1, 1))
    val headerSnap: SpringSpec<Float> = spring(dampingRatio = 0.90f, stiffness = 400f)
    val headerDissolve: SpringSpec<Float> = spring(dampingRatio = 0.95f, stiffness = 273f, visibilityThreshold = 0.001f)
    val sheetOpen: SpringSpec<Float> = spring(dampingRatio = 0.95f, stiffness = 240f, visibilityThreshold = 0.0005f)
    val sheetClose: SpringSpec<Float> = spring(dampingRatio = 1.00f, stiffness = 240f, visibilityThreshold = 0.0005f)
    val handleBend: SpringSpec<Float> = spring(dampingRatio = 0.82f, stiffness = 420f, visibilityThreshold = 0.001f)
    val settle: SpringSpec<Float> = spring(dampingRatio = 0.90f, stiffness = 340f)
    val closeEase: TweenSpec<Float> = tween(
        durationMillis = 560,
        easing = CubicBezierEasing(0.40f, 0.00f, 0.10f, 1.00f),
    )

    fun rubberBand(over: Float, reach: Float): Float {
        if (over == 0f || reach <= 0f) return 0f
        val d = abs(over)
        return sign(over) * (1f - 1f / (d * 0.55f / reach + 1f)) * reach
    }
}

class FolioFeedback(
    private val haptics: PuzzleHapticsEngine?,
    private val sound: PuzzleSoundEngine?,
    hapticsEnabled: Boolean,
    val soundEnabled: Boolean,
) {
    private val requestedHaptics = hapticsEnabled
    val hapticsEnabled: Boolean get() = requestedHaptics && haptics?.powerSaving == false

    internal fun refreshSystemFeedback(powerSaving: Boolean) {
        haptics?.powerSaving = powerSaving
        sound?.refreshRingerMode()
    }

    fun keyDown(view: View) {
        haptics?.playDragTick(view, hapticsEnabled)
        sound?.playKeyDown(soundEnabled)
    }

    fun keyUp() {
        sound?.playKeyUp(soundEnabled)
    }

    fun toggle(view: View, on: Boolean) {
        haptics?.playSecondaryMark(view, hapticsEnabled)
        sound?.playSwitchToggle(soundEnabled, on)
    }

    fun fidget(view: View) {
        haptics?.playDragTick(view, hapticsEnabled)
        sound?.playKeyUp(soundEnabled)
    }

    companion object {
        val Silent = FolioFeedback(null, null, false, false)
    }
}

val LocalFolioFeedback = staticCompositionLocalOf { FolioFeedback.Silent }
val LocalReducedMotion = staticCompositionLocalOf { false }
val LocalIsDark = staticCompositionLocalOf { false }
val LocalDarkFraction = staticCompositionLocalOf<State<Float>> { mutableStateOf(0f) }
val LocalBoardTypefaces = staticCompositionLocalOf<Pair<Typeface, Typeface>?> { null }

enum class ThemeMode { LIGHT, SYSTEM, DARK }

@Composable
private fun rememberReducedMotion(requested: Boolean): State<Boolean> {
    if (requested) return remember { mutableStateOf(true) }
    val resolver = LocalContext.current.contentResolver
    val key = Settings.Global.ANIMATOR_DURATION_SCALE
    fun readSetting() = runCatching { Settings.Global.getFloat(resolver, key, 1f) == 0f }.getOrDefault(false)
    val disabled = remember(resolver) { mutableStateOf(readSetting()) }
    LifecycleStartEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                disabled.value = readSetting()
            }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(key), false, observer)
        // The user may have changed the setting while the activity was stopped.
        disabled.value = readSetting()
        onStopOrDispose { resolver.unregisterContentObserver(observer) }
    }
    return disabled
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogicFolioTheme(
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    reducedMotion: Boolean,
    feedback: FolioFeedback = FolioFeedback.Silent,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val motion = rememberReducedMotion(reducedMotion)
    val effectiveReducedMotion = motion.value

    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val lightScheme = remember(dynamicColor, context) {
        if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dynamicLightColorScheme(context)
        } else PaperLightScheme
    }
    val darkScheme = remember(dynamicColor, context) {
        if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dynamicDarkColorScheme(context)
        } else SlateDarkScheme
    }

    val darkFractionState = animateFloatAsState(
        targetValue = if (isDark) 1f else 0f,
        animationSpec = if (effectiveReducedMotion) snap() else tween(durationMillis = 280),
        label = "themeFraction",
    )
    val darkFraction = darkFractionState.value
    val scheme = remember(lightScheme, darkScheme, darkFraction) {
        lerpFullColorScheme(lightScheme, darkScheme, darkFraction)
    }

    val powerSaving = rememberPowerSaveMode(feedback)
    val lightRig = rememberGyroLightRig(motion, powerSaving)
    val locale = LocalConfiguration.current.locales.get(0)
    val typography = if (locale?.language == "ar") FolioArabicTypography else FolioTypography

    val boardTypefacesState = remember { mutableStateOf<Pair<Typeface, Typeface>?>(null) }
    LaunchedEffect(context) {
        if (boardTypefacesState.value == null) {
            val loaded = withContext(Dispatchers.IO) {
                val bold = runCatching { ResourcesCompat.getFont(context, R.font.folio_sans_bold) }.getOrNull()
                val medium = runCatching { ResourcesCompat.getFont(context, R.font.folio_sans_medium) }.getOrNull()
                if (bold != null && medium != null) bold to medium else null
            }
            if (loaded != null) boardTypefacesState.value = loaded
        }
    }

    CompositionLocalProvider(
        LocalReducedMotion provides effectiveReducedMotion,
        LocalFolioFeedback provides feedback,
        LocalIsDark provides (darkFraction >= 0.5f),
        LocalDarkFraction provides darkFractionState,
        LocalLightRig provides lightRig,
        LocalBoardTypefaces provides boardTypefacesState.value,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = typography,
            shapes = FolioShapes.materialShapes,
        ) {
            CompositionLocalProvider(
                LocalIndication provides PressScale,
                LocalRippleConfiguration provides null,
                content = content,
            )
        }
    }
}
