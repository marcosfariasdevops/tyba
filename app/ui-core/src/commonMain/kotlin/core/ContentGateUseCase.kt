package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Immutable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sfwModeOffered
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** The top bars' quick SFW switch (docs/ui.md): [offered] while the age limit is above Suggestive, and whether SFW mode is [on]. */
@Immutable
data class SfwToggle(val offered: Boolean = false, val on: Boolean = false)

/**
 * The content gate (docs/library.md): the age limit and SFW mode every drawn item goes through, the quick SFW switch, and which setting emptied
 * a stored list. Turning SFW mode on or off is a write of `SfwModePref` the ViewModel makes.
 */
class ContentGateUseCase(private val prefs: PrefStore, private val gatekeeper: ContentGatekeeper) {
    /** The gate: the limit, SFW mode and its style, and the keys of the installed adult and mixed sources. */
    fun gate(): Flow<ContentGate> = gatekeeper.contentGate()

    /** [gate] with the stored ratings the lists of follows go by: the one `App` provides. */
    fun followGate(): Flow<ContentGate> = gatekeeper.followGate()

    /** The quick SFW switch, kept current. */
    fun sfw(): Flow<SfwToggle> = combine(prefs.pref(MaxContentRatingPref), prefs.pref(SfwModePref)) { max, on -> SfwToggle(sfwModeOffered(max), on) }.distinctUntilChanged()

    /** Why every stored row of [list] is hidden by the gate, live; null when nothing is stored or something shows. A list's empty state says which setting to change. */
    fun hiddenBy(list: StoredList): Flow<HiddenBy?> = gatekeeper.hiddenBy(list)
}
