package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * The colour of a source's tile (docs/ui.md): the strongest hue of its [icon], or one taken from its [key] where the icon has none or does
 * not decode, darkened until white text on it reads (a contrast of at least 4.5 to 1).
 */
internal fun sourceColour(icon: ByteArray?, key: String): Color = readable(icon?.let { runCatching { dominantColour(it.decodeToImageBitmap()) }.getOrNull() } ?: keyColour(key))

/** The average of the most colourful twelfth of the hue circle in [image]; null where all of it is grey or see-through. */
internal fun dominantColour(image: ImageBitmap): Color? {
    val pixels = image.toPixelMap()
    val weights = FloatArray(HUES)
    val reds = FloatArray(HUES)
    val greens = FloatArray(HUES)
    val blues = FloatArray(HUES)
    val step = maxOf(1, maxOf(image.width, image.height) / SAMPLES)
    for (y in 0..<image.height step step) {
        for (x in 0..<image.width step step) {
            val c = pixels[x, y]
            val chroma = maxOf(c.red, c.green, c.blue) - minOf(c.red, c.green, c.blue)
            if (c.alpha < OPAQUE || chroma < GREY) continue
            val hue = (hueOf(c) / (FULL_TURN / HUES)).toInt() % HUES
            weights[hue] += chroma
            reds[hue] += c.red * chroma
            greens[hue] += c.green * chroma
            blues[hue] += c.blue * chroma
        }
    }
    val best = weights.indices.maxBy { weights[it] }
    val weight = weights[best]
    return if (weight == 0f) null else Color(reds[best] / weight, greens[best] / weight, blues[best] / weight)
}

private fun hueOf(c: Color): Float {
    val max = maxOf(c.red, c.green, c.blue)
    val chroma = max - minOf(c.red, c.green, c.blue)
    val sector = when (max) {
        c.red -> (c.green - c.blue) / chroma
        c.green -> (c.blue - c.red) / chroma + 2f
        else -> (c.red - c.green) / chroma + 4f
    }
    return (sector * SECTOR + FULL_TURN) % FULL_TURN
}

private fun keyColour(key: String) = Color.hsv(key.hashCode().mod(FULL_TURN.toInt()).toFloat(), KEY_SATURATION, KEY_VALUE)

private fun readable(colour: Color): Color {
    var out = colour.copy(alpha = 1f)
    while (out.luminance() > MAX_LUMINANCE) out = lerp(out, Color.Black, DARKEN)
    return out
}

private const val HUES = 12
private const val SAMPLES = 48
private const val OPAQUE = 0.5f
private const val GREY = 0.15f
private const val FULL_TURN = 360f
private const val SECTOR = 60f
private const val KEY_SATURATION = 0.65f
private const val KEY_VALUE = 0.6f
private const val MAX_LUMINANCE = 0.18f
private const val DARKEN = 0.1f
