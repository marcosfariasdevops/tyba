package io.gitlab.marcosfariasdev.tyba.sharedui.medialink

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph

/** A [MediaLinkViewModel] over [graph]'s repositories for [route], as Koin builds it: the route is its Koin parameter, [handle] its entry's saved state. */
internal fun testMediaLinkViewModel(
    graph: TestGraph,
    route: MediaLinkRoute,
    handle: SavedStateHandle = SavedStateHandle(),
    feed: FeedRepository = graph.feed,
    series: SeriesRepository = graph.seriesRepository,
) = MediaLinkViewModel(
    graph.mediaLinkRepository,
    graph.history,
    series,
    feed,
    graph.channels,
    graph.playlistRepository,
    graph.artwork,
    graph.prefs,
    mediaLinkItemStatus(graph),
    mediaLinkItemActions(graph),
    LayoutDensityUseCase(graph.prefs),
    InstalledSourcesUseCase(graph.extensions, graph.prefs, graph.get()),
    ContentGateUseCase(graph.prefs, graph.gatekeeper),
    LinkTrustUseCase(graph.linkResolver, graph.gatekeeper),
    route,
    handle,
)

private fun mediaLinkItemStatus(graph: TestGraph) = ItemStatusUseCase(graph.history, graph.artwork, graph.queueRepository)

// why: the menu's download goes to a manager of its own; no test here downloads from an item's menu
private fun mediaLinkItemActions(graph: TestGraph) = ItemActions(graph.history, graph.channels, graph.playlistRepository, graph.queueRepository, DownloadManager(graph, FakeDownloadHost(manifestsOn = true)), graph.tracking)
