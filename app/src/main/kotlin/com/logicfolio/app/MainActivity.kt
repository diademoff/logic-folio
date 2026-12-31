package com.logicfolio.app

import android.app.UiModeManager
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.view.View
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.logicfolio.app.audio.PuzzleSoundEngine
import com.logicfolio.app.haptics.PuzzleHapticsEngine
import com.logicfolio.app.storage.FolioStorage
import com.logicfolio.app.theme.FolioFeedback
import com.logicfolio.app.theme.FolioMotion
import com.logicfolio.app.theme.LocalReducedMotion
import com.logicfolio.app.theme.LogicFolioTheme
import com.logicfolio.app.theme.ThemeMode
import com.logicfolio.app.theme.rememberBackdropCorners
import com.logicfolio.app.ui.FolioSheetHost
import com.logicfolio.app.ui.GalleryScreen
import com.logicfolio.app.ui.GlassTierOverride
import com.logicfolio.app.ui.LocalAnimatedVisibilityScope
import com.logicfolio.app.ui.LocalGlassTierOverride
import com.logicfolio.app.ui.LocalSharedTransitionScope
import com.logicfolio.app.ui.PlayScreen
import com.logicfolio.app.ui.TutorialScreen
import com.logicfolio.app.ui.rememberAdaptiveGlassTier
import com.logicfolio.app.ui.playMotionRate
import com.logicfolio.showcase.ShowcaseGame
import com.logicfolio.showcase.ShowcaseRegistry
import java.time.LocalDate
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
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

// Keep the departing screen visible while disabling its controls and accessibility nodes.
private val outgoingScreen = Modifier
    .clearAndSetSemantics {}
    .pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val changes = awaitPointerEvent(PointerEventPass.Initial).changes
                for (i in changes.indices) changes[i].consume()
            }
        }
    }

class MainActivity : ComponentActivity() {

    private lateinit var storage: FolioStorage
    private lateinit var haptics: PuzzleHapticsEngine
    private lateinit var sound: PuzzleSoundEngine
    private val initScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @OptIn(ExperimentalSharedTransitionApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        applyStartingWindowTheme(FolioStorage.peekThemeMode(applicationContext))
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        storage = FolioStorage(applicationContext)
        haptics = PuzzleHapticsEngine(applicationContext)
        sound = PuzzleSoundEngine(applicationContext)
        initScope.launch {
            haptics.warmUpOffMainThread()
            sound.warmUpOffMainThread()
        }

        val tierOverride = resolveLaunchGlassOverride()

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
                CompositionLocalProvider(LocalGlassTierOverride provides rememberAdaptiveGlassTier(window, tierOverride)) {
                LogicFolioTheme(
                    themeMode = settings.themeMode,
                    dynamicColor = settings.dynamicColor,
                    reducedMotion = settings.reducedMotion,
                    feedback = feedback,
                ) {
                    val view = LocalView.current
                    val effectiveReducedMotion = LocalReducedMotion.current
                    val bgArgb = MaterialTheme.colorScheme.background.toArgb()
                    LaunchedEffect(view, bgArgb, isDark) {
                        window.decorView.setBackgroundColor(bgArgb)
                        val insets = WindowCompat.getInsetsController(window, view)
                        val lightBars = !isDark
                        insets.isAppearanceLightStatusBars = lightBars
                        insets.isAppearanceLightNavigationBars = lightBars
                    }
                    LaunchedEffect(settings.themeMode) {
                        syncApplicationNightMode(settings.themeMode)
                    }

                    val backProgress = remember { Animatable(0f) }
                    var backEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
                    var committedBackProgress by remember { mutableFloatStateOf(0f) }
                    var committedBackEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
                    var predicting by remember { mutableStateOf(false) }
                    PredictiveBackHandler(enabled = route !is Route.Gallery) { progressFlow ->
                        predicting = true
                        try {
                            progressFlow.collect { event ->
                                backEdge = event.swipeEdge
                                if (!effectiveReducedMotion) {
                                    backProgress.snapTo(event.progress.coerceIn(0f, 1f))
                                }
                            }
                            committedBackProgress = if (effectiveReducedMotion) 0f else backProgress.value
                            committedBackEdge = backEdge
                            route = route.back()
                            backProgress.snapTo(0f)
                        } catch (_: CancellationException) {
                            if (effectiveReducedMotion) backProgress.snapTo(0f)
                            else backProgress.animateTo(0f, FolioMotion.settle)
                        } finally {
                            predicting = false
                        }
                    }

                    val corners = rememberBackdropCorners()
                    val galleryState = rememberSaveableStateHolder()
                    val galleryGridState = rememberLazyGridState()
                    FolioSheetHost {
                    SharedTransitionLayout {
                    AnimatedContent(
                        targetState = route,
                        transitionSpec = {
                            if (effectiveReducedMotion) {
                                fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                            } else if (initialState is Route.Play && targetState is Route.Gallery) {
                                val ease = FolioMotion.closeEase
                                val reveal = fadeIn(tween(240)) + scaleIn(ease, initialScale = 1.02f)
                                val leave = scaleOut(ease, targetScale = 0.94f) +
                                    fadeOut(tween(440, delayMillis = 120, easing = ease.easing))
                                (reveal togetherWith leave).apply { targetContentZIndex = -1f }
                            } else {
                                val alphaSpring = spring<Float>(dampingRatio = 1.0f, stiffness = 750f)
                                val spatialSpring = spring<Float>(dampingRatio = 0.92f, stiffness = 580f)
                                val entering = targetState !is Route.Gallery
                                val enter = fadeIn(alphaSpring) + scaleIn(
                                    initialScale = if (entering) 0.96f else 1.02f,
                                    animationSpec = spatialSpring,
                                )
                                val exit = fadeOut(alphaSpring) + scaleOut(
                                    targetScale = if (entering) 0.985f else 0.94f,
                                    animationSpec = spatialSpring,
                                )
                                enter togetherWith exit
                            }
                        },
                        label = "routeTransition",
                    ) { r ->
                        // An outgoing screen can still receive a release before the next frame.
                        fun navigate(next: Route) {
                            if (route == r) {
                                committedBackProgress = 0f
                                route = next
                            }
                        }

                        CompositionLocalProvider(
                            LocalSharedTransitionScope provides this@SharedTransitionLayout,
                            LocalAnimatedVisibilityScope provides this@AnimatedContent,
                        ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .playMotionRate(!effectiveReducedMotion && (transition.isRunning || predicting))
                                .then(if (r == route) Modifier else outgoingScreen)
                                .graphicsLayer {
                                    val isCurrentRoute = r == route
                                    val p = when {
                                        r is Route.Gallery || effectiveReducedMotion -> 0f
                                        isCurrentRoute -> backProgress.value
                                        else -> committedBackProgress
                                    }
                                    if (p > 0f) {
                                        shape = corners.at(p)
                                        clip = true
                                        val s = 1f - 0.10f * p
                                        scaleX = s
                                        scaleY = s
                                        val edge = if (isCurrentRoute) backEdge else committedBackEdge
                                        val dir = if (edge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                                        translationX = dir * 8.dp.toPx() * p
                                    }
                                },
                        ) {
                            when (r) {
                                Route.Gallery -> galleryState.SaveableStateProvider("gallery") {
                                    GalleryScreen(
                                        storage = storage,
                                        onOpenGame = { game, daily ->
                                            navigate(Route.Play(game, if (daily) LocalDate.now().toString() else null))
                                        },
                                        onOpenTutorial = { game -> navigate(Route.Tutorial(game)) },
                                        gridState = galleryGridState,
                                    )
                                }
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

    private fun resolveLaunchGlassOverride(): GlassTierOverride {
        val allowOverride = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && applicationInfo.isProfileableByShell)
        if (!allowOverride) return GlassTierOverride.AUTO
        val raw = intent?.getStringExtra("glassTierOverride") ?: return GlassTierOverride.AUTO
        return runCatching { GlassTierOverride.valueOf(raw.uppercase(Locale.US)) }
            .getOrDefault(GlassTierOverride.AUTO)
    }

    private fun applyStartingWindowTheme(mode: ThemeMode) {
        when (mode) {
            ThemeMode.LIGHT -> setTheme(R.style.Theme_LogicFolio_Light)
            ThemeMode.DARK -> setTheme(R.style.Theme_LogicFolio_Dark)
            ThemeMode.SYSTEM -> Unit
        }
    }

    private fun syncApplicationNightMode(mode: ThemeMode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val manager = getSystemService(UiModeManager::class.java) ?: return
        val target = when (mode) {
            ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
            ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
            ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
        }
        runCatching { manager.setApplicationNightMode(target) }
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
        // Keep sheet content in the app language even when the device uses another locale.
        LocalResources provides localizedContext.resources,
        content = content,
    )
}
