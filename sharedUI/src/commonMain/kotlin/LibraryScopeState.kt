package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LibraryScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ScopeChoices
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.feedFilterOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.saved
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.within

/**
 * A Library scope (GLOSSARY) as screen state: the user's picks, reconciled with what the app offers now. [scope] never shows a pick the
 * [choices] no longer offer; [offer] drops such picks for good, outside composition, so they do not come back with the choice.
 */
@Stable
internal class LibraryScopeState(selection: FeedFilter = FeedFilter()) {
    private var picked by mutableStateOf(selection)
    private var offered by mutableStateOf<ScopeChoices?>(null)

    /** What the scope bar offers; null until loaded (every pick is kept until then, so a restored one survives the first frame). */
    val choices: ScopeChoices? get() = offered

    /** The selection within [choices], with its chips and toggles. */
    val scope: LibraryScope get() = picked.within(offered)

    /** Replaces the selection; picks the choices do not offer drop out. */
    fun set(selection: FeedFilter) {
        picked = selection.within(offered).selection
    }

    /** New choices: picks they no longer offer drop out of the stored selection. */
    fun offer(choices: ScopeChoices) {
        offered = choices
        picked = picked.within(choices).selection
    }

    companion object {
        /** Saves the selection as [FeedFilter.saved] does; the choices are loaded again. */
        @Suppress("UNCHECKED_CAST")
        val Saver: Saver<LibraryScopeState, Any> = Saver(
            save = { it.picked.saved() },
            restore = { LibraryScopeState(feedFilterOf(it as List<Any?>)) },
        )
    }
}

/** A [LibraryScopeState] that survives recreation and follows [GroupRepository.scopeChoices]. */
@Composable
internal fun rememberLibraryScope(library: Library): LibraryScopeState {
    // why: the tab keeps the last choices (#433), so a return draws the scope bar in its first frame; later ones arrive as before
    val choices by rememberRetained("scopeChoices", library, null) { library.groups.scopeChoices() }
    return rememberLibraryScope(choices)
}

/** A [LibraryScopeState] that survives recreation and follows [choices], a ViewModel's [GroupRepository.scopeChoices] (null until loaded). */
@Composable
internal fun rememberLibraryScope(choices: ScopeChoices?): LibraryScopeState {
    val state = rememberSaveable(saver = LibraryScopeState.Saver) { LibraryScopeState() }
    // why: offered in this composition, before the bar below reads it; an effect would draw one frame without the chips
    @Suppress("RememberReturnType")
    remember(state, choices) { choices?.let(state::offer) }
    return state
}
