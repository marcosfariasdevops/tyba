package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesViewModel

/** The saved state a navigation entry holds for [route]: its arguments under the property names, which `toRoute` reads back. */
internal fun seriesHandleOf(route: SeriesRoute): SavedStateHandle = SavedStateHandle(
    buildMap {
        put("source", route.source)
        put("seriesId", route.seriesId)
        route.title?.let { put("title", it) }
        route.poster?.let { put("poster", it) }
    },
)

/** The series page's ViewModel over [library], as Koin builds it at the destination (docs/ui.md). */
internal fun testSeriesViewModel(library: Library, route: SeriesRoute, handle: SavedStateHandle = seriesHandleOf(route)): SeriesViewModel = SeriesViewModel(library.seriesRepository, library.subscriptions, library.tracking, library.artwork, library.localBooks, handle)
