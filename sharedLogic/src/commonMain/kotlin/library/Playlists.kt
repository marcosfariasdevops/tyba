package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

/** [previews]: the first [PREVIEW_COUNT] entries in playlist order. */
public data class PlaylistSummary(val playlist: Playlist, val count: Int, val previews: List<PlaylistEntry>)

public const val PREVIEW_COUNT: Int = 3
