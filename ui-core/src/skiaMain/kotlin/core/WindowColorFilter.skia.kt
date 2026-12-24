package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

// why: Skiko 0.150 exposes ColorFilter.sRGBToLinearGamma but no linear-to-sRGB counterpart, so the whole chain (sRGB to linear, matrix, linear to sRGB) is one SkSL shader instead of composed color filters
private const val SKSL = """
uniform shader src;
uniform float3 r0;
uniform float3 r1;
uniform float3 r2;

float3 toLinear(float3 c) {
    return mix(c / 12.92, pow((c + 0.055) / 1.055, float3(2.4)), step(0.04045, c));
}

float3 toSrgb(float3 c) {
    return mix(c * 12.92, 1.055 * pow(c, float3(1.0 / 2.4)) - 0.055, step(0.0031308, c));
}

half4 main(float2 p) {
    half4 px = src.eval(p);
    float3 rgb = px.a > 0.0 ? float3(px.rgb) / float(px.a) : float3(0.0);
    float3 lin = toLinear(clamp(rgb, 0.0, 1.0));
    float3 out3 = clamp(float3(dot(r0, lin), dot(r1, lin), dot(r2, lin)), 0.0, 1.0);
    return half4(half3(toSrgb(out3)) * px.a, px.a);
}
"""

private val effect by lazy { RuntimeEffect.makeForShader(SKSL) }

// why: a few matrices exist at a time (the user's setting, its intensity); the effect is built once per matrix, not on every draw
private val filters = HashMap<List<Float>, RenderEffect>()
private val filtersLock = newLock()

private fun filterFor(matrix: List<Float>): RenderEffect = filtersLock.withLock {
    if (filters.size > MAX_FILTERS) filters.clear()
    filters.getOrPut(matrix) {
        val b = RuntimeShaderBuilder(effect)
        b.uniform("r0", matrix[0], matrix[1], matrix[2])
        b.uniform("r1", matrix[3], matrix[4], matrix[5])
        b.uniform("r2", matrix[6], matrix[7], matrix[8])
        ImageFilter.makeRuntimeShader(b, "src", null).asComposeRenderEffect()
    }
}

private const val MAX_FILTERS = 8

actual fun Modifier.colorCorrection(matrix: FloatArray?): Modifier {
    if (matrix == null) return this
    val key = matrix.toList()
    return graphicsLayer { renderEffect = filterFor(key) }
}
