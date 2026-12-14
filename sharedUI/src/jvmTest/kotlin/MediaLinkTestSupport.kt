package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.MediaLinkViewModel

/** A [MediaLinkViewModel] over [library]'s repositories for [route], with the saved state Navigation would hand the destination. */
internal fun testMediaLinkViewModel(library: Library, route: MediaLinkRoute, handle: SavedStateHandle = mediaLinkHandle(route)) = MediaLinkViewModel(library.mediaLinkRepository, library.history, library.seriesRepository, library.feed, handle)

/** The saved state of a media link destination: the route's properties by name, which `toRoute` reads back. */
internal fun mediaLinkHandle(route: MediaLinkRoute) = SavedStateHandle(
    buildMap<String, Any?> {
        put("id", route.id)
        route.name?.let { put("name", it) }
    },
)
