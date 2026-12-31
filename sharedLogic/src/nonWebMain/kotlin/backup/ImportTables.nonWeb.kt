package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement

/** The most rows an import takes from one database: they are all in memory until it is applied. */
internal const val IMPORT_MAX_ROWS: Int = 250_000

internal fun SQLiteStatement.text(column: Int): String? = if (isNull(column)) null else getText(column)

/**
 * The tables of another app's SQLite database [db], untrusted: at most [maxRows] rows are taken from it. Tables grow over the versions of an
 * app, so a table or a column that is missing leaves out what it would hold. [name]: what a refusal calls the file.
 */
internal class ImportTables(private val db: SQLiteConnection, private val name: String, private val maxRows: Int) {
    private var rows = 0

    /** Rows with nothing to go by, the caller's included. */
    var unreadable: Int = 0

    /** The schema version the app wrote; 0 when it wrote none. */
    val version: Long = db.prepare("PRAGMA user_version").use { st -> if (st.step()) st.getLong(0) else 0L }

    fun each(sql: String, row: (SQLiteStatement) -> Unit): Unit = db.prepare(sql).use { st ->
        while (st.step()) {
            if (++rows > maxRows) throw BackupRejected("$name has more than $maxRows rows to import")
            row(st)
        }
    }

    /** The columns of [table]; empty when there is no such table. */
    fun columns(table: String): Set<String> = db.prepare("SELECT c.name FROM sqlite_master m JOIN pragma_table_info(m.name) c WHERE m.type = 'table' AND m.name = ? COLLATE NOCASE").use { st ->
        // why: no app has a view in the place of a table, and one in a made-up file can have rows without end
        st.bindText(1, table)
        buildSet<String> { while (st.step()) add(st.getText(0)) }
    }

    /** Whether [table] is there with its [needed] columns. The rows of one without them count as unreadable, so the user is told. */
    fun has(table: String, needed: List<String>): Boolean {
        val columns = columns(table)
        if (columns.containsAll(needed)) return true
        if (columns.isNotEmpty()) each("SELECT COUNT(*) FROM $table") { unreadable += it.getLong(0).toInt() }
        return false
    }
}
