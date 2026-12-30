package com.logicfolio.app.board

import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.logicfolio.app.R
import com.logicfolio.showcase.GestureCoach
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import name.boyle.chris.sgtpuzzles.engine.KeyRequest
import name.boyle.chris.sgtpuzzles.engine.SpokenBoard
import name.boyle.chris.sgtpuzzles.engine.SpokenUnit

@Immutable
internal data class TouchRipple(
    val x: Float,
    val y: Float,
    val createdAtMs: Long,
    val radius: Float,
)

private const val WIN_SPARK_MS = 950L

private val UnitEffectKind.durationMs: Long
    get() = when (this) {
        UnitEffectKind.POP -> 360L
        UnitEffectKind.CONFLICT -> 420L
        UnitEffectKind.WIN_WAVE -> 540L
    }

internal val UnitVisualEffect.endTimeMs: Long
    get() {
        val duration = startDelayMs + kind.durationMs
        return createdAtMs + if (kind == UnitEffectKind.WIN_WAVE) maxOf(duration, WIN_SPARK_MS) else duration
    }

internal class OverlayDrawCache(
    val strokeWidth: Float,
    val cornerRadius: Float,
) {
    val corner = CornerRadius(cornerRadius, cornerRadius)
    val ringStroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    val arcStroke = Stroke(width = strokeWidth * 1.6f, cap = StrokeCap.Round)
    val coachRingStroke = Stroke(width = strokeWidth * 1.4f, cap = StrokeCap.Round)
    val coachArcStroke = Stroke(width = strokeWidth * 2f, cap = StrokeCap.Round)
    val coachDash = PathEffect.dashPathEffect(floatArrayOf(strokeWidth * 3f, strokeWidth * 2.5f), 0f)
}

/**
 * Draws true tile-level spring animations by lifting the updated tile sub-rect out of
 * [bmp] with damped spring scale overshoot (POP / WIN_WAVE) or damped shake (CONFLICT),
 * accompanied by crisp accent rings and subtle ink glow. Zero allocations per frame.
 */
internal fun DrawScope.drawUnitEffects(
    bmp: ImageBitmap?,
    boardW: Int,
    boardH: Int,
    effects: List<UnitVisualEffect>,
    nowMs: Long,
    accent: Color,
    error: Color,
    cache: OverlayDrawCache,
) {
    if (effects.isEmpty() || boardW <= 0 || boardH <= 0) return
    val corner = cache.corner
    val ringStroke = cache.ringStroke
    val strokeWidth = cache.strokeWidth
    val bmpW = bmp?.width ?: boardW
    val bmpH = bmp?.height ?: boardH
    var hasWinWave = false
    var winOriginMs = Long.MAX_VALUE

    for (eff in effects) {
        if (eff.kind == UnitEffectKind.WIN_WAVE) {
            hasWinWave = true
            if (eff.createdAtMs < winOriginMs) winOriginMs = eff.createdAtMs
        }
        val elapsed = nowMs - eff.createdAtMs - eff.startDelayMs
        val duration = eff.kind.durationMs
        if (elapsed < 0L || elapsed >= duration) continue
        val t = elapsed.toFloat() / duration

        val sx = eff.left.coerceIn(0, bmpW - 1)
        val sy = eff.top.coerceIn(0, bmpH - 1)
        val sw = eff.width.coerceIn(1, bmpW - sx)
        val sh = eff.height.coerceIn(1, bmpH - sy)

        val scale = when (eff.kind) {
            UnitEffectKind.POP -> 1f + 0.16f * exp(-6.2f * t) * sin(t * 2.5f * PI.toFloat())
            UnitEffectKind.WIN_WAVE -> 1f + 0.18f * exp(-5.0f * t) * sin(t * 2.2f * PI.toFloat())
            UnitEffectKind.CONFLICT -> 1f + 0.04f * (1f - t)
        }.coerceIn(0.88f, 1.22f)

        val shakeX = if (eff.kind == UnitEffectKind.CONFLICT) {
            sin(t * 5f * PI.toFloat()) * (sw * 0.09f) * (1f - t)
        } else 0f

        val dstW = (sw * scale).roundToInt().coerceAtLeast(1)
        val dstH = (sh * scale).roundToInt().coerceAtLeast(1)
        val dstX = (sx + (sw - dstW) * 0.5f + shakeX).roundToInt()
        val dstY = (sy + (sh - dstH) * 0.5f).roundToInt()

        // Lift and spring-scale the real rendered tile pixels when a raster bitmap is active
        if (bmp != null) {
            drawImage(
                image = bmp,
                srcOffset = IntOffset(sx, sy),
                srcSize = IntSize(sw, sh),
                dstOffset = IntOffset(dstX, dstY),
                dstSize = IntSize(dstW, dstH),
                filterQuality = FilterQuality.High,
            )
        }

        val fade = (1f - t) * (1f - t)
        val color = if (eff.kind == UnitEffectKind.CONFLICT) error else accent
        drawRoundRect(
            color = color.copy(alpha = fade * 0.24f),
            topLeft = Offset(dstX.toFloat(), dstY.toFloat()),
            size = Size(dstW.toFloat(), dstH.toFloat()),
            cornerRadius = corner,
        )
        drawRoundRect(
            color = color.copy(alpha = fade * 0.90f),
            topLeft = Offset(dstX.toFloat(), dstY.toFloat()),
            size = Size(dstW.toFloat(), dstH.toFloat()),
            cornerRadius = corner,
            style = ringStroke,
        )

        if (eff.kind == UnitEffectKind.POP) {
            val expand = t * min(sw, sh) * 0.32f
            drawCircle(
                color = accent.copy(alpha = fade * 0.55f),
                radius = min(sw, sh) * 0.35f + expand,
                center = Offset(sx + sw * 0.5f, sy + sh * 0.5f),
                style = ringStroke,
            )
        }
    }

    if (hasWinWave && winOriginMs != Long.MAX_VALUE) {
        val elapsed = nowMs - winOriginMs
        if (elapsed in 0L..WIN_SPARK_MS) {
            val wt = elapsed.toFloat() / WIN_SPARK_MS
            val cx = bmpW * 0.5f
            val cy = bmpH * 0.5f
            val maxR = hypot(cx, cy) * 0.85f
            val alpha = (1f - wt) * (1f - wt) * 0.75f
            for (i in 0 until 12) {
                val angle = (i / 12f) * 2f * PI.toFloat() + wt * 0.4f
                val r0 = maxR * (0.25f + wt * 0.65f)
                val r1 = r0 + strokeWidth * 5f * (1f - wt * 0.5f)
                drawLine(
                    color = accent.copy(alpha = alpha),
                    start = Offset(cx + cos(angle) * r0, cy + sin(angle) * r0),
                    end = Offset(cx + cos(angle) * r1, cy + sin(angle) * r1),
                    strokeWidth = strokeWidth * 1.4f,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

internal fun DrawScope.drawTouchFeedback(
    ripples: List<TouchRipple>,
    longPressPos: Offset?,
    longPressProgress: Float,
    nowMs: Long,
    accent: Color,
    cache: OverlayDrawCache,
) {
    val ring = cache.ringStroke
    val strokeWidth = cache.strokeWidth
    for (r in ripples) {
        val elapsed = (nowMs - r.createdAtMs).toFloat()
        if (elapsed < 0f || elapsed > 340f) continue
        val t = elapsed / 340f
        val eased = 1f - (1f - t) * (1f - t)
        val alpha = (1f - t) * 0.55f
        drawCircle(
            color = accent.copy(alpha = alpha * 0.28f),
            radius = r.radius * (0.25f + 0.75f * eased),
            center = Offset(r.x, r.y),
        )
        drawCircle(
            color = accent.copy(alpha = alpha),
            radius = r.radius * (0.35f + 0.85f * eased),
            center = Offset(r.x, r.y),
            style = ring,
        )
    }

    if (longPressPos != null && longPressProgress > 0.35f) {
        val visibleFraction = ((longPressProgress - 0.35f) / 0.15f).coerceIn(0f, 1f)
        val radius = strokeWidth * 11f
        drawCircle(
            color = accent.copy(alpha = 0.16f * visibleFraction),
            radius = radius,
            center = longPressPos,
        )
        drawArc(
            color = accent.copy(alpha = 0.92f * visibleFraction),
            startAngle = -90f,
            sweepAngle = 360f * ((longPressProgress - 0.35f) / 0.65f).coerceIn(0f, 1f),
            useCenter = false,
            topLeft = Offset(longPressPos.x - radius, longPressPos.y - radius),
            size = Size(radius * 2f, radius * 2f),
            style = cache.arcStroke,
        )
    }
}

internal fun DrawScope.drawGestureCoach(
    coach: GestureCoach,
    spokenBoard: SpokenBoard,
    nowMs: Long,
    accent: Color,
    cache: OverlayDrawCache,
) {
    val cycle = ((nowMs % 1500L) / 1500f).coerceIn(0f, 1f)
    val pulse = 0.5f + 0.5f * sin(cycle * 2f * PI.toFloat())
    val strokeWidth = cache.strokeWidth
    val ring = cache.coachRingStroke

    when (coach) {
        is GestureCoach.Tap -> {
            val u = coach.target.resolve(spokenBoard) ?: return
            val cx = u.left + u.width * 0.5f
            val cy = u.top + u.height * 0.5f
            val baseR = max(min(u.width, u.height) * 0.28f, strokeWidth * 5f)
            drawCircle(accent.copy(alpha = (1f - cycle) * 0.7f), baseR * (0.8f + cycle * 1.1f), Offset(cx, cy), style = ring)
            drawCircle(accent.copy(alpha = 0.35f + pulse * 0.25f), baseR * 0.58f, Offset(cx, cy))
            drawCircle(accent, baseR * 0.28f, Offset(cx, cy))
        }
        is GestureCoach.TapEdge -> {
            val a = coach.from.resolve(spokenBoard) ?: return
            val b = coach.to.resolve(spokenBoard) ?: return
            val ax = a.left + a.width * 0.5f
            val ay = a.top + a.height * 0.5f
            val bx = b.left + b.width * 0.5f
            val by = b.top + b.height * 0.5f
            val mx = (ax + bx) * 0.5f
            val my = (ay + by) * 0.5f
            val verticalEdge = kotlin.math.abs(ax - bx) > kotlin.math.abs(ay - by)
            val halfLen = min(a.width, a.height) * 0.44f
            if (verticalEdge) {
                drawLine(accent, Offset(mx, my - halfLen), Offset(mx, my + halfLen), strokeWidth * 2.4f, StrokeCap.Round)
            } else {
                drawLine(accent, Offset(mx - halfLen, my), Offset(mx + halfLen, my), strokeWidth * 2.4f, StrokeCap.Round)
            }
            val baseR = max(min(a.width, a.height) * 0.24f, strokeWidth * 5f)
            drawCircle(accent.copy(alpha = (1f - cycle) * 0.75f), baseR * (0.7f + cycle * 1.1f), Offset(mx, my), style = ring)
            drawCircle(accent, baseR * 0.32f, Offset(mx, my))
        }
        is GestureCoach.LongPress -> {
            val u = coach.target.resolve(spokenBoard) ?: return
            val cx = u.left + u.width * 0.5f
            val cy = u.top + u.height * 0.5f
            val r = max(min(u.width, u.height) * 0.36f, strokeWidth * 7f)
            val holdSweep = (cycle * 1.25f).coerceAtMost(1f) * 360f
            drawCircle(accent.copy(alpha = 0.20f), r, Offset(cx, cy))
            drawArc(
                color = accent,
                startAngle = -90f,
                sweepAngle = holdSweep,
                useCenter = false,
                topLeft = Offset(cx - r, cy - r),
                size = Size(r * 2f, r * 2f),
                style = cache.coachArcStroke,
            )
            drawCircle(accent.copy(alpha = 0.85f), r * 0.26f, Offset(cx, cy))
        }
        is GestureCoach.Drag -> {
            val a = coach.from.resolve(spokenBoard) ?: return
            val b = coach.to.resolve(spokenBoard) ?: return
            val start = Offset(a.left + a.width * 0.5f, a.top + a.height * 0.5f)
            val end = Offset(b.left + b.width * 0.5f, b.top + b.height * 0.5f)
            drawLine(accent.copy(alpha = 0.65f), start, end, strokeWidth * 1.6f, StrokeCap.Round, cache.coachDash)
            val eased = cycle * cycle * (3f - 2f * cycle)
            val pos = Offset(start.x + (end.x - start.x) * eased, start.y + (end.y - start.y) * eased)
            val r = max(min(a.width, a.height) * 0.26f, strokeWidth * 6f)
            drawCircle(accent.copy(alpha = 0.32f), r * 1.4f, pos)
            drawCircle(accent, r * 0.65f, pos)
        }
    }
}

/** A static arrow also shows the direction of the drag with reduced motion enabled. */
internal fun DrawScope.drawHintArrow(
    source: SpokenUnit,
    target: SpokenUnit,
    accent: Color,
    paper: Color,
    ring: Stroke,
    dashes: PathEffect,
) {
    val start = Offset(source.left + source.width * 0.5f, source.top + source.height * 0.5f)
    val end = Offset(target.left + target.width * 0.5f, target.top + target.height * 0.5f)
    val distance = (end - start).getDistance()
    if (distance < 1f) return
    val width = ring.width
    val head = (end - start) * (minOf(width * 3.5f, distance * 0.35f) / distance)
    val wing = Offset(-head.y, head.x) * 0.65f
    fun arrow(color: Color, stroke: Float) {
        drawLine(color, start, end, stroke, StrokeCap.Round, dashes)
        drawLine(color, end, end - head + wing, stroke, StrokeCap.Round)
        drawLine(color, end, end - head - wing, stroke, StrokeCap.Round)
    }
    arrow(paper, width * 1.9f)
    arrow(accent, width)
    drawCircle(accent, source.width * 0.36f, start, style = ring)
}

internal fun DrawScope.drawSpotlights(
    spots: List<SpokenUnit>,
    boardW: Float,
    boardH: Float,
    ts: Float,
    floodTarget: Boolean,
    guide: Color,
    accent: Color,
    scrim: Color,
    ringStroke: Stroke,
    reusablePath: androidx.compose.ui.graphics.Path,
) {
    val spotGap = (ts * if (floodTarget) 0.085f else 0.055f).coerceAtLeast(2f)
    val outline = if (floodTarget) guide else accent.copy(alpha = 0.88f)
    val spotR = CornerRadius(ts * 0.18f, ts * 0.18f)
    val trayR = CornerRadius(ts * 0.24f, ts * 0.24f)
    reusablePath.rewind()
    reusablePath.fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
    reusablePath.addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, boardW, boardH, trayR))
    for (u in spots) {
        reusablePath.addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                u.left + spotGap, u.top + spotGap,
                u.left + u.width - spotGap, u.top + u.height - spotGap, spotR,
            ),
        )
    }
    drawPath(path = reusablePath, color = scrim)
    for (u in spots) {
        drawRoundRect(
            outline, Offset(u.left + spotGap, u.top + spotGap),
            Size(u.width - spotGap * 2f, u.height - spotGap * 2f), spotR, ringStroke,
        )
    }
}

@Composable
internal fun touchExplorationEnabled(): Boolean {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(AccessibilityManager::class.java) } ?: return false
    val enabled = remember(manager) { mutableStateOf(manager.isTouchExplorationEnabled) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { enabled.value = it }
        manager.addTouchExplorationStateChangeListener(listener)
        enabled.value = manager.isTouchExplorationEnabled
        onDispose { manager.removeTouchExplorationStateChangeListener(listener) }
    }
    return enabled.value
}

@Composable
internal fun TalkBackSpokenOverlay(
    spokenBoard: SpokenBoard,
    camera: BoardCameraState,
    enabled: Boolean,
    onSpokenAction: (Float, Float, Int) -> Unit,
    backendName: String,
    keyRequest: KeyRequest?,
    onKeyInput: ((Int) -> Unit)?,
    onTap: (Float, Float, Boolean) -> Unit,
    onBeginStroke: (Float, Float, Float, Float) -> Unit,
    onCommitStroke: (Float, Float) -> Unit,
) {
    val density = LocalDensity.current
    val resources = LocalResources.current
    var source by remember(spokenBoard, backendName, enabled) { mutableStateOf<SpokenUnit?>(null) }
    val cursor = remember(spokenBoard, backendName) {
        spokenBoard.units.firstOrNull { ", cursor" in it.text }
            ?: if (backendName == "net") spokenBoard.units.singleOrNull() else null
    }
    val controls = if (enabled) {
        remember(resources, LocalConfiguration.current.locales, backendName, cursor, keyRequest, onKeyInput) {
            cursorActions(resources, keyRequest, onKeyInput, backendName, cursor)
        }
    } else emptyList()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .semantics {
                if (spokenBoard.rows > 0 && spokenBoard.columns > 0) {
                    collectionInfo = CollectionInfo(spokenBoard.rows, spokenBoard.columns)
                }
                if (controls.isNotEmpty()) {
                    contentDescription = resources.getString(R.string.board_controls)
                    customActions = controls
                    if (cursor != null) stateDescription = cursor.spokenLabel(resources)
                }
            },
    ) {
        for (u in spokenBoard.units) {
            val sw = with(density) { (u.width * camera.scale).coerceAtLeast(1f).toDp() }
            val sh = with(density) { (u.height * camera.scale).coerceAtLeast(1f).toDp() }
            val cx = u.left + u.width * 0.5f
            val cy = u.top + u.height * 0.5f
            Box(
                modifier = Modifier
                    .absoluteOffset {
                        IntOffset(
                            (u.left * camera.scale + camera.offsetX).roundToInt(),
                            (u.top * camera.scale + camera.offsetY).roundToInt(),
                        )
                    }
                    .size(sw, sh)
                    .semantics {
                        contentDescription = u.spokenLabel(resources)
                        if (u.row > 0 && u.column > 0) {
                            collectionItemInfo = CollectionItemInfo(u.row - 1, 1, u.column - 1, 1)
                        }
                        if (!enabled) return@semantics
                        if (source == u) selected = true
                        if (u.actions.isNotEmpty() && source == null) {
                            onClick {
                                val only = u.actions.singleOrNull()
                                if (only != null) onSpokenAction(cx, cy, only.button) else onTap(cx, cy, false)
                                true
                            }
                        }
                        val actions = buildList {
                            if (source == null) {
                                for (act in u.actions) {
                                    val label = resources.boardActionLabel(act.label, backendName)
                                    add(CustomAccessibilityAction(label) {
                                        onSpokenAction(cx, cy, act.button)
                                        true
                                    })
                                }
                            }
                            addSpatialActions(
                                resources, backendName, spokenBoard, u, source, { source = it },
                                onTap, onBeginStroke, onCommitStroke,
                            )
                        }
                        if (actions.isNotEmpty()) customActions = actions
                    },
            )
        }
    }
}
