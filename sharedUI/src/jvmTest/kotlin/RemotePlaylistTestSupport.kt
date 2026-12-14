package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.RemotePlaylistViewModel
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost

/** A [RemotePlaylistViewModel] over [library], as Koin builds it at the destination, with the route's fields in its SavedStateHandle as the navigation graph puts them, so toRoute reads them back. */
internal fun testRemotePlaylistViewModel(library: Library, route: RemotePlaylistRoute): RemotePlaylistViewModel = RemotePlaylistViewModel(
    library.channels,
    library.playlistRepository,
    remoteItemStatus(library),
    remoteItemActions(library),
    LayoutDensityUseCase(library.prefs),
    InstalledSourcesUseCase(library.extensions, library.prefs),
    library.prefs,
    remotePlaylistHandle(route),
)

// why: a nullable field the route leaves null is left out, as the navigation graph leaves it out of the arguments
internal fun remotePlaylistHandle(route: RemotePlaylistRoute): SavedStateHandle = SavedStateHandle(
    buildMap<String, Any?> {
        put("source", route.source)
        put("playlistId", route.playlistId)
        put("title", route.title)
        put("itemCount", route.itemCount)
        route.thumbnail?.let { put("thumbnail", it) }
        route.creatorId?.let { put("creatorId", it) }
        route.creatorName?.let { put("creatorName", it) }
        route.creatorAvatar?.let { put("creatorAvatar", it) }
    },
)

private fun remoteItemStatus(library: Library) = ItemStatusUseCase(library.history, library.artwork, library.queueRepository)

// why: the menu's download goes to a manager of its own; no test here downloads from an item's menu
private fun remoteItemActions(library: Library) = ItemActions(library.history, library.channels, library.playlistRepository, library.queueRepository, DownloadManager(library, FakeDownloadHost(manifestsOn = true)))
