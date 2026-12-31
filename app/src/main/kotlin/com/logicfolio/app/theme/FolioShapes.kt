package com.logicfolio.app.theme

import android.os.Build
import android.view.RoundedCorner
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.core.view.doOnPreDraw

object FolioShapes {
    val xs = RoundedCornerShape(8.dp)
    val sm = RoundedCornerShape(12.dp)
    val md = RoundedCornerShape(16.dp)
    val lg = RoundedCornerShape(24.dp)
    val xl = RoundedCornerShape(28.dp)

    // Extend the lower arc past the layer bounds: flat at the navigation bar, one simple outline.
    val sheetTop = object : Shape {
        override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
            val r = minOf(with(density) { 28.dp.toPx() }, size.width / 2f, size.height)
            return Outline.Rounded(RoundRect(0f, 0f, size.width, size.height + r, CornerRadius(r)))
        }
    }

    val materialShapes = Shapes(extraSmall = xs, small = sm, medium = md, large = lg, extraLarge = xl)
}

/** A single round rect stays on the fast path even on displays with asymmetric corners. */
internal class BackdropCorners(display: IntArray, target: Float) {
    private val start = display.maxOrNull()?.toFloat() ?: 0f
    private val shapes = Array(57) { RoundedCornerShape(lerp(start, target, it / 56f)) }

    fun at(progress: Float) = shapes[(progress.coerceIn(0f, 1f) * 56f + 0.5f).toInt()]
}

@Composable
internal fun rememberBackdropCorners(): BackdropCorners {
    val view = LocalView.current
    val config = LocalConfiguration.current
    val target = with(LocalDensity.current) { 28.dp.toPx() }
    val initial = remember(view, config) { mutableStateOf(view.rootWindowInsets) }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && initial.value == null) {
        DisposableEffect(view, initial) {
            val listener = view.doOnPreDraw { initial.value = it.rootWindowInsets }
            onDispose { listener.removeListener() }
        }
    }
    val insets = initial.value
    return remember(insets, target) {
        val radii = IntArray(4)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            radii[0] = insets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0
            radii[1] = insets?.getRoundedCorner(RoundedCorner.POSITION_TOP_RIGHT)?.radius ?: 0
            radii[2] = insets?.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius ?: 0
            radii[3] = insets?.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0
        }
        BackdropCorners(radii, target)
    }
}
