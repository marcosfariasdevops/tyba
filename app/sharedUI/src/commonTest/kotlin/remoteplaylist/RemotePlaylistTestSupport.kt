package io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph

/** A [RemotePlaylistViewModel] of [route] over [graph], as Koin builds it at the destination, with the route as its Koin parameter. */
internal fun testRemotePlaylistViewModel(graph: TestGraph, route: RemotePlaylistRoute): RemotePlaylistViewModel = RemotePlaylistViewModel(
    graph.channels,
    graph.playlistRepository,
    remoteItemStatus(graph),
    remoteItemActions(graph),
    LayoutDensityUseCase(graph.prefs),
    InstalledSourcesUseCase(graph.extensions, graph.prefs, graph.get()),
    ContentGateUseCase(graph.prefs, graph.gatekeeper),
    graph.prefs,
    graph.history,
    route,
)

private fun remoteItemStatus(graph: TestGraph) = ItemStatusUseCase(graph.history, graph.artwork, graph.queueRepository)

// why: the menu's download goes to a manager of its own; no test here downloads from an item's menu
private fun remoteItemActions(graph: TestGraph) = ItemActions(graph.history, graph.channels, graph.playlistRepository, graph.queueRepository, DownloadManager(graph, FakeDownloadHost(manifestsOn = true)), graph.tracking)
