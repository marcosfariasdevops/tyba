package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.Work
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkEvidence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSuggestion
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.series.seriesVisibility
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The chips of Library › Suggestions; [KEPT] shows what the user keeps separate. */
internal enum class SuggestionFilter { ALL, SERIES, COMICS, LINKS, KEPT }

/** One suggestion as the page draws it; [blurred] by SFW mode. */
@Immutable
internal data class SuggestionRow(val suggestion: WorkSuggestion, val blurred: Boolean) {
    val id: String = suggestion.run { "${into.home.source}/${into.home.seriesId}|${other.home.source}/${other.home.seriesId}" }
}

/** [rows] are those of [filter], null until read; [total] is how many wait for an answer, [selected] the ids picked among [rows] and [names] each source's name. */
@Immutable
internal data class SuggestionsUiState(
    val rows: List<SuggestionRow>? = null,
    val total: Int = 0,
    val filter: SuggestionFilter = SuggestionFilter.ALL,
    val selected: Set<String> = emptySet(),
    val names: Map<String, String> = emptyMap(),
)

private class Suggested(val waiting: List<SuggestionRow>, val kept: List<SuggestionRow>)

/** Library › Suggestions (docs/library.md): the works that look like one, joined or kept separate one or many at once. */
internal class SuggestionsViewModel(
    handle: SavedStateHandle,
    private val works: WorkRepository,
    private val sources: WorkSourceRepository,
    tracking: TrackingRepository,
    gate: ContentGateUseCase,
    installed: InstalledSourcesUseCase,
) : ViewModel() {
    private val filter = handle.getMutableStateFlow(FILTER, SuggestionFilter.ALL.name)
    private val picked = handle.getMutableStateFlow(PICKED, ArrayList<String>())

    // why: until the follows' ratings are read every series counts as the strictest, and the page would say for a moment that it has nothing
    private val read = gate.followGate().filter { it.followRatings != null }

    private val suggested = combine(works.suggestions(), works.keptSeparate(), read, tracking.savedWorks().map { it.ratings }.distinctUntilChanged()) { waiting, kept, now, ratings ->
        Suggested(waiting.rows(now, ratings), kept.rows(now, ratings))
    }

    val uiState: StateFlow<SuggestionsUiState> = combine(suggested, filter, picked, installed.sources()) { all, name, ids, sources ->
        val chip = SuggestionFilter.entries.firstOrNull { it.name == name } ?: SuggestionFilter.ALL
        val rows = if (chip == SuggestionFilter.KEPT) all.kept else all.waiting.filter { chip.takes(it.suggestion) }
        val selected = if (chip == SuggestionFilter.KEPT) emptySet() else rows.mapTo(HashSet()) { it.id }.apply { retainAll(ids.toSet()) }
        SuggestionsUiState(rows, all.waiting.size, chip, selected, sources.everySource.associate { it.key to it.name } + sources.names)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), SuggestionsUiState())

    fun setFilter(chip: SuggestionFilter) {
        filter.value = chip.name
        clearSelection()
    }

    fun toggle(id: String) {
        picked.value = ArrayList(if (id in picked.value) picked.value - id else picked.value + id)
    }

    fun selectAll() {
        picked.value = ArrayList(uiState.value.rows.orEmpty().map { it.id })
    }

    fun clearSelection() {
        picked.value = ArrayList()
    }

    /** Joins the two works of each row of [ids]. */
    fun join(ids: Set<String>) {
        val chosen = chosen(ids)
        clearSelection()
        viewModelScope.launch {
            for (s in chosen) sources.join(s.into.info ?: continue, s.other.info ?: continue)
        }
    }

    /** Keeps the two works of each row of [ids] apart and returns them, for [suggestAgain] to undo. */
    suspend fun keepSeparate(ids: Set<String>): List<WorkSuggestion> {
        val chosen = chosen(ids)
        clearSelection()
        works.keepSeparate(chosen)
        return chosen
    }

    /** Keeps [suggestion] apart again, the undo of [suggestAgain]: its row has left the page by then, so no id finds it. */
    suspend fun keepSeparate(suggestion: WorkSuggestion) {
        works.keepSeparate(listOf(suggestion))
    }

    suspend fun suggestAgain(suggestions: List<WorkSuggestion>) {
        works.suggestAgain(suggestions)
    }

    private fun chosen(ids: Set<String>) = uiState.value.rows.orEmpty().filter { it.id in ids }.map { it.suggestion }

    private fun SuggestionFilter.takes(s: WorkSuggestion) = when (this) {
        SuggestionFilter.SERIES -> s.into.type == ContentType.VIDEO
        SuggestionFilter.COMICS -> s.into.type == ContentType.COMIC
        SuggestionFilter.LINKS -> WorkEvidence.MEDIA_LINK in s.evidence
        SuggestionFilter.ALL, SuggestionFilter.KEPT -> true
    }

    // why: the rows and their count leave out what the age limit hides, since either would say that it is there
    private fun List<WorkSuggestion>.rows(gate: ContentGate, ratings: Map<SubKey, ContentRating>) = mapNotNull { s ->
        val seen = maxOf(gate.visibility(s.into, ratings), gate.visibility(s.other, ratings))
        if (seen == ContentVisibility.HIDE) null else SuggestionRow(s, seen == ContentVisibility.BLUR)
    }

    private fun ContentGate.visibility(work: Work, ratings: Map<SubKey, ContentRating>) = work.sources.maxOf { member ->
        val (source, seriesId) = member.key
        seriesVisibility(source, seriesId, ratings[SubKey(work.home.source, work.home.seriesId)])
    }

    private companion object {
        const val FILTER = "filter"
        const val PICKED = "picked"

        // why: the state keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
