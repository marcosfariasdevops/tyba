package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScaleTypes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.scoreScalePref
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** How a status list or a tag orders its works. */
internal enum class TrackSort { UPDATED, TITLE, SCORE, ADDED }

/**
 * The custom covers by source and work id. A ByteArray compares by reference, so a plain map would make every re-query look like a change in the state;
 * this compares the bytes.
 */
internal class Covers(private val bytes: Map<Pair<String, String>, ByteArray>) {
    operator fun get(key: Pair<String, String>): ByteArray? = bytes[key]

    override fun equals(other: Any?): Boolean = other is Covers && bytes.keys == other.bytes.keys && bytes.all { (k, v) -> v.contentEquals(other.bytes.getValue(k)) }

    override fun hashCode(): Int = bytes.entries.fold(0) { h, (k, v) -> h + 31 * k.hashCode() + v.contentHashCode() }
}

/**
 * What the Tracking section and its status list draw (docs/ui.md). [rows] is null until the first query answers, so the first frame is empty and not "nothing tracked";
 * [covers] holds the custom covers by source and work id; [scales] is the score scale of each type that has one. [typeName] is the type chip picked; [tagStatusName] is the status chip picked while the tag [tagStatusTag] is open.
 */
@Immutable
internal data class TrackingUiState(
    val rows: List<TrackedWork>? = null,
    val covers: Covers = Covers(emptyMap()),
    val typeName: String? = null,
    val tagStatusTag: String? = null,
    val tagStatusName: String? = null,
    val sort: TrackSort = TrackSort.UPDATED,
    val stats: Boolean = false,
    val renaming: Boolean = false,
    val deleting: Boolean = false,
    val scales: Map<ContentType, ScoreScale> = ScoreScaleTypes.associateWith { scoreScalePref(it).default },
)

/**
 * The Tracking section's state over [tracking] and [artwork] (docs/ui.md): every tracked work, the custom covers, the chips, the sort, the Statistics page and the
 * rename and delete dialogs of a tag. All of it but the rows lives in [handle], so it survives process death. Which status or tag is open stays with Library's selection.
 */
internal class TrackingViewModel(private val tracking: TrackingRepository, artwork: ArtworkRepository, handle: SavedStateHandle, prefs: PrefStore) : ViewModel() {
    private val typeName = handle.getMutableStateFlow<String?>(TYPE, null)
    private val tagStatusTag = handle.getMutableStateFlow<String?>(TAG_STATUS_TAG, null)
    private val tagStatusName = handle.getMutableStateFlow<String?>(TAG_STATUS, null)
    private val sort = handle.getMutableStateFlow(SORT, TrackSort.UPDATED.name)
    private val stats = handle.getMutableStateFlow(STATS, false)
    private val renaming = handle.getMutableStateFlow(RENAMING, false)
    private val deleting = handle.getMutableStateFlow(DELETING, false)

    private val picks = combine(typeName, tagStatusTag, tagStatusName, sort) { type, tag, status, order -> Picks(type, tag, status, TrackSort.valueOf(order)) }

    private val dialogs = combine(stats, renaming, deleting) { s, r, d -> Dialogs(s, r, d) }

    // why: prefState holds the stored scales from the first frame, so a score is drawn on its own scale at once and not on the default first
    private val scaleStates = ScoreScaleTypes.map { prefs.prefState(scoreScalePref(it)) }

    private val scales = combine(scaleStates) { ScoreScaleTypes.zip(it.toList()).toMap() }

    val uiState: StateFlow<TrackingUiState> = combine(tracking.works(), artwork.customCovers(), picks, dialogs, scales) { rows, covers, p, d, s ->
        TrackingUiState(rows, Covers(covers), p.type, p.tagStatusTag, p.tagStatus, p.sort, d.stats, d.renaming, d.deleting, s)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS),
        // why: the first frame already shows what the handle restored, before the rows answer
        TrackingUiState(
            typeName = typeName.value,
            tagStatusTag = tagStatusTag.value,
            tagStatusName = tagStatusName.value,
            sort = TrackSort.valueOf(sort.value),
            stats = stats.value,
            renaming = renaming.value,
            deleting = deleting.value,
            scales = ScoreScaleTypes.zip(scaleStates.map { it.value }).toMap(),
        ),
    )

    /** Picks the type chip [name], or All (null). */
    fun pickType(name: String?) {
        typeName.value = name
    }

    /** Picks the status chip of tag [tag], or All (null status). */
    fun pickTagStatus(tag: String, status: TrackStatus?) {
        tagStatusTag.value = tag
        tagStatusName.value = status?.name
    }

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

    /** Moves [work] to [status] from its menu. */
    fun setStatus(work: TrackedWork, status: TrackStatus) {
        viewModelScope.launch { tracking.setStatus(work.source, work.seriesId, status) }
    }

    /** Renames tag [from] to [to] on every work; the caller moves its selection once this returns. */
    suspend fun renameTag(from: String, to: String) = tracking.renameTag(from, to)

    /** Takes tag [name] off every work; the caller moves its selection once this returns. */
    suspend fun deleteTag(name: String) = tracking.deleteTag(name)

    private data class Picks(val type: String?, val tagStatusTag: String?, val tagStatus: String?, val sort: TrackSort)

    private data class Dialogs(val stats: Boolean, val renaming: Boolean, val deleting: Boolean)

    private companion object {
        const val TYPE = "type"
        const val TAG_STATUS_TAG = "tagStatusTag"
        const val TAG_STATUS = "tagStatus"
        const val SORT = "sort"
        const val STATS = "stats"
        const val RENAMING = "renaming"
        const val DELETING = "deleting"

        // why: the list keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
