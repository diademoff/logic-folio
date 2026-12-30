package com.logicfolio.app

import android.content.res.Configuration
import android.os.Bundle
import android.os.LocaleList
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import com.logicfolio.app.audio.PuzzleSoundEngine
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.theme.FolioFeedback
import com.logicfolio.app.theme.LogicFolioTheme
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.app.ui.GalleryScreen
import com.logicfolio.app.ui.PlayScreen
import com.logicfolio.app.ui.TutorialScreen
import com.logicfolio.showcase.ShowcaseGame
import com.logicfolio.showcase.ShowcaseRegistry
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

internal sealed interface Route {
    data object Gallery : Route
    data class Play(val game: ShowcaseGame, val dailyDate: String? = null) : Route
    data class Tutorial(val game: ShowcaseGame, val origin: Play? = null) : Route

    fun back(): Route = if (this is Tutorial && origin != null) origin else Gallery

    companion object {
        val saver = listSaver<Route, String>(
            save = { route ->
                when (route) {
                    Gallery -> listOf("gallery")
                    is Play -> listOf("play", route.game.backendName, route.dailyDate.orEmpty())
                    is Tutorial -> listOf(
                        "tutorial", route.game.backendName, route.origin?.dailyDate.orEmpty(),
                        if (route.origin == null) "gallery" else "play",
                    )
                }
            },
            restore = { fields ->
                val game = fields.getOrNull(1)?.let(ShowcaseRegistry::byBackend)
                if (game == null) Gallery else {
                    val play = Play(game, fields.getOrNull(2)?.ifBlank { null })
                    if (fields.first() == "tutorial") Tutorial(game, play.takeIf { fields.getOrNull(3) == "play" })
                    else play
                }
            },
        )
    }
}

class MainActivity : ComponentActivity() {

    private lateinit var storage: FolioStorage
    private lateinit var haptics: PuzzleHapticsEngine
    private lateinit var sound: PuzzleSoundEngine
    private val initScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        storage = FolioStorage(applicationContext)
        haptics = PuzzleHapticsEngine(applicationContext)
        sound = PuzzleSoundEngine(applicationContext)
        initScope.launch {
            haptics.warmUpOffMainThread()
            sound.warmUpOffMainThread()
        }

        setContent {
            val settings = storage.settings
            val isDark = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            var route by rememberSaveable(stateSaver = Route.saver) { mutableStateOf<Route>(Route.Gallery) }
            val feedback = remember(settings.hapticsEnabled, settings.soundEnabled) {
                FolioFeedback(haptics, sound, settings.hapticsEnabled, settings.soundEnabled)
            }

            LocalizedContextProvider(localeTag = settings.localeTag) {
                LogicFolioTheme(
                    themeMode = settings.themeMode,
                    dynamicColor = settings.dynamicColor,
                    reducedMotion = settings.reducedMotion,
                    feedback = feedback,
                ) {
                    val view = LocalView.current
                    val bgArgb = MaterialTheme.colorScheme.background.toArgb()
                    SideEffect {
                        window.decorView.setBackgroundColor(bgArgb)
                        val insets = WindowCompat.getInsetsController(window, view)
                        insets.isAppearanceLightStatusBars = !isDark
                        insets.isAppearanceLightNavigationBars = !isDark
                    }

                    BackHandler(enabled = route !is Route.Gallery) {
                        route = route.back()
                    }

                    AnimatedContent(
                        targetState = route,
                        transitionSpec = {
                            if (settings.reducedMotion) {
                                fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                            } else {
                                (fadeIn(tween(220)) + scaleIn(initialScale = 0.96f, animationSpec = tween(240)))
                                    .togetherWith(fadeOut(tween(160)))
                            }
                        },
                        label = "routeTransition",
                    ) { r ->
                        // An outgoing screen can still receive a release before the next frame.
                        fun navigate(next: Route) {
                            if (route == r) route = next
                        }

                        when (r) {
                            Route.Gallery -> GalleryScreen(
                                storage = storage,
                                onOpenGame = { game, daily ->
                                    navigate(Route.Play(game, if (daily) LocalDate.now().toString() else null))
                                },
                                onOpenTutorial = { game -> navigate(Route.Tutorial(game)) },
                            )
                            is Route.Play -> PlayScreen(
                                showcase = r.game,
                                startDailyDate = r.dailyDate,
                                isDark = isDark,
                                storage = storage,
                                haptics = haptics,
                                sound = sound,
                                onBack = { navigate(Route.Gallery) },
                                onOpenTutorial = { date -> navigate(Route.Tutorial(r.game, r.copy(dailyDate = date))) },
                                isCurrent = { route == r },
                            )
                            is Route.Tutorial -> TutorialScreen(
                                showcase = r.game,
                                isDark = isDark,
                                storage = storage,
                                haptics = haptics,
                                sound = sound,
                                onBack = { navigate(r.back()) },
                                onStartPlaying = { navigate(r.origin ?: Route.Play(r.game)) },
                                isCurrent = { route == r },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        initScope.cancel()
        sound.release()
        super.onDestroy()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val currentDisplay = window.decorView.display ?: return

        val cur = currentDisplay.mode
        val best = currentDisplay.supportedModes
            .filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
            .maxByOrNull { it.refreshRate }
            ?: return

        if (best.modeId != cur.modeId) {
            val attrs = window.attributes
            attrs.preferredDisplayModeId = best.modeId
            window.attributes = attrs
        }
    }
}

@Composable
internal fun LocalizedContextProvider(
    localeTag: String,
    content: @Composable () -> Unit,
) {
    val baseContext = LocalContext.current
    val baseConfig = LocalConfiguration.current
    val locale = remember(localeTag) { localeTag.takeIf { it.isNotBlank() }?.let(Locale::forLanguageTag) }
    val localizedConfig = remember(baseConfig, locale) {
        if (locale == null) baseConfig else Configuration(baseConfig).apply {
            setLocales(LocaleList(locale))
            setLayoutDirection(locale)
        }
    }
    val localizedContext = remember(baseContext, localizedConfig, locale) {
        if (locale == null) baseContext else baseContext.createConfigurationContext(localizedConfig)
    }
    val layoutDirection = when {
        locale == null -> LocalLayoutDirection.current
        localizedConfig.layoutDirection == View.LAYOUT_DIRECTION_RTL -> LayoutDirection.Rtl
        else -> LayoutDirection.Ltr
    }
    // Keep the content in the same composition when switching to or from the system language.
    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedConfig,
        LocalLayoutDirection provides layoutDirection,
        // Dialogs install a window context of their own. Keep their strings in the app language.
        LocalResources provides localizedContext.resources,
        content = content,
    )
}
