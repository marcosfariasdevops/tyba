package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.TypeConverters
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers

@Database(
    entities = [
        Subscription::class, Group::class, GroupMember::class, FeedItem::class,
        Repo::class, InstalledExtension::class, Grant::class, StoredValue::class, Setting::class,
    ],
    version = 1,
)
@TypeConverters(Converters::class)
@ConstructedBy(TybaDatabaseConstructor::class)
public abstract class TybaDatabase : RoomDatabase() {
    public abstract fun subscriptions(): SubscriptionDao
    public abstract fun groups(): GroupDao
    public abstract fun feed(): FeedDao
    public abstract fun extensions(): ExtensionDao
    public abstract fun settings(): SettingsDao
}

// why: Room's KSP processor generates the actual for each target
@Suppress("KotlinNoActualForExpect")
public expect object TybaDatabaseConstructor : RoomDatabaseConstructor<TybaDatabase> {
    override fun initialize(): TybaDatabase
}

internal fun RoomDatabase.Builder<TybaDatabase>.tyba(): TybaDatabase =
    setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
