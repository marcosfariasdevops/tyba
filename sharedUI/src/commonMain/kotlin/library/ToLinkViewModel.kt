package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.LinkTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.LinkedWorks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.Looking
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.RefusedFinds
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.RemovedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.ToLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.WaitingWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.WorkFind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScaleTypes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.scoreScalePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.totalEntries
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.series.seriesVisibility
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The chips of Library › To link. */
internal enum class ToLinkFilter { ALL, FOUND, NO_SOURCE, SERIES, COMICS }

/** One waiting work as the page draws it: what the sources have for it ([finds], the first is the one offered), [blurred] by SFW mode, and the [scale] its score shows in. */
@Immutable
internal data class ToLinkRow(val work: PendingWork, val finds: List<WorkFind>, val blurred: Boolean, val scale: ScoreScale) {
    val id: String get() = work.id
    val offered: WorkFind? get() = finds.firstOrNull()
}

/** A series chosen by hand for the work [workId], which waits for a yes: [from] is its source's key. [saved]: the user has it in Library already. */
@Immutable
internal data class LinkPick(val workId: String, val target: LinkTarget, val from: String, val year: Int?, val blurred: Boolean, val saved: Boolean)

/**
 * [all] is every waiting work, null until read, and [rows] those of [filter]; [selected] are the ids picked among them. [looking]: the search for them, while
 * it runs. [choosing] is the work a source is searched for by hand, and [pick] the series chosen for one.
 */
@Immutable
internal data class ToLinkUiState(
    val all: List<ToLinkRow>? = null,
    val filter: ToLinkFilter = ToLinkFilter.ALL,
    val selected: Set<String> = emptySet(),
    val looking: Looking? = null,
    val installed: InstalledSources = InstalledSources(),
    val choosing: ToLinkRow? = null,
    val pick: LinkPick? = null,
) {
    val rows: List<ToLinkRow> = all.orEmpty().filter { filter.takes(it) }
    val total: Int get() = all.orEmpty().size
    val found: Int = all.orEmpty().count { it.finds.isNotEmpty() }

    /** Each source's name by its key, and each extension's by its id. */
    val names: Map<String, String> = installed.everySource.associate { it.key to it.name } + installed.names
}

private fun ToLinkFilter.takes(row: ToLinkRow) = when (this) {
    ToLinkFilter.ALL -> true
    ToLinkFilter.FOUND -> row.finds.isNotEmpty()
    ToLinkFilter.NO_SOURCE -> row.finds.isEmpty()
    ToLinkFilter.SERIES -> !row.work.type.readable
    ToLinkFilter.COMICS -> row.work.type.readable
}

/** Library › To link (docs/library.md): the imported works that wait for a source, linked to what the extensions have for them or to what the user searches for. */
internal class ToLinkViewModel(
    handle: SavedStateHandle,
    private val toLink: ToLinkRepository,
    gate: ContentGateUseCase,
    installed: InstalledSourcesUseCase,
    prefs: PrefStore,
    browse: BrowseRepository,
    private val series: SeriesRepository,
) : ViewModel() {
    private val filter = handle.getMutableStateFlow(FILTER, ToLinkFilter.ALL.name)
    private val picked = handle.getMutableStateFlow(PICKED, ArrayList<String>())
    private val choosing = handle.getMutableStateFlow(CHOOSING, "")
    private val pick = MutableStateFlow<LinkPick?>(null)

    /** The search for a source of the work that is being chosen for. */
    val search: SearchSession by lazy { browse.searchSession(viewModelScope) }

    private class Waiting(val rows: List<ToLinkRow>, val installed: InstalledSources)

    private val scales = combine(ScoreScaleTypes.map { prefs.pref(scoreScalePref(it)) }) { ScoreScaleTypes.map { t -> scoreScalePref(t).key }.zip(it.toList()).toMap() }

    // why: until the follows' ratings are read every series counts as the strictest, and the page would say for a moment that it has nothing
    private val waiting = combine(toLink.works(), gate.followGate().filter { it.followRatings != null }, installed.sources(), scales) { works, now, sources, scales ->
        val shown = sources.browseSources.orEmpty().map { it.key }.toSet()
        Waiting(
            works.mapNotNull { w ->
                val seen = w.visibility(now, shown)
                val scale = scoreScalePref(w.work.type).let { scales[it.key] ?: it.default }
                // why: a work leaves with what the age limit hides of it, since its title alone would say that it is there
                if (seen == ContentVisibility.HIDE) null else ToLinkRow(w.work, w.finds, seen == ContentVisibility.BLUR, scale)
            },
            sources,
        )
    }

    private fun WaitingWork.visibility(gate: ContentGate, shown: Set<String>): ContentVisibility = finds.maxOfOrNull { f ->
        if (f.sourceKey in shown) gate.seriesVisibility(f.target.source, f.target.seriesId, f.contentRating) else ContentVisibility.HIDE
    } ?: ContentVisibility.SHOW

    private val byHand = combine(choosing, pick) { id, pick -> id to pick }

    val uiState: StateFlow<ToLinkUiState> = combine(waiting, filter, picked, toLink.looking, byHand) { waiting, name, ids, looking, (choosing, pick) ->
        val chip = ToLinkFilter.entries.firstOrNull { it.name == name } ?: ToLinkFilter.ALL
        val all = waiting.rows
        val selected = all.filter { it.finds.isNotEmpty() && chip.takes(it) }.mapTo(HashSet()) { it.id }.apply { retainAll(ids.toSet()) }
        ToLinkUiState(all, chip, selected, looking, waiting.installed, all.firstOrNull { it.id == choosing }, pick?.takeIf { p -> all.any { it.id == p.workId } })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), ToLinkUiState())

    fun setFilter(chip: ToLinkFilter) {
        filter.value = chip.name
        clearSelection()
    }

    /** Picks the work or takes it out of the picks; only one that a source has can be picked. */
    fun toggle(id: String) {
        picked.value = ArrayList(if (id in picked.value) picked.value - id else picked.value + id)
    }

    /** Picks every work of the page that a source has. */
    fun selectFound() {
        picked.value = ArrayList(uiState.value.rows.filter { it.finds.isNotEmpty() }.map { it.id })
    }

    fun clearSelection() {
        picked.value = ArrayList()
    }

    /** Opens the search for a source of the work [id]. */
    fun choose(id: String) {
        search.clear()
        choosing.value = id
    }

    /** Leaves the search for a source. */
    fun stopChoosing() {
        choosing.value = ""
        search.clear()
    }

    /** Asks whether the work [id] is [target], a series of the source [from]; what a search does not say of it, such as its [year], is asked of the source meanwhile. */
    fun ask(id: String, target: LinkTarget, from: String, blurred: Boolean, year: Int? = null) {
        viewModelScope.launch {
            val asked = LinkPick(id, target, from, year, blurred, toLink.isSaved(target.source, target.seriesId))
            pick.value = asked
            if (year != null && target.entries != null) return@launch
            val known = runCatchingExceptions { series.info(target.source, target.seriesId).series }.getOrNull() ?: return@launch
            pick.compareAndSet(asked, asked.copy(target = target.copy(poster = target.poster ?: known.poster, entries = target.entries ?: known.totalEntries()), year = year ?: known.year))
        }
    }

    fun dismissPick() {
        pick.value = null
    }

    /** Links the series that waits for a yes; [onLinked] gets what was done, for [undo]. */
    fun linkPick(onLinked: suspend (LinkedWorks) -> Unit) {
        val yes = pick.value ?: return
        dismissPick()
        stopChoosing()
        link(mapOf(yes.workId to yes.target), onLinked)
    }

    /** Links each work of [ids] to the series offered for it; [onLinked] gets what was done, for [undo]. */
    fun linkFound(ids: Set<String>, onLinked: suspend (LinkedWorks) -> Unit) {
        val targets = uiState.value.all.orEmpty().filter { it.id in ids }.mapNotNull { row -> row.offered?.let { row.id to it.target } }.toMap()
        clearSelection()
        link(targets, onLinked)
    }

    // why: in the ViewModel's scope, since many works take a moment to link and the page may be left before
    private fun link(targets: Map<String, LinkTarget>, onLinked: suspend (LinkedWorks) -> Unit) {
        viewModelScope.launch {
            val linked = toLink.link(targets)
            if (linked.count > 0) onLinked(linked)
        }
    }

    suspend fun undo(linked: LinkedWorks) {
        toLink.undo(linked)
    }

    /** Takes back what the sources have for the works [ids], for good; [offerAgain] undoes it. */
    suspend fun refuse(ids: Set<String>): RefusedFinds {
        clearSelection()
        return toLink.refuse(ids)
    }

    suspend fun offerAgain(refused: RefusedFinds) {
        toLink.offerAgain(refused)
    }

    /** Takes the work off the list; [restore] undoes it. */
    suspend fun remove(id: String): RemovedWork? = toLink.remove(id)

    suspend fun restore(removed: RemovedWork) {
        toLink.restore(removed)
    }

    private companion object {
        const val FILTER = "filter"
        const val PICKED = "picked"
        const val CHOOSING = "choosing"

        // why: the state keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
