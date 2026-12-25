package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

/** sRGB to linear light and back, for the colour correction of images and video (ADR 0013): read by Skia as SkSL and by mpv as GLSL. */
public const val SRGB_CHAIN: String = """
vec3 toLinear(vec3 c) {
    return mix(c / 12.92, pow((c + 0.055) / 1.055, vec3(2.4)), step(0.04045, c));
}

vec3 toSrgb(vec3 c) {
    return mix(c * 12.92, 1.055 * pow(c, vec3(1.0 / 2.4)) - 0.055, step(0.0031308, c));
}
"""

/** The mpv shader that corrects the finished picture with [matrix], three rows of three for linear RGB. Subtitles are drawn over it. */
public fun correctionShader(matrix: FloatArray): String {
    val rows = matrix.toList().chunked(3) { row -> "dot(vec3(${row.joinToString()}), light)" }
    return """//!HOOK OUTPUT
//!BIND HOOKED
//!DESC colour correction
$SRGB_CHAIN
vec4 hook() {
    vec4 pixel = HOOKED_tex(HOOKED_pos);
    vec3 light = toLinear(clamp(pixel.rgb, 0.0, 1.0));
    return vec4(toSrgb(clamp(vec3(${rows.joinToString()}), 0.0, 1.0)), pixel.a);
}
"""
}

/** The file name for the shader of [matrix]: mpv reads a file once and then goes by its name. */
public fun correctionName(matrix: FloatArray): String = "correction-${matrix.contentHashCode().toUInt().toString(16)}.glsl"

/** The command that makes mpv use the shader at [path] alone, or none. */
public fun correctionCommand(path: String?): String = if (path == null) "change-list glsl-shaders clr \"\"" else "change-list glsl-shaders set ${quoted(path)}"
