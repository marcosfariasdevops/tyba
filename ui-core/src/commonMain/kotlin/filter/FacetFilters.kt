package io.gitlab.marcosfariasdev.tyba.sharedui.filter

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * What the filters of a list draw: the [picks] that narrow it, the [draft] its open editor holds, null while the editor is closed, and the values they offer by
 * facet ([offers], from [FacetRows.offered]).
 */
@Immutable
data class FacetFilterState(val picks: FacetSelection = FacetSelection(), val draft: FacetSelection? = null, val offers: Map<FacetKind, List<FacetValue>> = emptyMap())

/**
 * The local filters of one list (docs/ui.md), the state holder its screen passes down instead of the ViewModel that owns it: what is picked and the staged draft
 * of the editor. Both live in [handle], so they survive process death, and neither writes a preference. Each value is included or excluded, several per facet.
 * [owner] keeps apart the lists that share one [handle]. A quick chip or an applied one used beside the open editor changes its draft too, so applying it keeps
 * the change.
 */
class FacetFilters(handle: SavedStateHandle, owner: String = "") {
    private val picked = handle.getMutableStateFlow(owner + PICKS, ArrayList<String>())

    // why: an empty list is a closed editor, since the draft of an open one starts with a line of its own
    private val staged = handle.getMutableStateFlow(owner + DRAFT, ArrayList<String>())
    private val list = handle.getMutableStateFlow(owner + LIST, "")

    val state: Flow<FacetFilterState> = combine(picked, staged) { picks, draft -> stateOf(picks, draft) }

    /** What the handle holds now, for a first frame. */
    val now: FacetFilterState get() = stateOf(picked.value, staged.value)

    /** Picks [family] on the quick media chips, in place of every other media pick, or All (null). */
    fun pickMedia(family: FeedKind?) = change { it.withMedia(family) }

    /** Takes the pick [value] off the list. */
    fun remove(value: FacetValue) = change { it.clear(value) }

    /** Takes every pick off the list. */
    fun clear() = change { FacetSelection() }

    /** Takes off every pick that has a chip of its own: not a single media family, which the quick chips show. */
    fun clearApplied() {
        val family = now.picks.quickFamily
        change { FacetSelection().withMedia(family) }
    }

    /** Opens the editor on what narrows the list now, or closes it without its edits. */
    fun toggleEditor() = stage(if (now.draft == null) now.picks else null)

    /** Includes ([Polarity.INCLUDE]), excludes or lifts (null) [value] in the open editor, without touching the list. */
    fun edit(value: FacetValue, to: Polarity?) {
        val draft = now.draft ?: return
        stage(
            when (to) {
                Polarity.INCLUDE -> draft.include(value, EitherWay)
                Polarity.EXCLUDE -> draft.exclude(value, EitherWay)
                null -> draft.clear(value)
            },
        )
    }

    /** Empties the draft and keeps the editor open. */
    fun reset() = stage(FacetSelection())

    /** Commits the draft and closes the editor. */
    fun apply() {
        now.draft?.let(::keep)
        cancel()
    }

    /** Closes the editor without its edits. */
    fun cancel() = stage(null)

    /** The filters now narrow the list called [name]: picks made in another one go, as they were about what that one held. */
    fun over(name: String) {
        if (list.value == name) return
        list.value = name
        clear()
        cancel()
    }

    /** Keeps the picks and the edits whose value is still [offered] at all, as a deleted group is not; a value that only finds nothing now stays. */
    fun retain(offered: (FacetValue) -> Boolean) {
        val held = now
        fun FacetSelection.kept() = FacetSelection(included.kept(offered), excluded.kept(offered))
        if (held.picks.kept() != held.picks) keep(held.picks.kept())
        if (held.draft != null && held.draft.kept() != held.draft) stage(held.draft.kept())
    }

    private fun Map<FacetKind, Set<FacetValue>>.kept(offered: (FacetValue) -> Boolean) = mapValues { (_, values) -> values.filterTo(LinkedHashSet(), offered) }.filterValues { it.isNotEmpty() }

    private fun FacetSelection.withMedia(family: FeedKind?): FacetSelection = clear(FacetKind.MEDIA).let { if (family == null) it else it.include(familyFacet(family), EitherWay) }

    private fun change(by: (FacetSelection) -> FacetSelection) {
        val held = now
        keep(by(held.picks))
        held.draft?.let { stage(by(it)) }
    }

    private fun keep(picks: FacetSelection) {
        picked.value = ArrayList(picks.toLines())
    }

    private fun stage(draft: FacetSelection?) {
        staged.value = if (draft == null) ArrayList() else ArrayList(listOf(OPEN) + draft.toLines())
    }

    private companion object {
        const val PICKS = "facets"
        const val DRAFT = "facetsDraft"
        const val LIST = "facetsList"
        const val OPEN = "open"
        val EitherWay = FacetCapabilities(exclude = true)

        fun stateOf(picks: List<String>, draft: List<String>) = FacetFilterState(facetSelectionOf(picks), if (draft.isEmpty()) null else facetSelectionOf(draft))
    }
}
