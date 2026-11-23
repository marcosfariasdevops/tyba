package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.AutoMigration
import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RenameColumn
import androidx.room.RoomDatabaseConstructor
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import androidx.room.TypeConverters
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncDao
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncDevice
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncLogEntry
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncPeer
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncState
import kotlinx.coroutines.Dispatchers

/** Peers sync only at the same version (ADR 0028). */
public const val DB_VERSION: Int = 29

@Database(
    entities = [
        Subscription::class, Group::class, GroupMember::class, GroupBan::class, GroupExclusion::class, FeedItem::class,
        Repo::class, InstalledExtension::class, Grant::class, StoredValue::class, Setting::class,
        HistoryEntry::class, QueueEntry::class, DownloadEntry::class, Playlist::class, PlaylistEntry::class,
        ChannelCacheEntry::class, ItemCategory::class, PartProgress::class,
        PlaylistFolder::class, PlaylistFolderMember::class, SmartExclusion::class, WatchSession::class, Bookmark::class,
        LinkedCreator::class, LinkedMember::class, UpdateEntry::class, FeedMatch::class, TrackedWork::class,
        SyncLogEntry::class, SyncState::class, SyncDevice::class, SyncPeer::class,
    ],
    version = DB_VERSION,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8), AutoMigration(from = 8, to = 9), AutoMigration(from = 9, to = 10), AutoMigration(from = 10, to = 11), AutoMigration(from = 11, to = 12), AutoMigration(from = 12, to = 13), AutoMigration(from = 13, to = 14), AutoMigration(from = 14, to = 15), AutoMigration(from = 15, to = 16), AutoMigration(from = 16, to = 17), AutoMigration(from = 17, to = 18), AutoMigration(from = 18, to = 19), AutoMigration(from = 19, to = 20, spec = RenumberForSync::class), AutoMigration(from = 20, to = 21), AutoMigration(from = 21, to = 22, spec = GroupRulesMigration::class), AutoMigration(from = 22, to = 23), AutoMigration(from = 23, to = 24), AutoMigration(from = 24, to = 25), AutoMigration(from = 25, to = 26), AutoMigration(from = 26, to = 27), AutoMigration(from = 27, to = 28, spec = EpisodeColumnsMigration::class), AutoMigration(from = 28, to = 29)],
)
@TypeConverters(Converters::class)
@ConstructedBy(TybaDatabaseConstructor::class)
public abstract class TybaDatabase : RoomDatabase() {
    public abstract fun subscriptions(): SubscriptionDao
    public abstract fun groups(): GroupDao
    public abstract fun feed(): FeedDao
    public abstract fun extensions(): ExtensionDao
    public abstract fun settings(): SettingsDao
    public abstract fun history(): HistoryDao
    public abstract fun queue(): QueueDao
    public abstract fun downloads(): DownloadDao
    public abstract fun playlists(): PlaylistDao
    public abstract fun channelCache(): ChannelCacheDao
    public abstract fun itemCategories(): ItemCategoryDao
    public abstract fun partProgress(): PartProgressDao
    public abstract fun watchSessions(): WatchSessionDao
    public abstract fun creators(): CreatorDao
    public abstract fun bookmarks(): BookmarkDao
    public abstract fun updates(): UpdatesDao
    public abstract fun matches(): MatchDao
    public abstract fun tracked(): TrackedDao
    public abstract fun sync(): SyncDao
}

/** Database 22 (ADR 0033): a name-match group's terms become a rule on Name, the same comma-separated text. */
@RenameColumn(tableName = "user_groups", fromColumnName = "nameTerms", toColumnName = "ruleText")
internal class GroupRulesMigration : AutoMigrationSpec {
    override fun onPostMigrate(connection: SQLiteConnection) {
        connection.execSQL("UPDATE user_groups SET ruleFields = 'NAME' WHERE ruleText != ''")
    }
}

/** Database 28 (ADR 0066): queue, updates, playlist and download rows of an episode take its EpisodeRef from the item's feed or history row. */
internal class EpisodeColumnsMigration : AutoMigrationSpec {
    override fun onPostMigrate(connection: SQLiteConnection) {
        for (table in listOf("queue", "updates", "playlist_items", "downloads")) connection.execSQL(
            "UPDATE $table SET episode = COALESCE(" +
                "(SELECT f.episode FROM feed_items f WHERE f.source = $table.source AND f.itemId = $table.itemId), " +
                "(SELECT h.episode FROM history h WHERE h.source = $table.source AND h.itemId = $table.itemId)) WHERE episode IS NULL",
        )
    }
}

// why: Room's KSP processor generates the actual for each target
@Suppress("KotlinNoActualForExpect")
public expect object TybaDatabaseConstructor : RoomDatabaseConstructor<TybaDatabase> {
    override fun initialize(): TybaDatabase
}

internal fun RoomDatabase.Builder<TybaDatabase>.tyba(): TybaDatabase =
    setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
