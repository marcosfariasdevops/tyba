package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/** What the UI adapts to; [reduceMotion] is already resolved against the system setting. */
@Immutable
internal data class Accessibility(val highContrast: Boolean = false, val reduceMotion: Boolean = false)

internal val LocalAccessibility = staticCompositionLocalOf { Accessibility() }

/** True when the OS asks for no animations (Android animator scale 0, GNOME enable-animations false). */
@Composable
internal expect fun systemReducedMotion(): Boolean

/** A visible outline on a card in high contrast; nothing otherwise. */
@Composable
internal fun Modifier.contrastOutline(shape: Shape): Modifier =
    if (LocalAccessibility.current.highContrast) border(2.dp, MaterialTheme.colorScheme.outline, shape) else this
