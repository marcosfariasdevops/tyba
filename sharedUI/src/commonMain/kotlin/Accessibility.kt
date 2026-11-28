package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CorrectionIntensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CorrectionType
import kotlinx.coroutines.CoroutineDispatcher

/** What the UI adapts to; [reduceMotion] is already resolved against the system setting. */
@Immutable
internal data class Accessibility(
    val highContrast: Boolean = false,
    val reduceMotion: Boolean = false,
    val correction: CorrectionType = CorrectionType.OFF,
    val correctionIntensity: CorrectionIntensity = CorrectionIntensity.MEDIUM,
    val wholeApp: Boolean = false,
) {
    /** The color-correction matrix in force, or null when correction is off or high contrast overrides it. */
    val matrix: FloatArray? by lazy(LazyThreadSafetyMode.NONE) {
        if (correction == CorrectionType.OFF || highContrast) null else correctionMatrix(correction, correctionIntensity)
    }

    // why: theme roles are corrected in both scopes (popups and dialogs render outside any root filter); only the whole-app scope also filters images and video
    val mediaMatrix: FloatArray? get() = if (wholeApp) matrix else null

    fun correct(c: Color): Color = matrix?.let(c::corrected) ?: c
}

@Composable
internal fun Modifier.mediaCorrection(): Modifier = this.colorCorrection(LocalAccessibility.current.mediaMatrix)

internal val Color.appCorrected: Color @Composable get() = LocalAccessibility.current.correct(this)

internal val LocalAccessibility = staticCompositionLocalOf { Accessibility() }

/** True when the OS asks for no animations (Android animator scale 0, GNOME enable-animations false). */
@Composable
internal expect fun systemReducedMotion(ioDispatcher: CoroutineDispatcher): Boolean

@Composable
@ReadOnlyComposable
internal fun reduceMotion(): Boolean = LocalAccessibility.current.reduceMotion

@Composable
@ReadOnlyComposable
internal fun Modifier.itemMotion(scope: LazyGridItemScope): Modifier = if (reduceMotion()) this else with(scope) { this@itemMotion.animateItem() }

@Composable
@ReadOnlyComposable
internal fun Modifier.itemMotion(scope: LazyItemScope): Modifier = if (reduceMotion()) this else with(scope) { this@itemMotion.animateItem() }

// why: M3 motion keeps a screen change near 300 ms; 700 ms kept both screens composed and drawn on slow tablet GPUs.
internal fun navEnter(reduce: Boolean): EnterTransition = if (reduce) EnterTransition.None else fadeIn(tween(300, easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)))

internal fun navExit(reduce: Boolean): ExitTransition = if (reduce) ExitTransition.None else fadeOut(tween(200, easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)))

/** A visible outline on a card in high contrast; nothing otherwise. */
@Composable
@ReadOnlyComposable
internal fun Modifier.contrastOutline(shape: Shape): Modifier = if (LocalAccessibility.current.highContrast) border(2.dp, MaterialTheme.colorScheme.outline, shape) else this
