package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.tag.TagRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.tag.TagViewModel
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost

/** A [TagViewModel] over [library], as Koin builds it at the destination, with the route's fields in its SavedStateHandle as the navigation graph puts them, so toRoute reads them back. */
internal fun testTagViewModel(library: Library, route: TagRoute): TagViewModel = TagViewModel(
    library.seriesRepository,
    tagItemStatus(library),
    tagItemActions(library),
    LayoutDensityUseCase(library.prefs),
    library.prefs,
    SavedStateHandle(mapOf("source" to route.source, "tagId" to route.tagId, "name" to route.name)),
)

private fun tagItemStatus(library: Library) = ItemStatusUseCase(library.history, library.artwork, library.queueRepository)

// why: the menu's download goes to a manager of its own; no test here downloads from an item's menu
private fun tagItemActions(library: Library) = ItemActions(library.history, library.channels, library.playlistRepository, library.queueRepository, DownloadManager(library, FakeDownloadHost(manifestsOn = true)))
