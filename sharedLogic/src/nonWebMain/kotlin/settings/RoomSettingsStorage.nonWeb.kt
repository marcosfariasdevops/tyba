package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import androidx.room.PooledConnection
import androidx.room.execSQL
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SettingsDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase

/** The settings table of [db]. */
public class RoomSettingsStorage(private val db: TybaDatabase) : SettingsStorage {
    override val rows: SettingsDao get() = db.settings()

    override suspend fun <R> atOnce(block: suspend () -> R): R = db.useWriterConnection { tx -> tx.immediateTransaction { block() } }

    /** Checkpoints the WAL, runs VACUUM and checkpoints again; false when a checkpoint was busy (a reader held the WAL), so pages may remain. */
    override suspend fun scrub(): Boolean = db.useWriterConnection { c ->
        if (!c.checkpoint()) return@useWriterConnection false
        c.execSQL("VACUUM")
        c.checkpoint()
    }

    // why: a busy checkpoint does not throw; it says so in the first column of its row
    private suspend fun PooledConnection.checkpoint(): Boolean = usePrepared("PRAGMA wal_checkpoint(TRUNCATE)") { st -> !st.step() || st.getLong(0) == 0L }
}
