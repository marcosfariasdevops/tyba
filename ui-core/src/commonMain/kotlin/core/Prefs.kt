package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.densityState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref
import kotlinx.coroutines.launch

@Stable
class PrefState<T>(private val state: State<T>, private val write: (T) -> Unit) {
    val value: T get() = state.value
    fun set(v: T) = write(v)
}

/** Keyed on [Pref.key] because `rateLimitPref(id)` builds a new instance each call. */
@Composable
fun <T> rememberPref(prefs: PrefStore, pref: Pref<T>): PrefState<T> {
    // why: starting from the default and then collecting the stored value makes a Switch that is not at its default animate to its state when the page opens; prefState already holds the stored value on the first frame
    val state = remember(prefs, pref.key) { prefs.prefState(pref) }.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    return remember(state, scope, pref.key) { PrefState(state) { v -> scope.launch { prefs.set(pref, v) } } }
}

/** The layout [screen] shows, already stored on the first frame, so the screen's grid is laid out once when it opens (#433). */
@Composable
fun rememberDensity(prefs: PrefStore, screen: LayoutScreen): FeedDensity = remember(prefs, screen) { prefs.densityState(screen) }.collectAsStateWithLifecycle().value

/** The shape a remote screen last showed for [key] (its source and section), kept on this device only; landscape on the first visit. Read and set it with [rememberPref]. */
fun lastCardShapePref(key: String, default: CardShape = CardShape.LANDSCAPE): Pref<CardShape> = enumPref("device.lastCardShape.$key", PrefScope.DEVICE, default)

/** The shape most cards in [shapes] use, or null when there are none; a tie keeps the first seen. */
fun majorityCardShape(shapes: Iterable<CardShape>): CardShape? = shapes.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
