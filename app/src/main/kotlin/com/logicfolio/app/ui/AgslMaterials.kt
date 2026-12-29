package com.logicfolio.app.ui

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import com.logicfolio.app.motion.LightRigState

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

        float sdRoundBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + r;
            return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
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
            float d = sdRoundBox(p, halfSize, r);
            if (d > 0.5) return half4(0.0);

            // Smooth bevel normal near the rim
            float bevelW = max(5.0, min(uSize.x, uSize.y) * 0.14);
            float rimT = clamp(1.0 + d / bevelW, 0.0, 1.0);
            float eps = 1.2;
            float gx = sdRoundBox(p + float2(eps, 0.0), halfSize, r) - sdRoundBox(p - float2(eps, 0.0), halfSize, r);
            float gy = sdRoundBox(p + float2(0.0, eps), halfSize, r) - sdRoundBox(p - float2(0.0, eps), halfSize, r);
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
            return half4(clamp(col, half3(0.0), half3(1.0)), half(aa) * uBaseColor.a);
        }
    """

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createShader(): RuntimeShader = RuntimeShader(SHADER_SRC)

    fun drawKeycapFace(
        scope: DrawScope,
        shader: Any?,
        size: Size,
        topLeft: Offset,
        cornerRadiusPx: Float,
        faceColor: Color,
        isDark: Boolean,
        pressFraction: Float,
        lightRig: LightRigState,
        borderColor: Color,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            shader is RuntimeShader &&
            scope.drawContext.canvas.nativeCanvas.isHardwareAccelerated
        ) {
            drawAgsl(scope, shader, size, topLeft, cornerRadiusPx, faceColor, isDark, pressFraction, lightRig)
        } else {
            drawFallback(scope, size, topLeft, cornerRadiusPx, faceColor, isDark, pressFraction, lightRig, borderColor)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun drawAgsl(
        scope: DrawScope,
        shader: RuntimeShader,
        size: Size,
        topLeft: Offset,
        cornerRadiusPx: Float,
        faceColor: Color,
        isDark: Boolean,
        pressFraction: Float,
        lightRig: LightRigState,
    ) {
        val hi = if (isDark) lerp(faceColor, Color.White, 0.34f) else Color.White
        val sh = lerp(faceColor, Color.Black, if (isDark) 0.48f else 0.18f)
        shader.setFloatUniform("uSize", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
        shader.setFloatUniform("uRadius", cornerRadiusPx)
        shader.setFloatUniform("uLight", lightRig.x, lightRig.y, lightRig.z)
        shader.setFloatUniform("uPress", pressFraction.coerceIn(0f, 1f))
        shader.setFloatUniform("uBaseColor", faceColor.red, faceColor.green, faceColor.blue, faceColor.alpha)
        shader.setFloatUniform("uHighlightColor", hi.red, hi.green, hi.blue, 1f)
        shader.setFloatUniform("uShadowColor", sh.red, sh.green, sh.blue, 1f)

        scope.translate(left = topLeft.x, top = topLeft.y) {
            drawRoundRect(
                brush = ShaderBrush(shader),
                topLeft = Offset.Zero,
                size = size,
                cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
            )
        }
    }

    private fun drawFallback(
        scope: DrawScope,
        size: Size,
        topLeft: Offset,
        cornerRadiusPx: Float,
        faceColor: Color,
        isDark: Boolean,
        pressFraction: Float,
        lightRig: LightRigState,
        borderColor: Color,
    ) {
        val hi = lerp(faceColor, Color.White, (if (isDark) 0.11f else 0.16f) * (1f - pressFraction * 0.6f))
        val lo = lerp(faceColor, Color.Black, if (isDark) 0.14f else 0.06f)
        val tiltDx = size.width * lightRig.x * 0.35f
        val start = Offset(topLeft.x + size.width * 0.5f + tiltDx, topLeft.y)
        val end = Offset(topLeft.x + size.width * 0.5f - tiltDx, topLeft.y + size.height)
        scope.drawRoundRect(
            brush = Brush.linearGradient(listOf(hi, faceColor, lo), start = start, end = end),
            topLeft = topLeft,
            size = size,
            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
        )
        scope.drawRoundRect(
            color = borderColor.copy(alpha = 0.65f),
            topLeft = topLeft,
            size = size,
            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
            style = Stroke(width = 1.25f),
        )
    }
}
