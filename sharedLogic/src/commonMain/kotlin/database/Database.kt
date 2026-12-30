package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.AutoMigration
import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.DeleteTable
import androidx.room.RenameColumn
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.TypeConverters
import androidx.room.migration.AutoMigrationSpec
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.inboxBaseKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOpenCallback
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.KEPT_RELEASES
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlin.time.Clock

/** Peers sync only at the same version (ADR 0007). */
public const val DB_VERSION: Int = 63

@Database(
    entities = [
        Subscription::class, Group::class, GroupMember::class, GroupBan::class, GroupExclusion::class, FeedItem::class,
        Repo::class, InstalledExtension::class, Grant::class, StoredValue::class, Setting::class,
        HistoryEntry::class, QueueEntry::class, DownloadEntry::class, Playlist::class, PlaylistEntry::class,
        ChannelCacheEntry::class, TextVariant::class, RefreshLease::class, ItemCategory::class, PartProgress::class,
        PlaylistFolder::class, PlaylistFolderMember::class, SmartExclusion::class, WatchSession::class, Bookmark::class, BookHighlight::class,
        MediaLink::class, MediaLinkMember::class, GroupMediaLink::class, ExternalId::class, FeedMatch::class, TrackedWork::class, CustomCover::class, PinnedThumbnail::class, StoredThumbnail::class, CustomVolume::class, SeriesGrouping::class, PendingProgress::class, TrackerRecord::class,
        SyncLogEntry::class, SyncState::class, SyncDevice::class, SyncPeer::class, SyncRemoval::class,
        FollowState::class, InboxEvent::class, TorrentRow::class, TranslationHistory::class, TranslationCache::class, UsageDay::class, ExtensionUsageDay::class,
        WorkSource::class, PlacedEntry::class, ReleaseDate::class, PendingWork::class, PendingFind::class,
    ],
    version = DB_VERSION,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8), AutoMigration(from = 8, to = 9), AutoMigration(from = 9, to = 10), AutoMigration(from = 10, to = 11), AutoMigration(from = 11, to = 12), AutoMigration(from = 12, to = 13), AutoMigration(from = 13, to = 14), AutoMigration(from = 14, to = 15), AutoMigration(from = 15, to = 16), AutoMigration(from = 16, to = 17), AutoMigration(from = 17, to = 18), AutoMigration(from = 18, to = 19), AutoMigration(from = 19, to = 20, spec = RenumberForSync::class), AutoMigration(from = 20, to = 21), AutoMigration(from = 21, to = 22, spec = GroupRulesMigration::class), AutoMigration(from = 22, to = 23), AutoMigration(from = 23, to = 24), AutoMigration(from = 24, to = 25), AutoMigration(from = 25, to = 26), AutoMigration(from = 26, to = 27), AutoMigration(from = 27, to = 28, spec = EpisodeColumnsMigration::class), AutoMigration(from = 28, to = 29), AutoMigration(from = 30, to = 31), AutoMigration(from = 31, to = 32), AutoMigration(from = 32, to = 33), AutoMigration(from = 33, to = 34), AutoMigration(from = 34, to = 35), AutoMigration(from = 35, to = 36), AutoMigration(from = 36, to = 37), AutoMigration(from = 37, to = 38), AutoMigration(from = 38, to = 39), AutoMigration(from = 39, to = 40), AutoMigration(from = 40, to = 41), AutoMigration(from = 41, to = 42), AutoMigration(from = 42, to = 43), AutoMigration(from = 43, to = 44), AutoMigration(from = 44, to = 45), AutoMigration(from = 45, to = 46), AutoMigration(from = 46, to = 47), AutoMigration(from = 47, to = 48), AutoMigration(from = 48, to = 49), AutoMigration(from = 49, to = 50), AutoMigration(from = 50, to = 51), AutoMigration(from = 51, to = 52), AutoMigration(from = 52, to = 53), AutoMigration(from = 53, to = 54), AutoMigration(from = 54, to = 55), AutoMigration(from = 55, to = 56, spec = RecentInboxMigration::class), AutoMigration(from = 56, to = 57, spec = DropUpdatesMigration::class), AutoMigration(from = 57, to = 58), AutoMigration(from = 58, to = 59), AutoMigration(from = 59, to = 60), AutoMigration(from = 60, to = 61, spec = ReleaseDatesMigration::class), AutoMigration(from = 61, to = 62), AutoMigration(from = 62, to = 63)],
)
@TypeConverters(Converters::class)
@ConstructedBy(TybaDatabaseConstructor::class)
public abstract class TybaDatabase : RoomDatabase() {
    public abstract fun subscriptions(): SubscriptionDao
    public abstract fun groups(): GroupDao
    public abstract fun feed(): FeedDao
    public abstract fun extensions(): ExtensionDao
    public abstract fun settings(): SettingsDao
    public abstract fun translationHistory(): TranslationHistoryDao
    public abstract fun translationUsage(): TranslationUsageDao
    public abstract fun extensionUsage(): ExtensionUsageDao
    public abstract fun history(): HistoryDao
    public abstract fun queue(): QueueDao
    public abstract fun downloads(): DownloadDao
    public abstract fun playlists(): PlaylistDao
    public abstract fun channelCache(): ChannelCacheDao
    public abstract fun textVariants(): TextVariantDao
    public abstract fun refreshLease(): RefreshLeaseDao
    public abstract fun itemCategories(): ItemCategoryDao
    public abstract fun partProgress(): PartProgressDao
    public abstract fun watchSessions(): WatchSessionDao
    public abstract fun mediaLinks(): MediaLinkDao
    public abstract fun externalIds(): ExternalIdDao
    public abstract fun bookmarks(): BookmarkDao
    public abstract fun bookHighlights(): BookHighlightDao
    public abstract fun followStates(): FollowStateDao
    public abstract fun inbox(): InboxDao
    public abstract fun matches(): MatchDao
    public abstract fun tracked(): TrackedDao
    public abstract fun torrents(): TorrentDao
    public abstract fun customCovers(): CustomCoverDao

    public abstract fun pinnedThumbnails(): PinnedThumbnailDao

    public abstract fun storedThumbnails(): StoredThumbnailDao
    public abstract fun customVolumes(): CustomVolumeDao
    public abstract fun seriesGrouping(): SeriesGroupingDao
    public abstract fun pendingProgress(): PendingProgressDao
    public abstract fun trackerRecords(): TrackerRecordDao
    public abstract fun workSources(): WorkSourceDao
    public abstract fun entryPlaces(): EntryPlaceDao
    public abstract fun releaseDates(): ReleaseDateDao
    public abstract fun pendingWorks(): PendingWorkDao
    public abstract fun pendingFinds(): PendingFindDao
    public abstract fun sync(): SyncDao
}

/** Database 22 (docs/library.md): a name-match group's terms become a rule on Name, the same comma-separated text. */
@RenameColumn(tableName = "user_groups", fromColumnName = "nameTerms", toColumnName = "ruleText")
internal class GroupRulesMigration : AutoMigrationSpec {
    override fun onPostMigrate(connection: SQLiteConnection) {
        connection.execSQL("UPDATE user_groups SET ruleFields = 'NAME' WHERE ruleText != ''")
    }
}

private class MigratedUpdate(
    val source: String,
    val itemId: String,
    val creatorId: String,
    val creatorName: String,
    val type: String,
    val title: String,
    val url: String,
    val thumbnail: String?,
    val durationSeconds: Long?,
    val publishedAtMillis: Long?,
    val episode: String?,
    val thumbnails: String,
    val contentRating: String?,
    val kind: String,
    val roundAtMillis: Long,
    val readAtMillis: Long?,
)

private fun SQLiteStatement.bindNullableText(index: Int, value: String?) {
    if (value == null) bindNull(index) else bindText(index, value)
}

private fun SQLiteStatement.bindNullableLong(index: Int, value: Long?) {
    if (value == null) bindNull(index) else bindLong(index, value)
}

/** Database 56 (issue #1458, #1461): feed rows keep when they were first seen; follows get a baseline and legacy updates become inbox events. */
internal class RecentInboxMigration : AutoMigrationSpec {
    override fun onPostMigrate(connection: SQLiteConnection) {
        val now = Clock.System.now().toEpochMilliseconds()
        connection.execSQL("UPDATE feed_items SET firstSeenAtMillis = fetchedAtMillis")
        connection.execSQL(
            "INSERT INTO follow_states (source, creatorId, generation, baselineComplete, baselineAtMillis) " +
                "SELECT source, creatorId, 0, 1, COALESCE(lastRefreshMillis, $now) FROM subscriptions",
        )
        val rows = connection.prepare(
            "SELECT source, itemId, creatorId, creatorName, type, title, url, thumbnail, durationSeconds, publishedAtMillis, " +
                "episode, thumbnails, contentRating, kind, roundAtMillis, readAtMillis FROM updates",
        ).use { st ->
            buildList {
                while (st.step()) {
                    add(
                        MigratedUpdate(
                            source = st.getText(0),
                            itemId = st.getText(1),
                            creatorId = st.getText(2),
                            creatorName = st.getText(3),
                            type = st.getText(4),
                            title = st.getText(5),
                            url = st.getText(6),
                            thumbnail = if (st.isNull(7)) null else st.getText(7),
                            durationSeconds = if (st.isNull(8)) null else st.getLong(8),
                            publishedAtMillis = if (st.isNull(9)) null else st.getLong(9),
                            episode = if (st.isNull(10)) null else st.getText(10),
                            thumbnails = st.getText(11),
                            contentRating = if (st.isNull(12)) null else st.getText(12),
                            kind = st.getText(13),
                            roundAtMillis = st.getLong(14),
                            readAtMillis = if (st.isNull(15)) null else st.getLong(15),
                        ),
                    )
                }
            }
        }
        val converters = Converters()
        val insert = connection.prepare(
            "INSERT INTO inbox_events (" +
                "source, itemId, creatorId, creatorName, type, title, url, thumbnail, durationSeconds, publishedAtMillis, " +
                "episode, thumbnails, contentRating, kind, entryKey, subSource, subCreatorId, generation, firstSeenAtMillis, discovery, ackAtMillis, ackOrigin" +
                ") VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14, ?15, ?16, ?17, 0, ?18, 'LEGACY', ?19, ?20)",
        )
        insert.use { st ->
            for (row in rows) {
                st.reset()
                st.bindText(1, row.source)
                st.bindText(2, row.itemId)
                st.bindText(3, row.creatorId)
                st.bindText(4, row.creatorName)
                st.bindText(5, row.type)
                st.bindText(6, row.title)
                st.bindText(7, row.url)
                st.bindNullableText(8, row.thumbnail)
                st.bindNullableLong(9, row.durationSeconds)
                st.bindNullableLong(10, row.publishedAtMillis)
                st.bindNullableText(11, row.episode)
                st.bindText(12, row.thumbnails)
                st.bindNullableText(13, row.contentRating)
                st.bindText(14, row.kind)
                st.bindText(15, inboxBaseKey(row.source, row.itemId, converters.toEntry(row.episode)))
                st.bindText(16, row.source)
                st.bindText(17, row.creatorId)
                st.bindLong(18, row.roundAtMillis)
                st.bindNullableLong(19, row.readAtMillis)
                st.bindNullableText(20, if (row.readAtMillis != null) "LEGACY" else null)
                st.step()
            }
        }
    }
}

/** Database 57: the updates table goes; database 56 copied its rows into the inbox events. */
@DeleteTable(tableName = "updates")
internal class DropUpdatesMigration : AutoMigrationSpec {
    override fun onPostMigrate(connection: SQLiteConnection) {
        // why: a peer at version 57 has no such table, so its pending changes would only fail there
        connection.execSQL("DELETE FROM sync_log WHERE tbl = 'updates'")
    }
}

/** Database 61 (issue #2295): each follow gets the release dates that its stored feed items have. */
internal class ReleaseDatesMigration : AutoMigrationSpec {
    override fun onPostMigrate(connection: SQLiteConnection) {
        val releases = FEED_RELEASES.replace(":now", Clock.System.now().toEpochMilliseconds().toString())
        connection.execSQL(
            "INSERT INTO release_dates (source, creatorId, itemId, publishedAtMillis, number, section) " +
                "SELECT source, creatorId, itemId, publishedAtMillis, number, section FROM " +
                "(SELECT *, ROW_NUMBER() OVER (PARTITION BY source, creatorId ORDER BY publishedAtMillis DESC) AS place FROM ($releases)) WHERE place <= $KEPT_RELEASES",
        )
    }
}

/** Database 28 (ADR 0019): queue, updates, playlist and download rows of an episode take its EpisodeRef from the item's feed or history row. */
internal class EpisodeColumnsMigration : AutoMigrationSpec {
    override fun onPostMigrate(connection: SQLiteConnection) {
        for (table in listOf("queue", "updates", "playlist_items", "downloads")) {
            connection.execSQL(
                "UPDATE $table SET episode = COALESCE(" +
                    "(SELECT f.episode FROM feed_items f WHERE f.source = $table.source AND f.itemId = $table.itemId), " +
                    "(SELECT h.episode FROM history h WHERE h.source = $table.source AND h.itemId = $table.itemId)) WHERE episode IS NULL",
            )
        }
    }
}

/**
 * Database 30 (ADR 0006): linked creators become media links with the same ids, their members channel members that cache the
 * subscription's name, avatar and url. Manual, since an auto migration drops the old tables before its spec could copy them.
 */
internal val MediaLinksMigration: Migration = object : Migration(29, 30) {
    override fun migrate(connection: SQLiteConnection) {
        listOf(
            "CREATE TABLE IF NOT EXISTS `media_links` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `avatarSource` TEXT, " +
                "`avatarKind` TEXT, `avatarRefId` TEXT, `createdAtMillis` INTEGER NOT NULL, `preferredSource` TEXT)",
            "INSERT INTO media_links (id, name, avatarSource, avatarKind, avatarRefId, createdAtMillis, preferredSource) " +
                "SELECT id, name, avatarSource, CASE WHEN avatarSource IS NOT NULL AND avatarCreatorId IS NOT NULL THEN 'CHANNEL' END, avatarCreatorId, createdAtMillis, preferredSource FROM linked_creators",
            "CREATE TABLE IF NOT EXISTS `media_link_members` (`linkId` INTEGER NOT NULL, `source` TEXT NOT NULL, `kind` TEXT NOT NULL, `refId` TEXT NOT NULL, " +
                "`name` TEXT NOT NULL, `avatar` TEXT, `url` TEXT, `type` TEXT, `position` INTEGER NOT NULL, PRIMARY KEY(`linkId`, `source`, `kind`, `refId`), " +
                "FOREIGN KEY(`linkId`) REFERENCES `media_links`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_media_link_members_source_refId` ON `media_link_members` (`source`, `refId`)",
            "INSERT INTO media_link_members (linkId, source, kind, refId, name, avatar, url, type, position) " +
                "SELECT m.linkId, m.source, 'CHANNEL', m.creatorId, COALESCE(s.name, m.creatorId), s.avatar, s.url, NULL, m.position " +
                "FROM linked_members m LEFT JOIN subscriptions s ON s.source = m.source AND s.creatorId = m.creatorId",
            "CREATE TABLE IF NOT EXISTS `feed_matches_new` (`source` TEXT NOT NULL, `itemId` TEXT NOT NULL, `linkId` INTEGER NOT NULL, `groupKey` TEXT NOT NULL, " +
                "`preferred` INTEGER NOT NULL, `preferredSource` TEXT NOT NULL, `preferredItemId` TEXT NOT NULL, PRIMARY KEY(`linkId`, `source`, `itemId`), " +
                "FOREIGN KEY(`source`, `itemId`) REFERENCES `feed_items`(`source`, `itemId`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`linkId`) REFERENCES `media_links`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "INSERT INTO feed_matches_new SELECT source, itemId, linkId, groupKey, preferred, preferredSource, preferredItemId FROM feed_matches WHERE linkId IN (SELECT id FROM media_links)",
            "DROP TABLE feed_matches",
            "ALTER TABLE feed_matches_new RENAME TO feed_matches",
            "CREATE INDEX IF NOT EXISTS `index_feed_matches_source_itemId` ON `feed_matches` (`source`, `itemId`)",
            "CREATE INDEX IF NOT EXISTS `index_feed_matches_groupKey` ON `feed_matches` (`groupKey`)",
            "DROP TABLE linked_members",
            "DROP TABLE linked_creators",
            // why: a peer at version 30 has no such tables, so their pending changes would only fail there
            "DELETE FROM sync_log WHERE tbl IN ('linked_creators', 'linked_members')",
            "CREATE TABLE IF NOT EXISTS `group_media_links` (`groupId` INTEGER NOT NULL, `linkId` INTEGER NOT NULL, PRIMARY KEY(`groupId`, `linkId`), " +
                "FOREIGN KEY(`groupId`) REFERENCES `user_groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`linkId`) REFERENCES `media_links`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_group_media_links_linkId` ON `group_media_links` (`linkId`)",
            "CREATE TABLE IF NOT EXISTS `external_ids` (`localKey` TEXT NOT NULL, `scheme` TEXT NOT NULL, `id` TEXT NOT NULL, `origin` TEXT NOT NULL, " +
                "`confirmed` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`localKey`, `scheme`))",
        ).forEach { connection.execSQL(it) }
    }
}

// why: Room's KSP processor generates the actual for each target
@Suppress("KotlinNoActualForExpect")
public expect object TybaDatabaseConstructor : RoomDatabaseConstructor<TybaDatabase> {
    override fun initialize(): TybaDatabase
}

internal fun RoomDatabase.Builder<TybaDatabase>.tyba(queryDispatcher: CoroutineDispatcher = Dispatchers.IO): TybaDatabase = setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(queryDispatcher).addMigrations(MediaLinksMigration).addCallback(SyncOpenCallback).build()
