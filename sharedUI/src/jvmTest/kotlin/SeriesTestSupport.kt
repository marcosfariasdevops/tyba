package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitlesChangesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesViewModel
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph

/** The saved state a navigation entry holds for [route]: its arguments under the property names, which `toRoute` reads back. */
internal fun seriesHandleOf(route: SeriesRoute): SavedStateHandle = SavedStateHandle(
    buildMap {
        put("source", route.source)
        put("seriesId", route.seriesId)
        route.title?.let { put("title", it) }
        route.poster?.let { put("poster", it) }
    },
)

/** The series page's ViewModel over [graph], as Koin builds it at the destination (docs/ui.md); [series] stands in for its series repository. */
internal fun testSeriesViewModel(graph: TestGraph, route: SeriesRoute, handle: SavedStateHandle = seriesHandleOf(route), series: SeriesRepository = graph.seriesRepository): SeriesViewModel = SeriesViewModel(
    series,
    graph.subscriptions,
    graph.tracking,
    graph.artwork,
    graph.localBooks,
    fixtureOf(graph).downloads,
    graph.groups,
    graph.prefs,
    seriesItemStatus(graph),
    seriesItemActions(graph),
    LayoutDensityUseCase(graph.prefs),
    InstalledSourcesUseCase(graph.extensions, graph.prefs),
    TitlesChangesUseCase(graph.titles),
    LinkTrustUseCase(graph.linkResolver, graph.gatekeeper),
    handle,
)

private fun seriesItemStatus(graph: TestGraph) = ItemStatusUseCase(graph.history, graph.artwork, graph.queueRepository)

// why: the menu's download goes to a manager of its own; no test here downloads from an item's menu
private fun seriesItemActions(graph: TestGraph) = ItemActions(graph.history, graph.channels, graph.playlistRepository, graph.queueRepository, DownloadManager(graph, FakeDownloadHost(manifestsOn = true)))
