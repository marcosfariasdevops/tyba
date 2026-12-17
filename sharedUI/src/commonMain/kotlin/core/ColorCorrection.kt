package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CorrectionIntensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CorrectionType
import kotlin.math.pow

private val Identity = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

private val ProtanError = floatArrayOf(0f, 0f, 0f, 0.7f, 1f, 0f, 0.7f, 0f, 1f)
private val TritanError = floatArrayOf(1f, 0f, 0.7f, 0f, 1f, 0.7f, 0f, 0f, 0f)

// why: Machado, Oliveira and Fernandes 2009, "A Physiologically-based Model for Simulation of Color Vision Deficiency", the published matrices at severity 0.4, 0.7 and 1.0, row-major, for linear RGB
private val Protanopia = mapOf(
    CorrectionIntensity.LIGHT to floatArrayOf(0.539009f, 0.579343f, -0.118352f, 0.082546f, 0.866121f, 0.051332f, -0.007136f, -0.011959f, 1.019095f),
    CorrectionIntensity.MEDIUM to floatArrayOf(0.319627f, 0.849633f, -0.169261f, 0.106241f, 0.815969f, 0.077790f, -0.007025f, -0.028051f, 1.035076f),
    CorrectionIntensity.STRONG to floatArrayOf(0.152286f, 1.052583f, -0.204868f, 0.114503f, 0.786281f, 0.099216f, -0.003882f, -0.048116f, 1.051998f),
)
private val Deuteranopia = mapOf(
    CorrectionIntensity.LIGHT to floatArrayOf(0.605511f, 0.528560f, -0.134071f, 0.155318f, 0.812366f, 0.032316f, -0.009376f, 0.023176f, 0.986200f),
    CorrectionIntensity.MEDIUM to floatArrayOf(0.457771f, 0.731899f, -0.189670f, 0.226409f, 0.731012f, 0.042579f, -0.011595f, 0.034333f, 0.977261f),
    CorrectionIntensity.STRONG to floatArrayOf(0.367322f, 0.860646f, -0.227968f, 0.280085f, 0.672501f, 0.047413f, -0.011820f, 0.042940f, 0.968881f),
)
private val Tritanopia = mapOf(
    CorrectionIntensity.LIGHT to floatArrayOf(0.948035f, 0.089490f, -0.037526f, 0.014364f, 0.946792f, 0.038844f, 0.010853f, 0.193991f, 0.795156f),
    CorrectionIntensity.MEDIUM to floatArrayOf(1.193214f, -0.109812f, -0.083402f, -0.058496f, 0.979410f, 0.079086f, -0.002346f, 0.403492f, 0.598854f),
    CorrectionIntensity.STRONG to floatArrayOf(1.255528f, -0.076749f, -0.178779f, -0.078411f, 0.930809f, 0.147602f, 0.004733f, 0.691367f, 0.303900f),
)

private fun mul(a: FloatArray, b: FloatArray) = FloatArray(9) { i ->
    val r = i / 3
    val c = i % 3
    a[r * 3] * b[c] + a[r * 3 + 1] * b[3 + c] + a[r * 3 + 2] * b[6 + c]
}

internal fun simulationMatrix(type: CorrectionType, intensity: CorrectionIntensity): FloatArray = when (type) {
    CorrectionType.OFF -> Identity
    CorrectionType.PROTANOPIA -> Protanopia.getValue(intensity)
    CorrectionType.DEUTERANOPIA -> Deuteranopia.getValue(intensity)
    CorrectionType.TRITANOPIA -> Tritanopia.getValue(intensity)
}.copyOf()

// why: daltonization, I + E·(I − S): shift the error S loses into the channels the viewer still sees; 3x3 row-major, for linear RGB
internal fun correctionMatrix(type: CorrectionType, intensity: CorrectionIntensity): FloatArray {
    if (type == CorrectionType.OFF) return Identity.copyOf()
    val s = simulationMatrix(type, intensity)
    val e = if (type == CorrectionType.TRITANOPIA) TritanError else ProtanError
    val diff = FloatArray(9) { Identity[it] - s[it] }
    val shift = mul(e, diff)
    return FloatArray(9) { Identity[it] + shift[it] }
}

private fun toLinear(v: Float): Float = if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
private fun toSrgb(v: Float): Float = if (v <= 0.0031308f) v * 12.92f else 1.055f * v.pow(1f / 2.4f) - 0.055f

internal fun Color.corrected(m: FloatArray): Color {
    val r = toLinear(red)
    val g = toLinear(green)
    val b = toLinear(blue)
    fun out(i: Int) = toSrgb((m[i] * r + m[i + 1] * g + m[i + 2] * b).coerceIn(0f, 1f))
    return Color(out(0), out(3), out(6), alpha)
}

internal fun ColorScheme.corrected(m: FloatArray): ColorScheme = copy(
    primary = primary.corrected(m), onPrimary = onPrimary.corrected(m),
    primaryContainer = primaryContainer.corrected(m), onPrimaryContainer = onPrimaryContainer.corrected(m),
    inversePrimary = inversePrimary.corrected(m),
    secondary = secondary.corrected(m), onSecondary = onSecondary.corrected(m),
    secondaryContainer = secondaryContainer.corrected(m), onSecondaryContainer = onSecondaryContainer.corrected(m),
    tertiary = tertiary.corrected(m), onTertiary = onTertiary.corrected(m),
    tertiaryContainer = tertiaryContainer.corrected(m), onTertiaryContainer = onTertiaryContainer.corrected(m),
    background = background.corrected(m), onBackground = onBackground.corrected(m),
    surface = surface.corrected(m), onSurface = onSurface.corrected(m),
    surfaceVariant = surfaceVariant.corrected(m), onSurfaceVariant = onSurfaceVariant.corrected(m),
    surfaceTint = surfaceTint.corrected(m),
    inverseSurface = inverseSurface.corrected(m), inverseOnSurface = inverseOnSurface.corrected(m),
    error = error.corrected(m), onError = onError.corrected(m),
    errorContainer = errorContainer.corrected(m), onErrorContainer = onErrorContainer.corrected(m),
    outline = outline.corrected(m), outlineVariant = outlineVariant.corrected(m),
    scrim = scrim.corrected(m),
    surfaceBright = surfaceBright.corrected(m), surfaceDim = surfaceDim.corrected(m),
    surfaceContainer = surfaceContainer.corrected(m), surfaceContainerHigh = surfaceContainerHigh.corrected(m),
    surfaceContainerHighest = surfaceContainerHighest.corrected(m), surfaceContainerLow = surfaceContainerLow.corrected(m),
    surfaceContainerLowest = surfaceContainerLowest.corrected(m),
    primaryFixed = primaryFixed.corrected(m), primaryFixedDim = primaryFixedDim.corrected(m),
    onPrimaryFixed = onPrimaryFixed.corrected(m), onPrimaryFixedVariant = onPrimaryFixedVariant.corrected(m),
    secondaryFixed = secondaryFixed.corrected(m), secondaryFixedDim = secondaryFixedDim.corrected(m),
    onSecondaryFixed = onSecondaryFixed.corrected(m), onSecondaryFixedVariant = onSecondaryFixedVariant.corrected(m),
    tertiaryFixed = tertiaryFixed.corrected(m), tertiaryFixedDim = tertiaryFixedDim.corrected(m),
    onTertiaryFixed = onTertiaryFixed.corrected(m), onTertiaryFixedVariant = onTertiaryFixedVariant.corrected(m),
)
