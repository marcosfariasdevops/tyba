package io.gitlab.marcosfariasdev.tyba.core.sync

import io.gitlab.marcosfariasdev.tyba.core.library.Pref
import io.gitlab.marcosfariasdev.tyba.core.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.core.library.boolPref
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** A kind of data each device syncs or keeps to itself (ADR 0031); each covers whole synced tables. */
public enum class SyncType(internal val tables: List<String>) {
    SETTINGS(listOf("settings")),
    /** Subscriptions, groups and linked creators. */
    SUBSCRIPTIONS(listOf("subscriptions", "user_groups", "group_members", "group_bans", "linked_creators", "linked_members")),
    /** Playlists with their folders, entries and exclusions, and bookmarks. */
    PLAYLISTS(listOf("playlists", "playlist_folders", "playlist_folder_members", "playlist_items", "smart_exclusions", "bookmarks")),
    /** History, part progress, watch sessions and the Updates list with its read marks. */
    HISTORY(listOf("history", "part_progress", "watch_sessions", "updates")),
    QUEUE(listOf("queue")),
    /** Repos, extensions and grants. */
    EXTENSIONS(listOf("repos", "extensions", "grants")),
    /** Feed items, channel cache and item categories. */
    FEED(listOf("feed_items", "channel_cache", "item_categories")),
    /** The now-playing message and handoff; no tables. */
    HANDOFF(emptyList()),
}

/** Whether this device syncs this type; on by default. Turn one back on with [SyncSelection.setSyncs], which also re-pulls it in full. */
public val SyncType.onPref: Pref<Boolean> get() = boolPref("device.sync.type.${name.lowercase()}", PrefScope.DEVICE, true)

/** Stops every exchange on this device; it stays connected, so the status still shows its peers. */
public val SyncPausedPref: Pref<Boolean> = boolPref("device.sync.paused", PrefScope.DEVICE, false)

/** The group itself; every member syncs it unless paused. */
internal const val GROUP_TABLE = "sync_devices"

private val prefJson = Json { ignoreUnknownKeys = true }
private val timeByPeer = MapSerializer(String.serializer(), Long.serializer())

/** When each peer was last connected or answered, by its id. */
internal val LastSeenPref: Pref<Map<String, Long>> = Pref(
    "device.sync.seen", PrefScope.DEVICE, emptyMap(),
    { prefJson.encodeToString(timeByPeer, it) },
    { s -> runCatching { prefJson.decodeFromString(timeByPeer, s) }.getOrNull() },
)
