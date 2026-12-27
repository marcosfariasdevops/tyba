package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleLanguagesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitlesChangesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.fixtureOf
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph

/** The series page's ViewModel of [route] over [graph], as Koin builds it at the destination (docs/ui.md): the route is its Koin parameter, [handle] its entry's saved state; [series], [history] and [works] stand in for its repositories. */
internal fun testSeriesViewModel(
    graph: TestGraph,
    route: SeriesRoute,
    handle: SavedStateHandle = SavedStateHandle(),
    series: SeriesRepository = graph.seriesRepository,
    history: HistoryRepository = graph.history,
    works: WorkRepository = graph.get(),
): SeriesViewModel = SeriesViewModel(
    series,
    graph.subscriptions,
    graph.tracking,
    graph.artwork,
    graph.localBooks,
    fixtureOf(graph).downloads,
    graph.groups,
    graph.prefs,
    seriesItemStatus(graph),
    seriesItemActions(graph, history),
    LayoutDensityUseCase(graph.prefs),
    InstalledSourcesUseCase(graph.extensions, graph.prefs, graph.get()),
    TitlesChangesUseCase(graph.titles),
    LinkTrustUseCase(graph.linkResolver, graph.gatekeeper),
    TitleLanguagesUseCase(graph.sourceCalls),
    graph.inbox,
    history,
    graph.channels,
    graph.get(),
    graph.get(),
    works,
    graph.get(),
    graph.browse,
    graph.scope,
    route,
    handle,
)

private fun seriesItemStatus(graph: TestGraph) = ItemStatusUseCase(graph.history, graph.artwork, graph.queueRepository)

// why: the menu's download goes to a manager of its own; no test here downloads from an item's menu
private fun seriesItemActions(graph: TestGraph, history: HistoryRepository) = ItemActions(history, graph.channels, graph.playlistRepository, graph.queueRepository, DownloadManager(graph, FakeDownloadHost(manifestsOn = true)))
