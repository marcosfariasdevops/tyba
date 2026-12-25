package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.SRGB_CHAIN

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
