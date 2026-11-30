package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix

// why: the luminance weights of Rec. 601, as the Android saturation matrix uses
private const val ROW_SIZE = 5
private const val MATRIX_SIZE = 20
private const val ALPHA_ROW = 15
private val GRAY = floatArrayOf(0.299f, 0.587f, 0.114f)

/**
 * The 4x5 colour matrix (row major, translation in the fifth column, 0 to 255) that draws a page in gray and/or with inverted colours;
 * null when it is drawn as it is. Alpha is kept.
 */
internal fun pageColorMatrix(grayscale: Boolean, invert: Boolean): FloatArray? {
    if (!grayscale && !invert) return null
    val sign = if (invert) -1f else 1f
    val shift = if (invert) 255f else 0f
    fun row(channel: Int) = if (grayscale) {
        floatArrayOf(GRAY[0] * sign, GRAY[1] * sign, GRAY[2] * sign, 0f, shift)
    } else {
        FloatArray(5) {
            if (it == channel) {
                sign
            } else if (it == 4) {
                shift
            } else {
                0f
            }
        }
    }
    val matrix = FloatArray(MATRIX_SIZE)
    for (channel in 0..2) row(channel).copyInto(matrix, channel * ROW_SIZE)
    matrix[ALPHA_ROW + 3] = 1f
    return matrix
}

internal fun pageColorFilter(grayscale: Boolean, invert: Boolean): ColorFilter? = pageColorMatrix(grayscale, invert)?.let { ColorFilter.colorMatrix(ColorMatrix(it)) }
