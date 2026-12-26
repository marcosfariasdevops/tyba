package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sfwModeOffered
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.Telegram
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.AddedTorrents
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.Torrents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SfwToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.StartSectionPref
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * What Library's two panes keep (docs/ui.md): [picked] is the section chosen since the app started (null shows the start section), [onSection] is whether the
 * detail pane is showing on a one-pane window (false is the list), and [tag] is the tag whose list [LibrarySection.TRACKING] shows, or null for the works in progress.
 * [start] is the section Library opens on and [sfw] the quick SFW switch of its bar.
 */
@Immutable
internal data class LibraryUiState(
    val picked: LibrarySection? = null,
    val onSection: Boolean = false,
    val tag: String? = null,
    val start: LibrarySection = StartSectionPref.default,
    val sfw: SfwToggle = SfwToggle(),
)

/**
 * Library's section navigation as state over a [SavedStateHandle], so the section, the pane and the tracking list survive process death. It has the lifetime of
 * the rememberSaveable it replaces: the handle belongs to the Library back stack entry, so the state persists while the entry is on the back stack (leaving
 * and returning to the tab) and resets when the entry is popped.
 */
internal class LibraryViewModel(
    private val handle: SavedStateHandle,
    private val prefs: PrefStore,
    gate: ContentGateUseCase,
    private val books: LocalBookRepository,
    media: KeptMediaUseCase,
    engine: Torrents,
    added: AddedTorrents,
    telegram: Telegram,
) : ViewModel() {
    private val picked = handle.getMutableStateFlow<String?>(PICKED, null)

    // why: null until the user goes to a section or back to the list, so the start section says which of the two a phone opens on
    private val onSection = handle.getMutableStateFlow<Boolean?>(ON_SECTION, null)
    private val tag = handle.getMutableStateFlow<String?>(TAG, null)

    // why: prefState holds the stored values from the first frame, so Library opens on its start section with its SFW switch in one layout, with no empty bar first (#433)
    private val startState = prefs.prefState(StartSectionPref)
    private val maxRating = prefs.prefState(MaxContentRatingPref)
    private val sfwMode = prefs.prefState(SfwModePref)

    private val nav = combine(picked, onSection, tag, ::Triple)

    val uiState: StateFlow<LibraryUiState> = combine(nav, startState, gate.sfw()) { (picked, on, tag), start, sfw ->
        LibraryUiState(sectionOf(picked), on ?: opensOnSection(start), tag, start, sfw)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS),
        LibraryUiState(
            sectionOf(picked.value),
            onSection.value ?: opensOnSection(startState.value),
            tag.value,
            startState.value,
            SfwToggle(sfwModeOffered(maxRating.value), sfwMode.value),
        ),
    )

    // why: a count of what the section does not show would say that it is there
    private val torrents = combine(added.count, gate.gate()) { count, gate -> if (gate.visibility(TORRENT_SOURCE, null) == ContentVisibility.HIDE) 0 else count }

    /** What the list counts besides the saved works. */
    val counts: StateFlow<LibraryCounts> = combine(media.counts(), torrents, telegram.state, telegram.picks) { kept, torrents, state, picks -> LibraryCounts(kept, torrents.takeIf { engine.available }, picks.size.takeIf { state != TelegramState.Unavailable }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), LibraryCounts(torrents = 0.takeIf { engine.available }))

    /** Shows [section]'s page. */
    fun select(section: LibrarySection) {
        picked.value = section.name
        onSection.value = true
    }

    /** Back from a section to the list of sections, on a one-pane window. */
    fun showList() {
        onSection.value = false
    }

    /** Opens the list of [tag]. */
    fun pickTag(tag: String) {
        this.tag.value = tag
        select(LibrarySection.TRACKING)
    }

    /** Follows the tag of the open list to its new name [tag], or to every work once the tag is gone (null). */
    fun setTag(tag: String?) {
        this.tag.value = tag
        if (tag == null) picked.value = LibrarySection.WORKS.name
    }

    /** Turns SFW mode [on] or off from the bar's switch. */
    fun setSfw(on: Boolean) {
        viewModelScope.launch { prefs.set(SfwModePref, on) }
    }

    /** Imports the book file [bytes] (named [fileName]) into the local books and says how it went. */
    suspend fun importBook(bytes: ByteArray, fileName: String?): BookFileImport = importBookFile(books, bytes, fileName)

    private companion object {
        const val PICKED = "picked"
        const val ON_SECTION = "onSection"
        const val TAG = "tag"

        // why: the state keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L

        // why: the list with its tiles of media is where a phone starts, unless the user chose a section of their own to open on
        fun opensOnSection(start: LibrarySection): Boolean = start != StartSectionPref.default

        // why: a saved state from before an update may name a section that is gone, which reads as none picked
        fun sectionOf(name: String?): LibrarySection? = LibrarySection.entries.firstOrNull { it.name == name }
    }
}
