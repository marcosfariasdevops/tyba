package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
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

@Composable
internal fun reduceMotion(): Boolean = LocalAccessibility.current.reduceMotion

/** animateItem() unless motion is reduced. */
@Composable
internal fun LazyGridItemScope.itemMotion(): Modifier = if (reduceMotion()) Modifier else Modifier.animateItem()

@Composable
internal fun LazyItemScope.itemMotion(): Modifier = if (reduceMotion()) Modifier else Modifier.animateItem()

// Match navigation-compose's default transitions.
internal fun navEnter(reduce: Boolean): EnterTransition = if (reduce) EnterTransition.None else fadeIn(tween(700))
internal fun navExit(reduce: Boolean): ExitTransition = if (reduce) ExitTransition.None else fadeOut(tween(700))

/** A visible outline on a card in high contrast; nothing otherwise. */
@Composable
internal fun Modifier.contrastOutline(shape: Shape): Modifier =
    if (LocalAccessibility.current.highContrast) border(2.dp, MaterialTheme.colorScheme.outline, shape) else this
