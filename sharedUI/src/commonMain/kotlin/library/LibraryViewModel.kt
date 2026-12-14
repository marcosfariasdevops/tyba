package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackStatus
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * What Library's two panes keep (docs/ui.md): [picked] is the section chosen since the app started (null shows the start section), [onSection] is whether the
 * detail pane is showing on a one-pane window (false is the list), and [trackStatus] and [trackTag] pick which tracking list the Tracking section shows.
 */
internal data class LibraryUiState(
    val picked: LibrarySection? = null,
    val onSection: Boolean = true,
    val trackStatus: TrackStatus = TrackStatus.CURRENT,
    val trackTag: String? = null,
)

// why: the same lifetime as the rememberSaveable it replaces: the handle belongs to the Library back stack entry, so the section, pane and tracking list persist while the entry is on the back stack (leaving and returning to the tab) and across process death, and reset when the entry is popped

/** Library's section navigation as state over a [SavedStateHandle], so the section, the pane and the tracking list survive process death. */
internal class LibraryViewModel(private val handle: SavedStateHandle) : ViewModel() {
    private val picked = handle.getMutableStateFlow<String?>(PICKED, null)

    // why: Library opens on its start section, with the list one Back away
    private val onSection = handle.getMutableStateFlow(ON_SECTION, true)
    private val status = handle.getMutableStateFlow(STATUS, TrackStatus.CURRENT.name)
    private val tag = handle.getMutableStateFlow<String?>(TAG, null)

    val uiState: StateFlow<LibraryUiState> = combine(picked, onSection, status, tag) { p, on, s, t ->
        LibraryUiState(p?.let(LibrarySection::valueOf), on, TrackStatus.valueOf(s), t)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), LibraryUiState(picked.value?.let(LibrarySection::valueOf), onSection.value, TrackStatus.valueOf(status.value), tag.value))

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

    private companion object {
        const val PICKED = "picked"
        const val ON_SECTION = "onSection"
        const val STATUS = "status"
        const val TAG = "tag"

        // why: the state keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
