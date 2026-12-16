package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Tables
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** A kind of data each device syncs or keeps to itself (ADR 0007); each covers whole synced tables, as the table registry says. */
public enum class SyncType {
    SETTINGS,

    /** Subscriptions, groups and media links. */
    SUBSCRIPTIONS,

    /** Playlists with their folders, entries and exclusions, and bookmarks. */
    PLAYLISTS,

    /** History, part progress, watch sessions and the Updates list with its read marks. */
    HISTORY,
    QUEUE,

    /** Repos, extensions and grants. */
    EXTENSIONS,

    /** Feed items, channel cache and item categories. */
    FEED,

    /** The now-playing message and handoff; no tables. */
    HANDOFF,
}

/** The tables this type covers, from the table registry (`SyncRole.Synced.type`). */
internal val SyncType.tables: List<String> get() = Tables.byType.getValue(this)

/** Whether this device syncs this type; on by default. Turn one back on with [SyncSelection.setSyncs], which also re-pulls it in full. */
public val SyncType.onPref: Pref<Boolean> get() = boolPref("device.sync.type.${name.lowercase()}", PrefScope.DEVICE, true)

/** Stops every exchange on this device; it stays connected, so the status still shows its peers. */
public val SyncPausedPref: Pref<Boolean> = boolPref("device.sync.paused", PrefScope.DEVICE, false)

private val prefJson = Json { ignoreUnknownKeys = true }
private val timeByPeer = MapSerializer(String.serializer(), Long.serializer())

/** When each peer was last connected or answered, by its id. */
internal val LastSeenPref: Pref<Map<String, Long>> = Pref(
    "device.sync.seen",
    PrefScope.DEVICE,
    emptyMap(),
    { prefJson.encodeToString(timeByPeer, it) },
    { s -> runCatching { prefJson.decodeFromString(timeByPeer, s) }.getOrNull() },
)
