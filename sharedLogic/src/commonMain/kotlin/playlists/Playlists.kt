package io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistEntry

/** [previews]: the first [PREVIEW_COUNT] entries in playlist order. [entries]: all of them, which the content gate judges a source's name for the playlist by. */
public data class PlaylistSummary(val playlist: Playlist, val count: Int, val previews: List<PlaylistEntry>, val entries: List<PlaylistEntry> = previews)

public const val PREVIEW_COUNT: Int = 3
