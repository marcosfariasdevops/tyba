package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.RemotePlaylistViewModel
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph

/** A [RemotePlaylistViewModel] over [graph], as Koin builds it at the destination, with the route's fields in its SavedStateHandle as the navigation graph puts them, so toRoute reads them back. */
internal fun testRemotePlaylistViewModel(graph: TestGraph, route: RemotePlaylistRoute): RemotePlaylistViewModel = RemotePlaylistViewModel(
    graph.channels,
    graph.playlistRepository,
    remoteItemStatus(graph),
    remoteItemActions(graph),
    LayoutDensityUseCase(graph.prefs),
    InstalledSourcesUseCase(graph.extensions, graph.prefs),
    graph.prefs,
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

private fun remoteItemStatus(graph: TestGraph) = ItemStatusUseCase(graph.history, graph.artwork, graph.queueRepository)

// why: the menu's download goes to a manager of its own; no test here downloads from an item's menu
private fun remoteItemActions(graph: TestGraph) = ItemActions(graph.history, graph.channels, graph.playlistRepository, graph.queueRepository, DownloadManager(graph, FakeDownloadHost(manifestsOn = true)))
