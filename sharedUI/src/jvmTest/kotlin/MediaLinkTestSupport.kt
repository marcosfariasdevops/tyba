package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.MediaLinkViewModel
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost

/** A [MediaLinkViewModel] over [library]'s repositories for [route], as Koin builds it, with the saved state Navigation would hand the destination. */
internal fun testMediaLinkViewModel(library: Library, route: MediaLinkRoute, handle: SavedStateHandle = mediaLinkHandle(route)) = MediaLinkViewModel(
    library.mediaLinkRepository,
    library.history,
    library.seriesRepository,
    library.feed,
    library.channels,
    library.playlistRepository,
    library.artwork,
    library.prefs,
    mediaLinkItemStatus(library),
    mediaLinkItemActions(library),
    LayoutDensityUseCase(library.prefs),
    InstalledSourcesUseCase(library.extensions, library.prefs),
    ContentGateUseCase(library.prefs, library.gatekeeper),
    LinkTrustUseCase(library.linkResolver, library.gatekeeper),
    handle,
)

/** The saved state of a media link destination: the route's properties by name, which `toRoute` reads back. */
internal fun mediaLinkHandle(route: MediaLinkRoute) = SavedStateHandle(
    buildMap<String, Any?> {
        put("id", route.id)
        route.name?.let { put("name", it) }
    },
)

private fun mediaLinkItemStatus(library: Library) = ItemStatusUseCase(library.history, library.artwork, library.queueRepository)

// why: the menu's download goes to a manager of its own; no test here downloads from an item's menu
private fun mediaLinkItemActions(library: Library) = ItemActions(library.history, library.channels, library.playlistRepository, library.queueRepository, DownloadManager(library, FakeDownloadHost(manifestsOn = true)))
