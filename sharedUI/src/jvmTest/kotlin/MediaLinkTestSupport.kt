package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.MediaLinkViewModel
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph

/** A [MediaLinkViewModel] over [graph]'s repositories for [route], as Koin builds it, with the saved state Navigation would hand the destination. */
internal fun testMediaLinkViewModel(graph: TestGraph, route: MediaLinkRoute, handle: SavedStateHandle = mediaLinkHandle(route)) = MediaLinkViewModel(
    graph.mediaLinkRepository,
    graph.history,
    graph.seriesRepository,
    graph.feed,
    graph.channels,
    graph.playlistRepository,
    graph.artwork,
    graph.prefs,
    mediaLinkItemStatus(graph),
    mediaLinkItemActions(graph),
    LayoutDensityUseCase(graph.prefs),
    InstalledSourcesUseCase(graph.extensions, graph.prefs),
    ContentGateUseCase(graph.prefs, graph.gatekeeper),
    LinkTrustUseCase(graph.linkResolver, graph.gatekeeper),
    handle,
)

/** The saved state of a media link destination: the route's properties by name, which `toRoute` reads back. */
internal fun mediaLinkHandle(route: MediaLinkRoute) = SavedStateHandle(
    buildMap<String, Any?> {
        put("id", route.id)
        route.name?.let { put("name", it) }
    },
)

private fun mediaLinkItemStatus(graph: TestGraph) = ItemStatusUseCase(graph.history, graph.artwork, graph.queueRepository)

// why: the menu's download goes to a manager of its own; no test here downloads from an item's menu
private fun mediaLinkItemActions(graph: TestGraph) = ItemActions(graph.history, graph.channels, graph.playlistRepository, graph.queueRepository, DownloadManager(graph, FakeDownloadHost(manifestsOn = true)))
