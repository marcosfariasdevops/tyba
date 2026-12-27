package io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistEntry

/** [previews]: the first [PREVIEW_COUNT] entries in playlist order. */
public data class PlaylistSummary(val playlist: Playlist, val count: Int, val previews: List<PlaylistEntry>)

public const val PREVIEW_COUNT: Int = 3
