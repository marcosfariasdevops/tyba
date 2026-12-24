package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sfwModeOffered
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.Torrents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SfwToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.StartSectionPref
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * What Library's two panes keep (docs/ui.md): [picked] is the section chosen since the app started (null shows the start section), [onSection] is whether the
 * detail pane is showing on a one-pane window (false is the list), and [trackStatus] and [trackTag] pick which list of the collection [LibrarySection.TRACKING] shows.
 * [start] is the section Library opens on and [sfw] the quick SFW switch of its bar.
 */
@Immutable
internal data class LibraryUiState(
    val picked: LibrarySection? = null,
    val onSection: Boolean = true,
    val trackStatus: TrackStatus = TrackStatus.CURRENT,
    val trackTag: String? = null,
    val start: LibrarySection = StartSectionPref.default,
    val sfw: SfwToggle = SfwToggle(),
)

/**
 * Library's section navigation as state over a [SavedStateHandle], so the section, the pane and the tracking list survive process death. It has the lifetime of
 * the rememberSaveable it replaces: the handle belongs to the Library back stack entry, so the state persists while the entry is on the back stack (leaving
 * and returning to the tab) and resets when the entry is popped.
 */
internal class LibraryViewModel(private val handle: SavedStateHandle, private val prefs: PrefStore, gate: ContentGateUseCase, private val books: LocalBookRepository, torrents: Torrents) : ViewModel() {
    private val picked = handle.getMutableStateFlow<String?>(PICKED, null)

    // why: Library opens on its start section, with the list one Back away
    private val onSection = handle.getMutableStateFlow(ON_SECTION, true)
    private val status = handle.getMutableStateFlow(STATUS, TrackStatus.CURRENT.name)
    private val tag = handle.getMutableStateFlow<String?>(TAG, null)

    // why: prefState holds the stored values from the first frame, so Library opens on its start section with its SFW switch in one layout, with no empty bar first (#433)
    private val startState = prefs.prefState(StartSectionPref)
    private val maxRating = prefs.prefState(MaxContentRatingPref)
    private val sfwMode = prefs.prefState(SfwModePref)

    private val nav = combine(picked, onSection, status, tag) { p, on, s, t -> Nav(sectionOf(p), on, TrackStatus.valueOf(s), t) }

    val uiState: StateFlow<LibraryUiState> = combine(nav, startState, gate.sfw()) { n, start, sfw ->
        LibraryUiState(n.picked, n.onSection, n.trackStatus, n.trackTag, start, sfw)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS),
        LibraryUiState(
            sectionOf(picked.value),
            onSection.value,
            TrackStatus.valueOf(status.value),
            tag.value,
            startState.value,
            SfwToggle(sfwModeOffered(maxRating.value), sfwMode.value),
        ),
    )

    /** The sections beside the collection; Torrents only where this build can open one. */
    val sections: List<LibrarySection> = LibrarySection.entries.filter { it != LibrarySection.WORKS && it != LibrarySection.TRACKING && (it != LibrarySection.TORRENTS || torrents.available) }

    /** Shows [section]'s page. */
    fun select(section: LibrarySection) {
        picked.value = section.name
        onSection.value = true
    }

    /** Back from a section to the list of sections, on a one-pane window. */
    fun showList() {
        onSection.value = false
    }

    /** Opens the tracking list of [status], with no tag. */
    fun pickStatus(status: TrackStatus) {
        this.status.value = status.name
        tag.value = null
        select(LibrarySection.TRACKING)
    }

    /** Opens the tracking list of [tag]. */
    fun pickTag(tag: String) {
        this.tag.value = tag
        select(LibrarySection.TRACKING)
    }

    /** Sets or clears the tag filter of the tracking list already open. */
    fun setTag(tag: String?) {
        this.tag.value = tag
    }

    /** Turns SFW mode [on] or off from the bar's switch. */
    fun setSfw(on: Boolean) {
        viewModelScope.launch { prefs.set(SfwModePref, on) }
    }

    /** Imports the book file [bytes] (named [fileName]) into the local books and says how it went. */
    suspend fun importBook(bytes: ByteArray, fileName: String?): BookFileImport = importBookFile(books, bytes, fileName)

    private class Nav(val picked: LibrarySection?, val onSection: Boolean, val trackStatus: TrackStatus, val trackTag: String?)

    private companion object {
        const val PICKED = "picked"
        const val ON_SECTION = "onSection"
        const val STATUS = "status"
        const val TAG = "tag"

        // why: the state keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L

        // why: a saved state from before an update may name a section that is gone, which reads as none picked
        fun sectionOf(name: String?): LibrarySection? = LibrarySection.entries.firstOrNull { it.name == name }
    }
}
