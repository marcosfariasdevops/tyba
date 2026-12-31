package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

/**
 * A synced table (ADR 0007), as [io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Tables] lists it. [keep] is an SQL condition over the row alias `R`;
 * rows outside it stay on the device. [seedTime] is SQL over `R` giving the row's own time in ms, its timestamp when it is seeded; null seeds at 1.
 */
internal class SyncedTable(val name: String, val keep: String? = null, val seedTime: String? = null) {
    fun keepFor(alias: String): String = keep?.replace("R.", "$alias.")?.let { " AND ($it)" } ?: ""
}
