package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.WalkUnfinishedException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update

/** How far the lookup of a chapter beside the open one got. */
enum class Lookup {
    LOOKING,

    /** There is that chapter, or none. */
    KNOWN,

    /** It read all the pages an opening may; it goes on once someone goes there. */
    PAUSED,

    /** A page failed, so nothing is known until it is tried again. */
    FAILED,
}

/** The chapter on one side of the open one (docs/reader.md): [item], or none; only [Lookup.KNOWN] says that there is none. [tries] counts how often the lookup was told to go on. */
@Immutable
data class Neighbour(val item: PlayItem? = null, val lookup: Lookup = Lookup.LOOKING, val tries: Int = 0) {
    /** What the button that goes there does: [open] with the chapter, [look] when the lookup stopped before it could tell, else nothing. */
    fun step(look: () -> Unit, open: (PlayItem) -> Unit): (() -> Unit)? = when {
        item != null -> {
            { open(item) }
        }

        lookup == Lookup.PAUSED || lookup == Lookup.FAILED -> look

        else -> null
    }
}

/**
 * Looks up the chapter on one side of the open one, of [source], with [find], which gets the newest of [given] and reads only the pages near the open chapter
 * unless told `further`; [further] asks it to go on.
 */
internal class NeighbourLookup<T>(private val source: String, private val sourceId: String?, given: Flow<T>, private val find: suspend (given: T, further: Boolean) -> Item?) {
    private val asks = MutableStateFlow(0)
    private var shown = 0

    /** Looks as soon as it is collected, and again at each [further] and each new given value. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val neighbour: Flow<Neighbour> = combine(given.distinctUntilChanged(), asks, ::Pair).transformLatest { (with, ask) ->
        // why: collected again, as after a while in the background, it keeps showing what it found until it has looked
        if (ask != shown) emit(Neighbour(tries = ask))
        val found = look(further = ask > 0) { find(with, it) }
        shown = ask
        emit(found.copy(tries = ask))
    }

    /** Goes on with a lookup that stopped, past the pages near the chapter; a failed page is asked for again. */
    fun further() = asks.update { it + 1 }

    private suspend fun look(further: Boolean, find: suspend (Boolean) -> Item?): Neighbour = runCatchingExceptions {
        Neighbour(find(further)?.toPlayItem(source, sourceId), Lookup.KNOWN)
    }.getOrElse { e ->
        if (e !is WalkUnfinishedException) println("(tyba.reader) chapter lookup failed: ${e.errorText()}")
        // why: a walk that stops at its cap although told to go on would only stop there again by itself, so it waits for a press like a failed one
        Neighbour(lookup = if (e is WalkUnfinishedException && !further) Lookup.PAUSED else Lookup.FAILED)
    }
}

/** The press on a chapter's button that waits for its lookup: [end] the next chapter's, else the previous one's, pressed after [tries] of them. */
internal data class AwaitedPress(val end: Boolean, val tries: Int)

/** Which chapter the reader opens once it is found. One at a time: the last press counts. */
@Stable
internal class AwaitedChapter {
    var press: AwaitedPress? by mutableStateOf(null)
}

/**
 * What the button to [neighbour] does, [Neighbour.step]: where the chapter is not found yet it goes on looking ([look]) and has it opened ([open]) as soon as it is.
 * A lookup that fails, or finds no chapter, ends the wait. [awaited] lasts as long as the reader stays where the button was pressed.
 */
@Composable
internal fun awaitedStep(neighbour: Neighbour, end: Boolean, awaited: AwaitedChapter, look: () -> Unit, open: (PlayItem) -> Unit): (() -> Unit)? {
    val openNow by rememberUpdatedState(open)
    val press = awaited.press?.takeIf { it.end == end }
    SideEffect(press, neighbour) {
        if (press == null) return@SideEffect
        val item = neighbour.item
        if (item != null || (neighbour.lookup != Lookup.LOOKING && neighbour.tries > press.tries)) awaited.press = null
        if (item != null) openNow(item)
    }
    return neighbour.step(
        look = {
            awaited.press = AwaitedPress(end, neighbour.tries)
            look()
        },
        open = open,
    )
}

/** What this finds, or that there is no chapter where nothing is to be looked up. */
internal fun NeighbourLookup<*>?.orNone(): Flow<Neighbour> = this?.neighbour ?: flowOf(Neighbour(lookup = Lookup.KNOWN))
