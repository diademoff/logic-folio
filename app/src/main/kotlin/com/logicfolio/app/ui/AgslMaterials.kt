package com.logicfolio.app.ui

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.logicfolio.app.motion.LightRigState
import com.logicfolio.app.theme.buildSquirclePath

/**
 * Teenage Engineering / Warm Paper ceramic material shader (AGSL on API 33+, Brush fallback on 26–32).
 *
 * Computes a signed-distance bevel around a rounded keycap, evaluates real Blinn-Phong specular
 * highlights from the shared gyroscope [LightRigState], adds subtle ceramic micro-grain, and
 * darkens contact seams with ambient occlusion.
 */
object AgslCeramicKeyMaterial {

    private const val SHADER_SRC = """
        uniform float2 uSize;
        uniform float uRadius;
        uniform float3 uLight;
        uniform float uPress;
        uniform half4 uBaseColor;
        uniform half4 uHighlightColor;
        uniform half4 uShadowColor;

        float sdSquircleBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + r;
            float2 pos = max(q, 0.0);
            float2 p2 = pos * pos;
            float outside = pow(dot(p2, p2), 0.25);
            return outside + min(max(q.x, q.y), 0.0) - r;
        }

        float hash21(float2 p) {
            p = fract(p * float2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        half4 main(float2 fragCoord) {
            float2 halfSize = uSize * 0.5;
            float2 p = fragCoord - halfSize;
            float r = min(uRadius, min(halfSize.x, halfSize.y));
            float d = sdSquircleBox(p, halfSize, r);
            if (d > 0.5) return half4(0.0);

            // Smooth bevel normal near the rim
            float bevelW = max(5.0, min(uSize.x, uSize.y) * 0.14);
            float rimT = clamp(1.0 + d / bevelW, 0.0, 1.0);
            float eps = 1.2;
            float gx = sdSquircleBox(p + float2(eps, 0.0), halfSize, r) - sdSquircleBox(p - float2(eps, 0.0), halfSize, r);
            float gy = sdSquircleBox(p + float2(0.0, eps), halfSize, r) - sdSquircleBox(p - float2(0.0, eps), halfSize, r);
            float2 grad = normalize(float2(gx, gy) + float2(1e-5, 0.0));
            float tilt = rimT * rimT * 0.65;
            float3 n = normalize(float3(grad.x * tilt, grad.y * tilt, sqrt(max(0.05, 1.0 - tilt * tilt))));

            // Diffuse + Blinn-Phong specular driven by gyroscope LightRig
            float3 lightDir = normalize(uLight);
            float ndl = clamp(dot(n, lightDir), 0.0, 1.0);
            float3 halfVec = normalize(lightDir + float3(0.0, 0.0, 1.0));
            float spec = pow(clamp(dot(n, halfVec), 0.0, 1.0), 22.0) * (1.0 - uPress * 0.72);

            // Subtle matte ceramic paper micro-grain
            float grain = (hash21(floor(fragCoord * 0.75)) - 0.5) * 0.028;

            // Gentle directional sheen across face + contact AO at very edge
            float faceGrad = dot(p / max(halfSize, float2(1.0)), lightDir.xy) * 0.055;
            float edgeAo = smoothstep(0.0, -3.5, d);

            half3 col = uBaseColor.rgb;
            col = mix(uShadowColor.rgb, col, half(0.76 + 0.24 * ndl));
            col += half3(faceGrad + grain);
            col = mix(col, uHighlightColor.rgb, half(spec * 0.42 + rimT * ndl * 0.14));
            col *= half(0.92 + 0.08 * edgeAo);
            col *= half(1.0 - uPress * 0.055);

            float aa = smoothstep(0.5, -0.8, d);
            half outA = half(aa) * uBaseColor.a;
            return half4(clamp(col, half3(0.0), half3(1.0)) * outA, outA);
        }
    """

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private var sharedShader: RuntimeShader? = null

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private var sharedBrush: ShaderBrush? = null

    private var cachedStrokePx = 1.25f
    private var cachedFallbackStroke = Stroke(width = 1.25f)
    private val pathCacheLock = Any()
    private val pathCache = object : LinkedHashMap<Long, Path>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Path>?): Boolean = size > 16
    }

    internal var compiledShaderCount: Int = 0
        private set

    private fun fallbackStrokeFor(widthPx: Float): Stroke {
        val w = widthPx.coerceAtLeast(1f)
        if (w != cachedStrokePx) {
            cachedStrokePx = w
            cachedFallbackStroke = Stroke(width = w)
        }
        return cachedFallbackStroke
    }

    fun drawSquircleLedge(
        scope: DrawScope,
        size: Size,
        topLeft: Offset,
        cornerRadiusPx: Float,
        color: Color,
    ) {
        val path = squirclePathFor(size, cornerRadiusPx)
        scope.translate(left = topLeft.x, top = topLeft.y) {
            drawPath(path = path, color = color)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun ensureSharedShader(): Pair<RuntimeShader, ShaderBrush> {
        val existingShader = sharedShader
        val existingBrush = sharedBrush
        if (existingShader != null && existingBrush != null) return existingShader to existingBrush
        val created = RuntimeShader(SHADER_SRC)
        val brush = ShaderBrush(created)
        sharedShader = created
        sharedBrush = brush
        compiledShaderCount++
        return created to brush
    }

    private fun squirclePathFor(size: Size, cornerRadiusPx: Float): Path {
        val wq = (size.width * 2f).toInt().coerceAtLeast(1).toLong()
        val hq = (size.height * 2f).toInt().coerceAtLeast(1).toLong()
        val rq = (cornerRadiusPx * 2f).toInt().coerceAtLeast(0).toLong()
        val key = (wq shl 42) or (hq shl 21) or rq
        synchronized(pathCacheLock) {
            pathCache[key]?.let { return it }
            val built = buildSquirclePath(size.width, size.height, cornerRadiusPx, cornerRadiusPx)
            pathCache[key] = built
            return built
        }
    }

    fun drawKeycapFace(
        scope: DrawScope,
        size: Size,
        topLeft: Offset,
        cornerRadiusPx: Float,
        faceColor: Color,
        darkFraction: Float,
        pressFraction: Float,
        lightRig: LightRigState,
        borderColor: Color,
        allowAgsl: Boolean = true,
    ) {
        if (allowAgsl &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            scope.drawContext.canvas.nativeCanvas.isHardwareAccelerated
        ) {
            val (shader, brush) = ensureSharedShader()
            drawAgsl(scope, shader, brush, size, topLeft, cornerRadiusPx, faceColor, darkFraction, pressFraction, lightRig)
        } else {
            drawFallback(scope, size, topLeft, cornerRadiusPx, faceColor, darkFraction, pressFraction, lightRig, borderColor)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun drawAgsl(
        scope: DrawScope,
        shader: RuntimeShader,
        brush: ShaderBrush,
        size: Size,
        topLeft: Offset,
        cornerRadiusPx: Float,
        faceColor: Color,
        darkFraction: Float,
        pressFraction: Float,
        lightRig: LightRigState,
    ) {
        val df = darkFraction.coerceIn(0f, 1f)
        val hi = lerp(Color.White, lerp(faceColor, Color.White, 0.34f), df)
        val sh = lerp(faceColor, Color.Black, 0.18f + 0.30f * df)
        shader.setFloatUniform("uSize", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
        shader.setFloatUniform("uRadius", cornerRadiusPx)
        shader.setFloatUniform("uLight", lightRig.x, lightRig.y, lightRig.z)
        shader.setFloatUniform("uPress", pressFraction.coerceIn(0f, 1f))
        shader.setFloatUniform("uBaseColor", faceColor.red, faceColor.green, faceColor.blue, faceColor.alpha)
        shader.setFloatUniform("uHighlightColor", hi.red, hi.green, hi.blue, 1f)
        shader.setFloatUniform("uShadowColor", sh.red, sh.green, sh.blue, 1f)

        scope.translate(left = topLeft.x, top = topLeft.y) {
            drawRect(brush = brush, topLeft = Offset.Zero, size = size)
        }
    }

    private fun drawFallback(
        scope: DrawScope,
        size: Size,
        topLeft: Offset,
        cornerRadiusPx: Float,
        faceColor: Color,
        darkFraction: Float,
        pressFraction: Float,
        lightRig: LightRigState,
        borderColor: Color,
    ) {
        val df = darkFraction.coerceIn(0f, 1f)
        val pressDamp = 1f - pressFraction.coerceIn(0f, 1f) * 0.6f
        val hi = lerp(Color.White, lerp(faceColor, Color.White, 0.36f), df)
        val rimShift = (lightRig.x * 0.08f).coerceIn(-0.08f, 0.08f)
        val path = squirclePathFor(size, cornerRadiusPx)
        val stroke = fallbackStrokeFor(with(scope) { 1.dp.toPx() })
        val rimAlpha = (0.28f - 0.10f * df) * pressDamp
        scope.translate(left = topLeft.x, top = topLeft.y) {
            drawPath(path = path, color = faceColor)
            drawPath(path = path, color = borderColor.copy(alpha = 0.65f), style = stroke)
            val rimY = stroke.width * 1.1f
            val startX = (size.width * (0.14f + rimShift)).coerceIn(cornerRadiusPx * 0.5f, size.width * 0.45f)
            val endX = (size.width * (0.86f + rimShift)).coerceIn(size.width * 0.55f, size.width - cornerRadiusPx * 0.5f)
            drawLine(hi.copy(alpha = rimAlpha), Offset(startX, rimY), Offset(endX, rimY), stroke.width)
        }
    }
}
