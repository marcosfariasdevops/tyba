package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.RemotePlaylistViewModel

/** A [RemotePlaylistViewModel] over [library], with the route's fields in its SavedStateHandle as the navigation graph puts them, so toRoute reads them back. */
internal fun testRemotePlaylistViewModel(library: Library, route: RemotePlaylistRoute): RemotePlaylistViewModel = RemotePlaylistViewModel(library.channels, library.playlistRepository, remotePlaylistHandle(route))

// why: a nullable field the route leaves null is left out, as the navigation graph leaves it out of the arguments
internal fun remotePlaylistHandle(route: RemotePlaylistRoute): SavedStateHandle = SavedStateHandle(
    buildMap<String, Any?> {
        put("source", route.source)
        put("playlistId", route.playlistId)
        put("title", route.title)
        put("itemCount", route.itemCount)
        route.thumbnail?.let { put("thumbnail", it) }
        route.creatorId?.let { put("creatorId", it) }
        route.creatorName?.let { put("creatorName", it) }
        route.creatorAvatar?.let { put("creatorAvatar", it) }
    },
)
