package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

// why: as long as a back-and-forth between two tabs takes; a tab left longer stops its queries and keeps only its last values
private const val STOP_AFTER_MS = 5_000L

/**
 * What a top-level destination keeps while another tab is shown (#433): its lists as state that holds the last value and its long-lived
 * objects (the Feed's pager). Coming back to a tab then draws its last state in the first frame, instead of a skeleton, a query and a second
 * layout. Each slot holds one value; asking for it with other params replaces it (and stops the old one), so a typed search does not pile up.
 */
internal class TabMemory(private val scope: CoroutineScope) {
    private class Slot(val params: Any?, val value: Any?, val job: Job)

    private val slots = HashMap<String, Slot>()

    /** The value in [slot] made for [params], made with a scope of its own on first use or when [params] changed. */
    // why: a slot is only ever filled by the call with the same name, which passes the same type
    @Suppress("UNCHECKED_CAST")
    fun <T> value(slot: String, params: Any? = null, create: (CoroutineScope) -> T): T {
        val held = slots[slot]
        if (held != null && held.params == params) return held.value as T
        held?.job?.cancel()
        val job = SupervisorJob(scope.coroutineContext[Job])
        return create(CoroutineScope(scope.coroutineContext + job)).also { slots[slot] = Slot(params, it, job) }
    }

    /** [flow] as state that keeps its last value; the query behind it runs while the tab is shown and a few seconds after. */
    fun <T> state(slot: String, params: Any?, initial: T, flow: () -> Flow<T>): StateFlow<T> = value(slot, params) { s -> flow().stateIn(s, SharingStarted.WhileSubscribed(STOP_AFTER_MS), initial) }
}

/** The memory of the destination being composed; null outside the app's tabs (a pushed page, a test of one screen), where nothing is kept. */
internal val LocalTabMemory = staticCompositionLocalOf<TabMemory?> { null }

/** One [TabMemory] per top-level place, for as long as the app runs. */
internal class TabMemories(private val scope: CoroutineScope) {
    private val tabs = HashMap<NavKey, TabMemory>()

    fun of(place: NavKey): TabMemory = tabs.getOrPut(place) { TabMemory(scope) }
}

/** [content] of the top-level [place], with that tab's memory. */
@Composable
internal fun Tab(memories: TabMemories, place: NavKey, content: @Composable () -> Unit) = CompositionLocalProvider(LocalTabMemory provides memories.of(place), content)

/** The current tab's memory, or one that lasts as long as this composition where there is no tab. */
@Composable
internal fun rememberTabMemory(): TabMemory {
    val tab = LocalTabMemory.current
    val scope = rememberCoroutineScope()
    return tab ?: remember(scope) { TabMemory(scope) }
}

/** [flow] collected through the tab's memory under [slot]: back on the tab, the first frame shows its last value and not [initial]. */
@Composable
internal fun <T> rememberRetained(slot: String, params: Any? = null, initial: T, flow: () -> Flow<T>): State<T> {
    val memory = rememberTabMemory()
    return remember(memory, slot, params) { memory.state(slot, params, initial, flow) }.collectAsStateWithLifecycle()
}
