package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UpNext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.upNext
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.autoload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.AutoloadList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import kotlinx.coroutines.launch

@Stable
internal class PrefState<T>(private val state: State<T>, private val write: (T) -> Unit) {
    val value: T get() = state.value
    fun set(v: T) = write(v)
}

/** Keyed on [Pref.key] because `rateLimitPref(id)` builds a new instance each call. */
@Composable
internal fun <T> rememberPref(library: Library, pref: Pref<T>): PrefState<T> {
    // why: starting from the default and then collecting the stored value makes a Switch that is not at its default animate to its state when the page opens; prefState already holds the stored value on the first frame
    val state = remember(library, pref.key) { library.prefState(pref) }.collectAsState()
    val scope = rememberCoroutineScope()
    return remember(state, scope, pref.key) { PrefState(state) { v -> scope.launch { library.set(pref, v) } } }
}

@Composable
internal fun autoload(list: AutoloadList): Boolean {
    val library = LocalPlayerUi.current.library
    return remember(library, list) { library.autoload(list) }.collectAsState(true).value
}

@Composable
internal fun rememberUpNext(detail: Detail?, source: String): UpNext {
    val library = LocalPlayerUi.current.library
    return remember(library, detail, source) { library.upNext(detail, source) }.collectAsState(UpNext(detail?.related.orEmpty(), false)).value
}
