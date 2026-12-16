package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.savedstate.serialization.SavedStateConfiguration

/**
 * The app's back stacks (Navigation 3, docs/ui.md): one per top-level place, each starting at the place's own page, and the place showing.
 * The Feed's stack lies under whichever place shows, so Back from another place's own page returns to the Feed as it was left, and a place
 * keeps its pages while another shows. Only the [Navigator] changes them; App shows [shown] with `NavDisplay`.
 */
internal class NavState(private val stacks: Map<PlaceRoot, MutableList<NavKey>>, current: MutableState<PlaceRoot>) {
    /** Fresh stacks, each holding only its place's own page, with the Feed showing. */
    constructor() : this(places.associateWith { mutableStateListOf<NavKey>(it) }, mutableStateOf(FeedRoute))

    /** The place showing. */
    var current: PlaceRoot by current
        private set

    /** Counts every change, so the mouse's forward button can tell whether the user moved since its back. */
    var moves by mutableIntStateOf(0)
        private set

    /** The pages of [place], its own page first. */
    fun stack(place: PlaceRoot): List<NavKey> = stacks.getValue(place)

    /** The places whose stacks show, bottom first: the Feed's, then the current place's. */
    val shownPlaces: List<PlaceRoot> get() = if (current == FeedRoute) listOf(FeedRoute) else listOf(FeedRoute, current)

    /** Every page that shows or that Back reveals, bottom first. */
    val shown: List<NavKey> get() = shownPlaces.flatMap(::stack)

    /** The page showing. */
    val top: NavKey get() = stacks.getValue(current).last()

    /** Pushes [page] on the current place's stack; with [singleTop], not when it is already on top. */
    fun push(page: NavKey, singleTop: Boolean = false) {
        if (singleTop && top == page) return
        stacks.getValue(current).add(page)
        moves++
    }

    /** Pops the page showing; from a place's own page, shows the Feed, keeping the place's stack. Does nothing at the Feed's own page. */
    fun pop() {
        val stack = stacks.getValue(current)
        when {
            stack.size > 1 -> stack.removeAt(stack.lastIndex)
            current != FeedRoute -> current = FeedRoute
            else -> return
        }
        moves++
    }

    /** Pops the current place's stack down to its own page. */
    fun popToRoot() {
        val stack = stacks.getValue(current)
        if (stack.size == 1) return
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
        moves++
    }

    /** Shows [place] with the pages it held when it was left. */
    fun switchTo(place: PlaceRoot) {
        if (current == place) return
        current = place
        moves++
    }
}

/** How each place's back stack is saved: every route through [navKeys]. */
internal val navStackConfiguration = SavedStateConfiguration { serializersModule = navKeys }

private val PlaceSaver = Saver<MutableState<PlaceRoot>, Int>(save = { places.indexOf(it.value) }, restore = { mutableStateOf(places[it]) })

/** App's [NavState]: the stacks and the place showing survive a configuration change and process death. */
@Composable
internal fun rememberNavState(): NavState {
    val stacks = places.map { place -> key(place) { rememberNavBackStack(navStackConfiguration, place) } }
    val current = rememberSaveable(saver = PlaceSaver) { mutableStateOf(FeedRoute) }
    // why: rememberNavBackStack hands back the same stack for the composition's lifetime, so the first ones are the ones to keep
    return remember { NavState(places.zip(stacks).toMap(), current) }
}

/**
 * The entries `NavDisplay` shows for [state], made by [provider]: each place's stack is decorated with its own saved state and ViewModel stores
 * (one ViewModel and SavedStateHandle per entry), and stays decorated while another place shows, so a place comes back as it was left.
 */
@Composable
internal fun rememberShownEntries(state: NavState, provider: (NavKey) -> NavEntry<NavKey>): List<NavEntry<NavKey>> {
    val decorated = places.associateWith { place ->
        key(place) {
            val decorators = listOf(rememberSaveableStateHolderNavEntryDecorator<NavKey>(), rememberViewModelStoreNavEntryDecorator())
            // why: the same route can sit twice in a stack (a channel, its media link, the channel again) and in two stacks; each entry keeps a state of its own
            val entries = state.stack(place).mapIndexed { i, page ->
                val entry = provider(page)
                NavEntry(page, contentKey = "$place/$i/$page", metadata = entry.metadata) { entry.Content() }
            }
            rememberDecoratedNavEntries(entries, decorators)
        }
    }
    return state.shownPlaces.flatMap(decorated::getValue)
}
