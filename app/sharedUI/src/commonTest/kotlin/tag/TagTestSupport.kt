package io.gitlab.marcosfariasdev.tyba.sharedui.tag

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TagRoute
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph

/** A [TagViewModel] of [route] over [graph], as Koin builds it at the destination, with the route as its Koin parameter. */
internal fun testTagViewModel(graph: TestGraph, route: TagRoute): TagViewModel = TagViewModel(
    graph.seriesRepository,
    tagItemStatus(graph),
    tagItemActions(graph),
    LayoutDensityUseCase(graph.prefs),
    graph.prefs,
    route,
)

private fun tagItemStatus(graph: TestGraph) = ItemStatusUseCase(graph.history, graph.artwork, graph.queueRepository)

// why: the menu's download goes to a manager of its own; no test here downloads from an item's menu
private fun tagItemActions(graph: TestGraph) = ItemActions(graph.history, graph.channels, graph.playlistRepository, graph.queueRepository, DownloadManager(graph, FakeDownloadHost(manifestsOn = true)), graph.tracking)
