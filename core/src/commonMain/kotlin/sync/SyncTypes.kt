package io.gitlab.marcosfariasdev.tyba.core.sync

import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.Pref
import io.gitlab.marcosfariasdev.tyba.core.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.core.library.Tables
import io.gitlab.marcosfariasdev.tyba.core.library.boolPref
import io.gitlab.marcosfariasdev.tyba.core.library.prefValue
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** A kind of data each device syncs or keeps to itself (ADR 0031); each covers whole synced tables. */
public enum class SyncType(internal val tables: List<String>) {
    SETTINGS(listOf("settings")),
    /** Subscriptions, groups and linked creators. */
    SUBSCRIPTIONS(listOf("subscriptions", "user_groups", "group_members", "group_bans", "linked_creators", "linked_members")),
    /** Playlists with their folders, entries and exclusions, and bookmarks. */
    PLAYLISTS(listOf("playlists", "playlist_folders", "playlist_folder_members", "playlist_items", "smart_exclusions", "bookmarks")),
    /** History, part progress and watch sessions. */
    HISTORY(listOf("history", "part_progress", "watch_sessions")),
    QUEUE(listOf("queue")),
    /** Repos, extensions and grants. */
    EXTENSIONS(listOf("repos", "extensions", "grants")),
    /** Feed items, channel cache and item categories. */
    FEED(listOf("feed_items", "channel_cache", "item_categories")),
    /** The now-playing message and handoff; no tables. */
    HANDOFF(emptyList()),
}

/** Whether this device syncs this type; on by default. Turn one back on with [SyncService.setSyncs], which also re-pulls it in full. */
public val SyncType.onPref: Pref<Boolean> get() = boolPref("device.sync.type.${name.lowercase()}", PrefScope.DEVICE, true)

/** Stops every exchange on this device; it stays connected, so the status still shows its peers. */
public val SyncPausedPref: Pref<Boolean> = boolPref("device.sync.paused", PrefScope.DEVICE, false)

/** The group itself; every member syncs it unless paused. */
internal const val GROUP_TABLE = "sync_devices"

private val prefJson = Json { ignoreUnknownKeys = true }
private val typesByPeer = MapSerializer(String.serializer(), SetSerializer(String.serializer()))
private val timeByPeer = MapSerializer(String.serializer(), Long.serializer())

/** The types to pull in full from each peer, by its id: turned back on here, and not yet received from it since. */
internal val RefetchPref: Pref<Map<String, Set<SyncType>>> = Pref(
    "device.sync.refetch", PrefScope.DEVICE, emptyMap(),
    { m -> prefJson.encodeToString(typesByPeer, m.mapValues { (_, types) -> types.map { it.name }.toSet() }) },
    { s -> runCatching { prefJson.decodeFromString(typesByPeer, s) }.getOrNull()?.mapValues { (_, names) -> names.mapNotNull { n -> SyncType.entries.firstOrNull { it.name == n } }.toSet() } },
)

/** When each peer was last connected or answered, by its id. */
internal val LastSeenPref: Pref<Map<String, Long>> = Pref(
    "device.sync.seen", PrefScope.DEVICE, emptyMap(),
    { prefJson.encodeToString(timeByPeer, it) },
    { s -> runCatching { prefJson.decodeFromString(timeByPeer, s) }.getOrNull() },
)

/**
 * What one session exchanges: the tables this device sends and takes, whether now-playing travels both ways,
 * and the tables to pull in full ([refetchTypes] is what they come from).
 */
internal data class Selection(
    val tables: Set<String>,
    val handoff: Boolean,
    val refetch: Set<String> = emptySet(),
    val refetchTypes: Set<SyncType> = emptySet(),
) {
    companion object {
        val ALL = Selection(Tables.synced.map { it.name }.toSet(), handoff = true)
        val PAUSED = Selection(emptySet(), handoff = false)
    }
}

/** This device's switches for a session with [peer]. */
internal suspend fun Library.selection(peer: String): Selection {
    if (prefValue(SyncPausedPref)) return Selection.PAUSED
    val on = SyncType.entries.filter { prefValue(it.onPref) }.toSet()
    val refetch = prefValue(RefetchPref)[peer].orEmpty() intersect on
    return Selection(on.flatMap { it.tables }.toSet() + GROUP_TABLE, SyncType.HANDOFF in on, refetch.flatMap { it.tables }.toSet(), refetch)
}
