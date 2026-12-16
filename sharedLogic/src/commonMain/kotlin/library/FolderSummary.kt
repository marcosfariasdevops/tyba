package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

/** A folder and the playlists tagged with it (docs/library.md). */
public data class FolderSummary(val folder: PlaylistFolder, val playlistIds: Set<Long>)
