package io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem

public const val SYNC_EVERY_MILLIS: Long = 6 * 60 * 60 * 1000L
public const val SYNC_ON_OPEN_MILLIS: Long = 5 * 60 * 1000L

internal fun PlayItem.toEntry(playlistId: Long, position: Int, addedAtMillis: Long): PlaylistEntry = PlaylistEntry(playlistId, source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds, position, addedAtMillis, entry, thumbnails, kind = kind)
