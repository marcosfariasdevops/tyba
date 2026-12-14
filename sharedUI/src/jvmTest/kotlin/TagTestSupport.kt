package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.tag.TagRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.tag.TagViewModel
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph

/** A [TagViewModel] over [graph], as Koin builds it at the destination, with the route's fields in its SavedStateHandle as the navigation graph puts them, so toRoute reads them back. */
internal fun testTagViewModel(graph: TestGraph, route: TagRoute): TagViewModel = TagViewModel(
    graph.seriesRepository,
    tagItemStatus(graph),
    tagItemActions(graph),
    LayoutDensityUseCase(graph.prefs),
    graph.prefs,
    SavedStateHandle(mapOf("source" to route.source, "tagId" to route.tagId, "name" to route.name)),
)

private fun tagItemStatus(graph: TestGraph) = ItemStatusUseCase(graph.history, graph.artwork, graph.queueRepository)

// why: the menu's download goes to a manager of its own; no test here downloads from an item's menu
private fun tagItemActions(graph: TestGraph) = ItemActions(graph.history, graph.channels, graph.playlistRepository, graph.queueRepository, DownloadManager(graph, FakeDownloadHost(manifestsOn = true)))
