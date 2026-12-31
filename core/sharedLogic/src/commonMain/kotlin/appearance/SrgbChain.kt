package io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance

/** sRGB to linear light and back, for the colour correction of images and video (ADR 0013): read by Skia as SkSL and by mpv as GLSL. */
public const val SRGB_CHAIN: String = """
vec3 toLinear(vec3 c) {
    return mix(c / 12.92, pow((c + 0.055) / 1.055, vec3(2.4)), step(0.04045, c));
}

vec3 toSrgb(vec3 c) {
    return mix(c * 12.92, 1.055 * pow(c, vec3(1.0 / 2.4)) - 0.055, step(0.0031308, c));
}
"""
