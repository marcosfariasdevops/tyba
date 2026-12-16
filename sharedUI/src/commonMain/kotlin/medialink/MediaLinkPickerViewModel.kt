package io.gitlab.marcosfariasdev.tyba.sharedui.medialink

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchKeysUseCase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * The state of the media link pickers, [AddToMediaLinkScreen] and [AddMemberScreen] (ADR 0006): the media links, the subscriptions and the
 * searchable sources, the search of the sources a new member is picked from, and what storing a pick does.
 */
internal class MediaLinkPickerViewModel(
    links: MediaLinkRepository,
    subscriptions: SubscriptionRepository,
    browse: BrowseRepository,
    sources: InstalledSourcesUseCase,
    keys: SearchKeysUseCase,
) : ViewModel() {
    val uiState: StateFlow<LinkPickerState> = combine(links.mediaLinks(), subscriptions.all(), sources.sources(), keys.keys(), ::LinkPickerState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), LinkPickerState())

    /** The search of the sources, which lives as long as the picker. */
    val search: SearchSession = browse.searchSession(viewModelScope)

    val events: LinkPickerEvents = links.pickerEvents()

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
