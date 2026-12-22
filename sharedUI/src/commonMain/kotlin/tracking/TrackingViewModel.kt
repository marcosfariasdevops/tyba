package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.CollectionFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ContinueItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.SavedWorks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScaleTypes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackSort
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.collection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.scoreScalePref
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One list of the collection (docs/library.md): the works of [status], the works tagged [tag], or, with neither, every saved work. */
@Immutable
internal data class CollectionList(val status: TrackStatus? = null, val tag: String? = null)

/**
 * The custom covers by source and work id. A ByteArray compares by reference, so a plain map would make every re-query look like a change in the state;
 * this compares the bytes.
 */
internal class Covers(private val bytes: Map<Pair<String, String>, ByteArray>) {
    operator fun get(key: Pair<String, String>): ByteArray? = bytes[key]

    override fun equals(other: Any?): Boolean = other is Covers && bytes.keys == other.bytes.keys && bytes.all { (k, v) -> v.contentEquals(other.bytes.getValue(k)) }

    override fun hashCode(): Int = bytes.entries.fold(0) { h, (k, v) -> h + 31 * k.hashCode() + v.contentHashCode() }
}

/** What the filters and the search of the open [list] narrow it by, on top of what the list itself holds. */
@Immutable
internal data class ListPicks(val list: CollectionList = CollectionList(), val status: TrackStatus? = null, val tag: String? = null, val query: String = "")

/**
 * What the collection and Library's list of its parts draw (docs/ui.md). [rows] is null until the first query answers, so the first frame is empty and not "nothing saved";
 * [continuing] is what the Continue row offers and [ratings] the age ratings known of the works, which the content gate reads; [covers] holds the custom covers by source and work id; [scales] is the score scale of each type that has one.
 * [family] is the media chip picked, which every list keeps, and [picks] the filters of the list they were picked in.
 */
@Immutable
internal data class TrackingUiState(
    val rows: List<TrackedWork>? = null,
    val continuing: List<ContinueItem> = emptyList(),
    val ratings: Map<SubKey, ContentRating> = emptyMap(),
    val covers: Covers = Covers(emptyMap()),
    val family: FeedKind? = null,
    val picks: ListPicks = ListPicks(),
    val sort: TrackSort = TrackSort.UPDATED,
    val stats: Boolean = false,
    val renaming: Boolean = false,
    val deleting: Boolean = false,
    val scales: Map<ContentType, ScoreScale> = ScoreScaleTypes.associateWith { scoreScalePref(it).default },
) {
    /** Everything that narrows [list]: its own status or tag, and what was picked in it. */
    fun filter(list: CollectionList): CollectionFilter {
        val p = if (picks.list == list) picks else ListPicks(list)
        return CollectionFilter(list.status ?: p.status, list.tag ?: p.tag, family, p.query)
    }

    /** What [gate] does with [work], by the rating known of it, else by its source's. */
    fun visibility(gate: ContentGate, work: TrackedWork): ContentVisibility = gate.visibility(work.source, ratings[SubKey(work.source, work.seriesId)])

    /** What [gate] does with [item]: the stricter of its entry's and its work's. */
    fun visibility(gate: ContentGate, item: ContinueItem): ContentVisibility = maxOf(gate.visibility(item.last), item.work?.let { visibility(gate, it) } ?: ContentVisibility.SHOW)

    /** This state without what [gate] hides; blurred works stay, for their cards to blur. */
    fun shown(gate: ContentGate): TrackingUiState = copy(
        rows = rows?.filter { visibility(gate, it) != ContentVisibility.HIDE },
        continuing = continuing.filter { visibility(gate, it) != ContentVisibility.HIDE },
    )

    /** Why [gate] hides every work of [list]; null when it holds none or one shows. */
    fun hiddenBy(gate: ContentGate, list: CollectionList): HiddenBy? = gate.emptiedBy(rows.orEmpty().collection(CollectionFilter(list.status, list.tag), TrackSort.UPDATED), { it.source }, { ratings[SubKey(it.source, it.seriesId)] })

    /** The scale that scores of [type] show in; lives share the videos' and audiobooks the books', as their settings do. */
    fun scaleOf(type: ContentType): ScoreScale = scales.getValue(
        when (type) {
            ContentType.LIVE -> ContentType.VIDEO
            ContentType.AUDIOBOOK -> ContentType.BOOK
            else -> type
        },
    )
}

/**
 * The collection's state over [tracking] and [artwork] (docs/ui.md): every saved work, what to continue ([series] names the entry), the custom covers, the
 * filters, the search, the sort, the Statistics page and the rename and delete dialogs of a tag. All of it but the rows lives in [handle], so it survives
 * process death. Which list is open stays with Library's selection.
 */
internal class TrackingViewModel(private val tracking: TrackingRepository, private val series: SeriesRepository, artwork: ArtworkRepository, handle: SavedStateHandle, private val prefs: PrefStore) : ViewModel() {
    private val familyName = handle.getMutableStateFlow<String?>(FAMILY, null)

    // why: the list a pick belongs to, its status and its tag, then the picks: one value, so a pick and the list it was made in never part
    private val picked = handle.getMutableStateFlow(PICKS, ArrayList(savedPicks(ListPicks())))
    private val sort = handle.getMutableStateFlow(SORT, TrackSort.UPDATED.name)
    private val stats = handle.getMutableStateFlow(STATS, false)
    private val renaming = handle.getMutableStateFlow(RENAMING, false)
    private val deleting = handle.getMutableStateFlow(DELETING, false)

    // why: the search field reads its text in the frame it is typed; the filtered list follows through the state
    private var typed: ListPicks by mutableStateOf(readPicks(picked.value))

    private val works = combine(tracking.savedWorks(), artwork.customCovers()) { saved, covers -> Works(saved, Covers(covers)) }

    private val narrowing = combine(familyName, picked, sort) { family, p, order -> Narrowing(familyOf(family), readPicks(p), sortOf(order)) }

    private val dialogs = combine(stats, renaming, deleting) { s, r, d -> Dialogs(s, r, d) }

    // why: prefState holds the stored scales from the first frame, so a score is drawn on its own scale at once and not on the default first
    private val scaleStates = ScoreScaleTypes.map { prefs.prefState(scoreScalePref(it)) }

    private val scales = combine(scaleStates) { ScoreScaleTypes.zip(it.toList()).toMap() }

    val uiState: StateFlow<TrackingUiState> = combine(works, narrowing, dialogs, scales) { w, n, d, s ->
        TrackingUiState(w.saved.works, w.saved.continuing, w.saved.ratings, w.covers, n.family, n.picks, n.sort, d.stats, d.renaming, d.deleting, s)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS),
        // why: the first frame already shows what the handle restored, before the rows answer
        TrackingUiState(
            family = familyOf(familyName.value),
            picks = readPicks(picked.value),
            sort = sortOf(sort.value),
            stats = stats.value,
            renaming = renaming.value,
            deleting = deleting.value,
            scales = ScoreScaleTypes.zip(scaleStates.map { it.value }).toMap(),
        ),
    )

    /** The text in [list]'s search field. */
    fun query(list: CollectionList): String = picksOf(list).query

    /** Picks the media chip [family], or All (null). */
    fun pickFamily(family: FeedKind?) {
        familyName.value = family?.name
    }

    /** Narrows [list] to the works of [status], or to every status (null). */
    fun pickStatus(list: CollectionList, status: TrackStatus?) = keep(picksOf(list).copy(status = status))

    /** Narrows [list] to the works tagged [tag], or to every tag (null). */
    fun pickTag(list: CollectionList, tag: String?) = keep(picksOf(list).copy(tag = tag))

    /** Finds [text] in [list]. */
    fun search(list: CollectionList, text: String) = keep(picksOf(list).copy(query = text))

    /** Takes every filter and the search off [list]. */
    fun clearFilters(list: CollectionList) {
        pickFamily(null)
        keep(ListPicks(list))
    }

    private fun picksOf(list: CollectionList): ListPicks = typed.takeIf { it.list == list } ?: ListPicks(list)

    private fun keep(picks: ListPicks) {
        typed = picks
        picked.value = ArrayList(savedPicks(picks))
    }

    /** What to open to carry on with [work]: the entry left open, or the one after the entry finished last; null when its source names none. */
    suspend fun next(work: TrackedWork): PlayItem? = series.seriesContinue(work.source, work.seriesId).first()?.item

    fun sortBy(order: TrackSort) {
        sort.value = order.name
    }

    fun showStats(show: Boolean) {
        stats.value = show
    }

    fun renaming(open: Boolean) {
        renaming.value = open
    }

    fun deleting(open: Boolean) {
        deleting.value = open
    }

    /** Turns SFW mode off, the way out of a list it emptied. */
    fun turnSfwOff() {
        viewModelScope.launch { prefs.set(SfwModePref, false) }
    }

    /** Moves [work] to [status] from its menu. */
    fun setStatus(work: TrackedWork, status: TrackStatus) {
        viewModelScope.launch { tracking.setStatus(work.source, work.seriesId, status) }
    }

    /** Renames tag [from] to [to] on every work; the caller moves its selection once this returns. */
    suspend fun renameTag(from: String, to: String) = tracking.renameTag(from, to)

    /** Takes tag [name] off every work; the caller moves its selection once this returns. */
    suspend fun deleteTag(name: String) = tracking.deleteTag(name)

    private data class Works(val saved: SavedWorks, val covers: Covers)

    private data class Narrowing(val family: FeedKind?, val picks: ListPicks, val sort: TrackSort)

    private data class Dialogs(val stats: Boolean, val renaming: Boolean, val deleting: Boolean)

    private companion object {
        const val FAMILY = "family"
        const val PICKS = "picks"
        const val SORT = "sort"
        const val STATS = "stats"
        const val RENAMING = "renaming"
        const val DELETING = "deleting"

        // why: the list keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L

        // why: a saved state may name a value a later version dropped, which reads as nothing picked
        fun familyOf(name: String?): FeedKind? = FeedKind.entries.firstOrNull { it.name == name }

        fun sortOf(name: String): TrackSort = TrackSort.entries.firstOrNull { it.name == name } ?: TrackSort.UPDATED

        fun savedPicks(p: ListPicks): List<String> = listOf(p.list.status?.name.orEmpty(), p.list.tag.orEmpty(), p.status?.name.orEmpty(), p.tag.orEmpty(), p.query)

        fun readPicks(saved: List<String>): ListPicks {
            fun text(i: Int) = saved.getOrNull(i).orEmpty()
            fun status(i: Int) = TrackStatus.entries.firstOrNull { it.name == text(i) }
            return ListPicks(CollectionList(status(0), text(1).ifEmpty { null }), status(2), text(3).ifEmpty { null }, text(4))
        }
    }
}
