package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Immutable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchTriggerPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.searchKeyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** The search keys' settings (docs/ui.md): the [trigger] that starts a key in a search field, and the keys the user set by source key. */
@Immutable
internal data class SearchKeys(val trigger: String = SearchTriggerPref.default, val overrides: Map<String, String> = emptyMap())

/** Search keys (docs/ui.md): a key typed after the trigger narrows a search to one source; each source has a default the user can change. */
internal class SearchKeysUseCase(private val prefs: PrefStore, private val browse: BrowseRepository) {
    /** The trigger and the keys the user set, kept current. */
    fun keys(): Flow<SearchKeys> = combine(prefs.pref(SearchTriggerPref), browse.searchKeyOverrides(), ::SearchKeys)

    /** Stores [key] as the search key of the source [sourceKey]; blank goes back to the default. */
    suspend fun setKey(sourceKey: String, key: String) = prefs.set(searchKeyPref(sourceKey), key)

    /** Stores [trigger] as what starts a key. */
    suspend fun setTrigger(trigger: String) = prefs.set(SearchTriggerPref, trigger)
}
