package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncedTable

/** What a backup does with a table. */
internal sealed interface BackupRole {
    /** [mapped] columns travel; [excluded] maps every other column to why it does not. Together they are every column of the table. */
    class Mapped(val mapped: Set<String>, val excluded: Map<String, String> = emptyMap()) : BackupRole

    class Left(val reason: String) : BackupRole
}

/** What device sync (ADR 0007) does with a table. */
internal sealed interface SyncRole {
    /**
     * [type] is the Sync selection type the table belongs to (ADR 0007); null is explicit: the table travels whatever is selected (the group).
     * [keep] is an SQL condition over the row alias `R`; rows outside it stay on the device.
     * [seedTime] is SQL over `R` giving the row's own time in ms, the timestamp it is seeded with when it predates the log; null seeds at 1,
     * so any real edit wins.
     */
    class Synced(val type: SyncType?, val keep: String? = null, val seedTime: String? = null) : SyncRole

    class Local(val reason: String) : SyncRole
}

/** How a row with a numeric `id` gets one that is unique across devices (ADR 0007). */
internal sealed interface IdPolicy {
    /** The key is not a numeric id, or the table never leaves the device. */
    data object None : IdPolicy

    /** [newRowId]. */
    data object Random : IdPolicy

    /** An id that is the same on every device for a row that means the same thing, from [columns] of the row; null falls back to [newRowId]. */
    class Derived(val columns: List<String>, val derive: (List<String?>) -> Long?) : IdPolicy
}

/** [column] of the child holds the numeric id of [table], so renumbering moves it along. */
internal class Ref(val table: String, val column: String)

/** One Room table and what leaves this device of it, by backup and by sync. */
internal class Table(
    val name: String,
    val backup: BackupRole,
    val sync: SyncRole,
    val ids: IdPolicy = IdPolicy.None,
    val refs: List<Ref> = emptyList(),
)

/** [column] of child table [table]. */
internal class ChildColumn(val table: String, val column: String)

/** A table whose numeric ids are renumbered, the child columns that move along, and the derived id of a row (null: random). */
internal class Renumbered(val table: String, val children: List<ChildColumn>, val columns: List<String>, val derive: (List<String?>) -> Long?)

/** Built-in playlists take ids 1..3 and synced playlists an id from their source and remote id, so two devices merge them; null for any other playlist. */
internal fun derivedPlaylistId(builtin: BuiltinPlaylist?, remoteSource: String?, remoteId: String?): Long? = builtin?.let(::builtinPlaylistId) ?: remoteSource?.let { s -> remoteId?.let { remotePlaylistId(s, it) } }

private const val NEW_IDS = "the restore inserts new ids"
private const val REFRESH = "refresh state; the next refresh rebuilds it"

/**
 * Every Room table, each with its backup role, sync role and id policy. Synced tables come in apply order: parents before children.
 * `TableRegistryTest` holds this against the newest Room schema.
 */
internal object Tables {
    val all: List<Table> = listOf(
        // why: before sync_devices, so a batch applies a removal before any device row
        Table("sync_removed", BackupRole.Left("the sync group; pairing rebuilds it"), SyncRole.Synced(null)),
        Table("sync_devices", BackupRole.Left("the sync group; pairing rebuilds it"), SyncRole.Synced(null)),
        // why: device-only keys stay on the device, in a backup and in sync
        Table("settings", BackupRole.Mapped(setOf("key", "value")), SyncRole.Synced(SyncType.SETTINGS, "R.\"key\" NOT LIKE 'device.%'")),
        Table(
            "repos",
            BackupRole.Mapped(setOf("url", "publicKey"), mapOf("addedAtMillis" to "set to the backup's createdAtMillis on restore; local repos are not exported")),
            SyncRole.Synced(SyncType.EXTENSIONS, "R.url != 'local:'"),
        ),
        Table(
            "extensions",
            BackupRole.Mapped(
                setOf("id", "repoUrl", "name", "version"),
                mapOf(
                    "manifest" to "fetched again from the repo on restore (ADR 0008); its domains travel as the approved ones",
                    "code" to "reinstalled from the trusted repo and verified",
                    "signature" to "comes with the reinstall",
                    "installedAtMillis" to "the time of the reinstall",
                ),
            ),
            SyncRole.Synced(SyncType.EXTENSIONS, "R.repoUrl != 'local:'"),
        ),
        Table("grants", BackupRole.Mapped(setOf("extensionId", "domain")), SyncRole.Synced(SyncType.EXTENSIONS)),
        Table(
            "subscriptions",
            BackupRole.Mapped(
                setOf("source", "creatorId", "name", "url", "avatar", "addedAtMillis", "alwaysArchiveSinceMillis", "category", "notify", "kind", "uploadGapMillis", "family", "description", "tags", "showInInbox", "showInUpcoming"),
                mapOf("ongoing" to "$REFRESH; a restore keeps the local value (docs/backup.md)", "lastRefreshMillis" to "$REFRESH; a restore keeps the local value (docs/backup.md)", "lastError" to "$REFRESH; a restore keeps the local value (docs/backup.md)"),
            ),
            SyncRole.Synced(SyncType.SUBSCRIPTIONS),
        ),
        Table(
            "follow_states",
            BackupRole.Mapped(setOf("source", "creatorId", "generation", "baselineComplete", "baselineAtMillis")),
            SyncRole.Synced(SyncType.SUBSCRIPTIONS, seedTime = "COALESCE(R.baselineAtMillis, 0)"),
        ),
        Table(
            "user_groups",
            BackupRole.Mapped(setOf("name", "position", "types", "sources", "allChannels", "autoCategory", "ruleFields", "ruleText", "ruleRegex"), mapOf("id" to NEW_IDS)),
            SyncRole.Synced(SyncType.SUBSCRIPTIONS),
            IdPolicy.Derived(listOf("autoCategory")) { (category) -> category?.let(::categoryGroupId) },
        ),
        Table(
            "group_members",
            BackupRole.Mapped(
                setOf("source", "creatorId"),
                mapOf("groupId" to "travels inside BGroup.members; re-linked to the restored group's id, members without a backed-up subscription are dropped"),
            ),
            SyncRole.Synced(SyncType.SUBSCRIPTIONS),
            refs = listOf(Ref("user_groups", "groupId")),
        ),
        Table(
            "group_bans",
            BackupRole.Mapped(
                setOf("source", "creatorId"),
                mapOf("groupId" to "travels inside BGroup.banned; re-linked to the restored group's id, bans without a backed-up subscription are dropped"),
            ),
            SyncRole.Synced(SyncType.SUBSCRIPTIONS),
            refs = listOf(Ref("user_groups", "groupId")),
        ),
        Table(
            "group_exclusions",
            BackupRole.Mapped(
                emptySet(),
                mapOf("groupId" to "travels inside BGroup.excludes", "excludedGroupId" to "travels as the left-out group's name in BGroup.excludes; re-linked to the restored group's id"),
            ),
            SyncRole.Synced(SyncType.SUBSCRIPTIONS),
            refs = listOf(Ref("user_groups", "groupId"), Ref("user_groups", "excludedGroupId")),
        ),
        Table(
            "media_links",
            BackupRole.Mapped(setOf("name", "avatarSource", "avatarKind", "avatarRefId", "createdAtMillis", "preferredSource"), mapOf("id" to NEW_IDS)),
            SyncRole.Synced(SyncType.SUBSCRIPTIONS),
            IdPolicy.Random,
        ),
        Table(
            "media_link_members",
            BackupRole.Mapped(
                setOf("source", "kind", "refId", "name", "avatar", "url", "type"),
                mapOf("linkId" to "travels inside BMediaLink.members; re-linked to the restored media link", "position" to "the order of BMediaLink.members"),
            ),
            SyncRole.Synced(SyncType.SUBSCRIPTIONS),
            refs = listOf(Ref("media_links", "linkId")),
        ),
        Table(
            "group_media_links",
            BackupRole.Mapped(
                emptySet(),
                mapOf("groupId" to "travels inside BGroup.mediaLinks", "linkId" to "travels as BGroup.mediaLinks, indexes into Backup.mediaLinks; re-linked to the restored media link"),
            ),
            SyncRole.Synced(SyncType.SUBSCRIPTIONS),
            refs = listOf(Ref("user_groups", "groupId"), Ref("media_links", "linkId")),
        ),
        Table(
            "external_ids",
            BackupRole.Mapped(
                setOf("localKey", "scheme", "id", "origin", "confirmed"),
                mapOf("updatedAtMillis" to "set to the backup's createdAtMillis on restore"),
            ),
            SyncRole.Synced(SyncType.SUBSCRIPTIONS),
        ),
        Table(
            "playlists",
            BackupRole.Mapped(
                setOf("name", "builtin", "createdAtMillis", "remoteSource", "remoteId", "syncedAtMillis", "remoteCreatorId", "remoteCreatorName", "remoteCreatorAvatar", "rules"),
                mapOf("id" to NEW_IDS),
            ),
            SyncRole.Synced(SyncType.PLAYLISTS),
            IdPolicy.Derived(listOf("builtin", "remoteSource", "remoteId")) { (builtin, source, remote) ->
                derivedPlaylistId(BuiltinPlaylist.entries.firstOrNull { it.name == builtin }, source, remote)
            },
        ),
        Table("playlist_folders", BackupRole.Mapped(setOf("name", "createdAtMillis"), mapOf("id" to NEW_IDS)), SyncRole.Synced(SyncType.PLAYLISTS), IdPolicy.Random),
        Table(
            "playlist_folder_members",
            BackupRole.Mapped(
                emptySet(),
                mapOf("folderId" to "travels as BPlaylist.folders, indexes into Backup.folders", "playlistId" to "travels inside BPlaylist"),
            ),
            SyncRole.Synced(SyncType.PLAYLISTS),
            refs = listOf(Ref("playlist_folders", "folderId"), Ref("playlists", "playlistId")),
        ),
        Table(
            "playlist_items",
            BackupRole.Mapped(
                setOf("source", "itemId", "type", "title", "url", "creatorId", "creatorName", "thumbnail", "thumbnails", "durationSeconds", "position", "addedAtMillis", "episode", "contentRating", "kind"),
                mapOf("playlistId" to "re-linked to the restored playlist"),
            ),
            SyncRole.Synced(SyncType.PLAYLISTS),
            refs = listOf(Ref("playlists", "playlistId")),
        ),
        Table(
            "smart_exclusions",
            BackupRole.Mapped(setOf("source", "itemId"), mapOf("playlistId" to "travels inside BPlaylist.excluded")),
            SyncRole.Synced(SyncType.PLAYLISTS),
            refs = listOf(Ref("playlists", "playlistId")),
        ),
        Table(
            "bookmarks",
            BackupRole.Mapped(
                setOf("source", "itemId", "type", "title", "url", "creatorId", "creatorName", "thumbnail", "thumbnails", "durationSeconds", "positionMillis", "note", "createdAtMillis", "episode", "contentRating"),
                mapOf("id" to NEW_IDS),
            ),
            SyncRole.Synced(SyncType.PLAYLISTS),
            IdPolicy.Random,
        ),
        Table(
            "book_highlights",
            BackupRole.Mapped(setOf("id", "source", "itemId", "startOffset", "endOffset", "quote", "color", "note")),
            SyncRole.Synced(SyncType.PLAYLISTS),
        ),
        Table(
            "history",
            BackupRole.Mapped(setOf("source", "itemId", "type", "title", "url", "creatorId", "creatorName", "thumbnail", "thumbnails", "positionMillis", "durationMillis", "lastWatchedAtMillis", "finished", "partId", "partIndex", "partCount", "partsKind", "deviceId", "deviceName", "episode", "contentRating", "kind")),
            SyncRole.Synced(SyncType.HISTORY, seedTime = "R.lastWatchedAtMillis"),
        ),
        Table("pending_progress", BackupRole.Mapped(setOf("source", "seriesId", "chapterUrl", "number", "title", "finished", "page", "addedAtMillis", "section")), SyncRole.Synced(SyncType.HISTORY, seedTime = "R.addedAtMillis")),
        Table("tracker_records", BackupRole.Mapped(setOf("source", "seriesId", "service", "remoteId", "libraryId", "title", "url", "status", "score", "chaptersRead", "totalChapters", "startedOn", "finishedOn", "updatedAtMillis")), SyncRole.Synced(SyncType.HISTORY, seedTime = "R.updatedAtMillis")),
        Table(
            "pending_works",
            BackupRole.Mapped(setOf("id", "app", "type", "title", "link", "poster", "externalIds", "status", "score", "progress", "total", "repeats", "startedOn", "finishedOn", "notes", "tags", "refused", "addedAtMillis", "updatedAtMillis")),
            SyncRole.Synced(SyncType.HISTORY, seedTime = "R.updatedAtMillis"),
        ),
        Table(
            "pending_finds",
            BackupRole.Left("what the installed extensions have for the waiting works; asked again on the next start"),
            SyncRole.Local("what this device's extensions have for the waiting works"),
        ),
        Table(
            "tracked",
            BackupRole.Mapped(setOf("source", "seriesId", "type", "title", "url", "poster", "status", "score", "progress", "total", "ongoing", "repeats", "startedOn", "finishedOn", "notes", "addedAtMillis", "updatedAtMillis", "tags")),
            SyncRole.Synced(SyncType.HISTORY, seedTime = "R.updatedAtMillis"),
        ),
        Table(
            "work_sources",
            BackupRole.Mapped(setOf("source", "seriesId", "homeSource", "homeSeriesId", "position", "name", "url", "poster", "type", "updatedAtMillis", "homeAtMillis")),
            SyncRole.Synced(SyncType.HISTORY, seedTime = "R.updatedAtMillis"),
        ),
        Table("entry_places", BackupRole.Mapped(setOf("source", "itemId", "seriesId", "section", "number", "updatedAtMillis")), SyncRole.Synced(SyncType.HISTORY, seedTime = "R.updatedAtMillis")),
        Table("part_progress", BackupRole.Mapped(setOf("source", "itemId", "partId", "positionMillis", "durationMillis", "finished", "updatedAtMillis")), SyncRole.Synced(SyncType.HISTORY, seedTime = "R.updatedAtMillis")),
        Table("watch_sessions", BackupRole.Mapped(setOf("source", "itemId", "type", "title", "creatorId", "creatorName", "startedAtMillis", "endedAtMillis", "watchedMillis", "deviceId", "deviceName")), SyncRole.Synced(SyncType.HISTORY, seedTime = "R.endedAtMillis")),
        Table(
            "inbox_events",
            BackupRole.Mapped(setOf("source", "itemId", "creatorId", "creatorName", "type", "title", "url", "thumbnail", "thumbnails", "durationSeconds", "publishedAtMillis", "contentRating", "kind", "episode", "entryKey", "subSource", "subCreatorId", "generation", "firstSeenAtMillis", "discovery", "ackAtMillis", "ackOrigin")),
            SyncRole.Synced(SyncType.HISTORY, seedTime = "COALESCE(R.ackAtMillis, R.firstSeenAtMillis)"),
        ),
        Table(
            "queue",
            BackupRole.Mapped(
                setOf("source", "itemId", "type", "title", "url", "creatorId", "creatorName", "thumbnail", "thumbnails", "durationSeconds", "current", "episode", "contentRating", "kind"),
                mapOf("id" to NEW_IDS, "position" to "the order of Backup.queue"),
            ),
            SyncRole.Synced(SyncType.QUEUE),
            IdPolicy.Random,
        ),
        Table("feed_items", BackupRole.Left("cache; the next refresh refetches"), SyncRole.Synced(SyncType.FEED)),
        Table("channel_cache", BackupRole.Left("cache"), SyncRole.Synced(SyncType.FEED)),
        Table(
            "text_variants",
            BackupRole.Left("cache; text variants, and what the last fetch of an RSS feed said, are fetched from the source again when needed"),
            SyncRole.Local("a cache of text fetched from the source on this device; a peer has other feed rows, and a feed server must not meet one device's validators on another"),
        ),
        Table("translation_history", BackupRole.Left("private local translation history"), SyncRole.Local("private local translation history")),
        Table("translation_cache", BackupRole.Left("local translation cache"), SyncRole.Local("local translation cache")),
        Table("translation_usage", BackupRole.Left("a count of this device's own requests"), SyncRole.Local("a count of this device's own requests")),
        Table(
            "refresh_lease",
            BackupRole.Left("which device refreshes the group's feed now; sync state"),
            SyncRole.Synced(SyncType.FEED),
            // why: one row on every device, so every device derives the same id 0 and the rows merge
            IdPolicy.Derived(emptyList()) { 0L },
        ),
        Table("item_categories", BackupRole.Left("cache; refetched by categorizing"), SyncRole.Synced(SyncType.FEED)),
        Table(
            "feed_matches",
            BackupRole.Left("derived from the feed, the links and the works (docs/library.md)"),
            SyncRole.Local("derived on each device from its feed, links, works and source order"),
            refs = listOf(Ref("media_links", "linkId")),
        ),

        Table(
            "downloads",
            BackupRole.Mapped(
                setOf("source", "itemId", "type", "title", "url", "creatorId", "creatorName", "thumbnail", "thumbnails", "durationSeconds", "kind", "audioOnly", "height", "pinned", "path", "sizeBytes", "pagesDone", "pageCount", "detailJson", "subtitlesJson", "createdAtMillis", "completedAtMillis", "episode", "contentRating", "itemKind"),
                mapOf(
                    "status" to "derived on restore: DONE when the file exists, else MISSING",
                    "downloadedBytes" to "transfer progress",
                    "totalBytes" to "transfer progress",
                    "attempts" to "retry state of this device",
                    "retryAtMillis" to "retry state of this device",
                    "error" to "retry state of this device",
                ),
            ),
            SyncRole.Local("the files are on this device"),
        ),
        Table(
            "torrents",
            BackupRole.Left("torrents are turned on per device, and so is their list"),
            SyncRole.Local("torrents are turned on per device, and so is their list"),
        ),
        Table(
            "custom_covers",
            BackupRole.Left("images of the user's own, up to 10 MB each; a backup stays a small text file (docs/library.md)"),
            SyncRole.Local("images of the user's own, too large for the change log (docs/library.md)"),
        ),
        Table(
            "pinned_thumbnails",
            BackupRole.Left("pinned images on this device; a backup stays a small text file (docs/library.md)"),
            SyncRole.Local("pinned images are a device choice (docs/library.md)"),
        ),
        Table(
            "stored_thumbnails",
            BackupRole.Left("kept variant images on this device; a backup stays a small text file (docs/library.md)"),
            SyncRole.Local("kept variant images are a device choice (docs/library.md)"),
        ),
        Table("custom_volumes", BackupRole.Mapped(setOf("source", "seriesId", "id", "title", "position", "fromNumber", "toNumber", "itemIds", "updatedAtMillis")), SyncRole.Synced(SyncType.HISTORY)),
        Table("series_grouping", BackupRole.Mapped(setOf("source", "seriesId", "blockSize", "overSource", "updatedAtMillis")), SyncRole.Synced(SyncType.HISTORY)),
        Table("extension_store", BackupRole.Mapped(setOf("extensionId", "key", "value")), SyncRole.Local("an extension's private state on this device")),
        Table("release_dates", BackupRole.Left("derived from the feed; the next refresh fills it"), SyncRole.Local("derived on each device from its feed and what it reads of a series")),
        Table("extension_usage", BackupRole.Left("what extensions used on this device"), SyncRole.Local("what extensions used on this device")),
        Table("sync_log", BackupRole.Left("device sync's change log; a restore is logged as new changes"), SyncRole.Local("the change log itself")),
        Table("sync_state", BackupRole.Left("this device's sync identity and clock"), SyncRole.Local("this device's sync identity and clock")),
        Table("sync_peers", BackupRole.Left("how this device reaches the others"), SyncRole.Local("how this device reaches the others, with its cursors")),
    )

    /** The tables of each [SyncType], in apply order; HANDOFF has none. */
    val byType: Map<SyncType, List<String>> = SyncType.entries.associateWith { type -> all.filter { (it.sync as? SyncRole.Synced)?.type == type }.map { it.name } }

    /** Synced tables that belong to no type and travel whatever is selected. */
    val alwaysSynced: Set<String> = all.filter { (it.sync as? SyncRole.Synced)?.let { s -> s.type == null } == true }.map { it.name }.toSet()

    /** Synced tables in apply order. */
    val synced: List<SyncedTable> = all.mapNotNull { t -> (t.sync as? SyncRole.Synced)?.let { SyncedTable(t.name, it.keep, it.seedTime) } }

    private val rank: Map<String, Int> = synced.withIndex().associate { (i, t) -> t.name to i }

    /** Where [table]'s rows come in a batch from a peer; null for a table that does not sync. */
    fun applyRank(table: String): Int? = rank[table]

    /** Tables whose numeric ids are renumbered, each with the child columns that hold its ids. */
    val renumbered: List<Renumbered> = all.mapNotNull { t ->
        val children = all.flatMap { c -> c.refs.filter { it.table == t.name }.map { ChildColumn(c.name, it.column) } }
        when (val ids = t.ids) {
            IdPolicy.None -> null
            IdPolicy.Random -> Renumbered(t.name, children, emptyList()) { null }
            is IdPolicy.Derived -> Renumbered(t.name, children, ids.columns, ids.derive)
        }
    }
}
