package io.gitlab.marcosfariasdev.tyba.sharedlogic

import androidx.room.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** A SQLite driver that counts how many times the statements starting with [counted] ran in each savepoint. */
internal class SavepointCounter(private val counted: String, private val real: SQLiteDriver = BundledSQLiteDriver()) : SQLiteDriver by real {
    private val perSavepoint = mutableListOf(0)

    fun database(queryDispatcher: CoroutineDispatcher = Dispatchers.Unconfined): TybaDatabase = Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(this).setQueryCoroutineContext(queryDispatcher).build()

    /** The counts of the savepoints [block] opened. */
    suspend fun count(block: suspend () -> Unit): List<Int> {
        perSavepoint.clear()
        perSavepoint.add(0)
        block()
        return perSavepoint.filter { it > 0 }
    }

    override fun open(fileName: String): SQLiteConnection {
        val connection = real.open(fileName)
        return object : SQLiteConnection by connection {
            override fun prepare(sql: String): SQLiteStatement {
                val statement = connection.prepare(sql)
                return object : SQLiteStatement by statement {
                    override fun step(): Boolean {
                        if (sql.startsWith("SAVEPOINT")) perSavepoint.add(0)
                        if (sql.startsWith(counted)) perSavepoint[perSavepoint.lastIndex]++
                        return statement.step()
                    }
                }
            }
        }
    }
}
