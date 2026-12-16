package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.secureRandom
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha256Of

private const val FLOOR: Long = 1L shl 32
private val random = secureRandom()

/**
 * A fresh id for a row with a numeric key, unique across the devices of a sync group (ADR 0007).
 * Never below 2^32, so it cannot meet the fixed ids of built-in rows or the small ids from before device sync.
 */
public fun newRowId(): Long = (random.nextLong() and Long.MAX_VALUE) or FLOOR

/** The same id on every device for the same [key], so rows that mean the same thing merge instead of doubling. */
public fun stableRowId(key: String): Long {
    val h = sha256Of(key.encodeToByteArray())
    val v = h.take(8).fold(0L) { acc, b -> (acc shl 8) or (b.toLong() and 0xff) }
    return (v and Long.MAX_VALUE) or FLOOR
}

/** Built-in playlists keep ids 1..3 on every device. */
public fun builtinPlaylistId(b: BuiltinPlaylist): Long = b.ordinal + 1L

public fun remotePlaylistId(source: String, remoteId: String): Long = stableRowId("playlist\n$source\n$remoteId")

public fun categoryGroupId(category: String): Long = stableRowId("category\n$category")
