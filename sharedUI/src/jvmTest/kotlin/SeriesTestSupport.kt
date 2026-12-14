package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitlesChangesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesViewModel
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost

/** The saved state a navigation entry holds for [route]: its arguments under the property names, which `toRoute` reads back. */
internal fun seriesHandleOf(route: SeriesRoute): SavedStateHandle = SavedStateHandle(
    buildMap {
        put("source", route.source)
        put("seriesId", route.seriesId)
        route.title?.let { put("title", it) }
        route.poster?.let { put("poster", it) }
    },
)

/** The series page's ViewModel over [library], as Koin builds it at the destination (docs/ui.md); [series] stands in for its series repository. */
internal fun testSeriesViewModel(library: Library, route: SeriesRoute, handle: SavedStateHandle = seriesHandleOf(route), series: SeriesRepository = library.seriesRepository): SeriesViewModel = SeriesViewModel(
    series,
    library.subscriptions,
    library.tracking,
    library.artwork,
    library.localBooks,
    fixtureOf(library).downloads,
    library.groups,
    library.prefs,
    seriesItemStatus(library),
    seriesItemActions(library),
    LayoutDensityUseCase(library.prefs),
    InstalledSourcesUseCase(library.extensions, library.prefs),
    TitlesChangesUseCase(library.titles),
    LinkTrustUseCase(library.linkResolver, library.gatekeeper),
    handle,
)

private fun seriesItemStatus(library: Library) = ItemStatusUseCase(library.history, library.artwork, library.queueRepository)

// why: the menu's download goes to a manager of its own; no test here downloads from an item's menu
private fun seriesItemActions(library: Library) = ItemActions(library.history, library.channels, library.playlistRepository, library.queueRepository, DownloadManager(library, FakeDownloadHost(manifestsOn = true)))
