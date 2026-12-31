package com.logicfolio.app.theme

import android.os.Build
import android.view.RoundedCorner
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateOf
import androidx.core.view.doOnPreDraw
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.util.lerp
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Continuous G2 superellipse corner shape (exponent n = 4) matching the AGSL keycap SDF
 * (`sdSquircleBox`) so vector surfaces, cards, pills, and hardware-shaded keycaps share
 * one unified corner contour with zero curvature jump at straight-edge joins.
 */
@Immutable
class SmoothSquircleShape(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
) : CornerBasedShape(topStart, topEnd, bottomEnd, bottomStart) {

    constructor(cornerRadius: Dp) : this(
        topStart = CornerSize(cornerRadius),
        topEnd = CornerSize(cornerRadius),
        bottomEnd = CornerSize(cornerRadius),
        bottomStart = CornerSize(cornerRadius),
    )

    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline {
        val tl = if (layoutDirection == LayoutDirection.Ltr) topStart else topEnd
        val tr = if (layoutDirection == LayoutDirection.Ltr) topEnd else topStart
        val br = if (layoutDirection == LayoutDirection.Ltr) bottomEnd else bottomStart
        val bl = if (layoutDirection == LayoutDirection.Ltr) bottomStart else bottomEnd
        if (!supportsGenericPathHitTest) {
            return Outline.Rounded(
                RoundRect(
                    left = 0f,
                    top = 0f,
                    right = size.width,
                    bottom = size.height,
                    topLeftCornerRadius = CornerRadius(tl, tl),
                    topRightCornerRadius = CornerRadius(tr, tr),
                    bottomRightCornerRadius = CornerRadius(br, br),
                    bottomLeftCornerRadius = CornerRadius(bl, bl),
                ),
            )
        }
        return cachedSquircleOutline(size.width, size.height, tl, tr, br, bl)
    }

    override fun copy(
        topStart: CornerSize,
        topEnd: CornerSize,
        bottomEnd: CornerSize,
        bottomStart: CornerSize,
    ): SmoothSquircleShape = SmoothSquircleShape(topStart, topEnd, bottomEnd, bottomStart)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SmoothSquircleShape) return false
        return topStart == other.topStart && topEnd == other.topEnd &&
            bottomEnd == other.bottomEnd && bottomStart == other.bottomStart
    }

    override fun hashCode(): Int {
        var result = topStart.hashCode()
        result = 31 * result + topEnd.hashCode()
        result = 31 * result + bottomEnd.hashCode()
        result = 31 * result + bottomStart.hashCode()
        return result
    }
}

private val supportsGenericPathHitTest: Boolean by lazy {
    val a = android.graphics.Path().apply { addRect(0f, 0f, 10f, 10f, android.graphics.Path.Direction.CW) }
    val b = android.graphics.Path().apply { addRect(2f, 2f, 8f, 8f, android.graphics.Path.Direction.CW) }
    val out = android.graphics.Path()
    out.op(a, b, android.graphics.Path.Op.INTERSECT)
    !out.isEmpty
}

private val outlineCacheLock = Any()
private data class SquircleOutlineKey(val w: Int, val h: Int, val tl: Int, val tr: Int, val br: Int, val bl: Int)
private val outlineCache = object : LinkedHashMap<SquircleOutlineKey, Outline.Generic>(32, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<SquircleOutlineKey, Outline.Generic>?): Boolean = size > 48
}

private fun cachedSquircleOutline(w: Float, h: Float, tl: Float, tr: Float, br: Float, bl: Float): Outline.Generic {
    val key = SquircleOutlineKey(
        (w * 2f).toInt(), (h * 2f).toInt(),
        (tl * 2f).toInt(), (tr * 2f).toInt(), (br * 2f).toInt(), (bl * 2f).toInt(),
    )
    synchronized(outlineCacheLock) {
        outlineCache[key]?.let { return it }
        val built = Outline.Generic(buildSquirclePath(w, h, tl, tr, br, bl))
        outlineCache[key] = built
        return built
    }
}

private const val CORNER_STEPS = 10
private val UNIT_COS_SQRT = FloatArray(CORNER_STEPS + 1) { i ->
    val t = (i.toDouble() / CORNER_STEPS) * (PI * 0.5)
    sqrt(cos(t).coerceAtLeast(0.0)).toFloat()
}
private val UNIT_SIN_SQRT = FloatArray(CORNER_STEPS + 1) { i ->
    val t = (i.toDouble() / CORNER_STEPS) * (PI * 0.5)
    sqrt(sin(t).coerceAtLeast(0.0)).toFloat()
}

internal fun buildSquirclePath(
    width: Float,
    height: Float,
    topRadius: Float,
    bottomRadius: Float,
    dst: Path = Path(),
): Path = buildSquirclePath(width, height, topRadius, topRadius, bottomRadius, bottomRadius, dst)

/**
 * Traces the exact superellipse boundary `(u/r)^4 + (v/r)^4 = 1` using the parametric form
 * `(sqrt(cos t), sqrt(sin t))`. Reused by `SmoothSquircleShape` and fallback ceramic drawing.
 */
internal fun buildSquirclePath(
    width: Float,
    height: Float,
    topLeft: Float,
    topRight: Float,
    bottomRight: Float,
    bottomLeft: Float,
    dst: Path = Path(),
): Path {
    dst.reset()
    val w = width.coerceAtLeast(1f)
    val h = height.coerceAtLeast(1f)
    val maxR = min(w, h) * 0.5f
    val tl = topLeft.coerceIn(0f, maxR)
    val tr = topRight.coerceIn(0f, maxR)
    val br = bottomRight.coerceIn(0f, maxR)
    val bl = bottomLeft.coerceIn(0f, maxR)

    dst.moveTo(tl, 0f)
    dst.lineTo(w - tr, 0f)

    if (tr > 0.5f) {
        val cx = w - tr
        val cy = tr
        for (i in CORNER_STEPS - 1 downTo 0) {
            dst.lineTo(cx + tr * UNIT_COS_SQRT[i], cy - tr * UNIT_SIN_SQRT[i])
        }
    }

    dst.lineTo(w, h - br)

    if (br > 0.5f) {
        val cx = w - br
        val cy = h - br
        for (i in 1..CORNER_STEPS) {
            dst.lineTo(cx + br * UNIT_COS_SQRT[i], cy + br * UNIT_SIN_SQRT[i])
        }
    }

    dst.lineTo(bl, h)

    if (bl > 0.5f) {
        val cx = bl
        val cy = h - bl
        for (i in CORNER_STEPS - 1 downTo 0) {
            dst.lineTo(cx - bl * UNIT_COS_SQRT[i], cy + bl * UNIT_SIN_SQRT[i])
        }
    }

    dst.lineTo(0f, tl)

    if (tl > 0.5f) {
        val cx = tl
        val cy = tl
        for (i in 1..CORNER_STEPS) {
            dst.lineTo(cx - tl * UNIT_COS_SQRT[i], cy - tl * UNIT_SIN_SQRT[i])
        }
    }

    dst.close()
    return dst
}

/** Unified G2 squircle corner scale across the app (xs=8, sm=12, md=16, lg=20, xl=28 dp). */
object FolioShapes {
    val xs: SmoothSquircleShape = SmoothSquircleShape(8.dp)
    val sm: SmoothSquircleShape = SmoothSquircleShape(12.dp)
    val md: SmoothSquircleShape = SmoothSquircleShape(16.dp)
    val lg: SmoothSquircleShape = SmoothSquircleShape(20.dp)
    val xl: SmoothSquircleShape = SmoothSquircleShape(28.dp)
    val sheetTop: SmoothSquircleShape = xl.copy(bottomStart = ZeroCornerSize, bottomEnd = ZeroCornerSize)

    fun canonicalRadius(radius: Dp): Dp = when {
        radius <= 9.dp -> 8.dp
        radius <= 14.dp -> 12.dp
        radius <= 18.dp -> 16.dp
        radius <= 24.dp -> 20.dp
        else -> 28.dp
    }

    fun byRadius(radius: Dp): SmoothSquircleShape = when {
        radius <= 9.dp -> xs
        radius <= 14.dp -> sm
        radius <= 18.dp -> md
        radius <= 24.dp -> lg
        else -> xl
    }

    val materialShapes: Shapes = Shapes(
        extraSmall = xs,
        small = sm,
        medium = md,
        large = lg,
        extraLarge = xl,
    )
}

/** Pixel radii are physical, so they must not swap when the language changes. */
internal class BackdropCorners(display: IntArray, target: Float) {
    private val shapes = Array(57) { i ->
        val t = i / 56f
        AbsoluteRoundedCornerShape(
            lerp(display[0].toFloat(), target, t),
            lerp(display[1].toFloat(), target, t),
            lerp(display[2].toFloat(), target, t),
            lerp(display[3].toFloat(), target, t),
        )
    }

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
