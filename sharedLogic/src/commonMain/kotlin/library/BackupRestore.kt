package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RestoreRepo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.compareRepos
import kotlinx.coroutines.withContext

/** What a backup holds and what a restore takes, picked by the user (ADR 0008). [SECRETS] only goes in an encrypted backup (ADR 0008). */
public enum class BackupSection { TITLES, HISTORY, PLAYLISTS, EXTENSIONS, SETTINGS, PERSONALIZATION, NETWORK, SECRETS }

/** What a backup holds unless the user picks otherwise: every section but Secrets (ADR 0008). */
public val DEFAULT_BACKUP_SECTIONS: Set<BackupSection> = BackupSection.entries.toSet() - BackupSection.SECRETS

/** [MERGE] joins the backup with this device's data; [REPLACE] swaps each picked section for the backup's (ADR 0008). */
public enum class RestoreMode { MERGE, REPLACE }

/** A read backup, checked, waiting for the user to pick the repos to trust and the [sections] to restore. */
public class RestorePreview internal constructor(internal val backup: DecodedBackup, public val repos: List<RestoreRepo>) {
    /** The sections the file holds. */
    public val sections: Set<BackupSection> get() = backup.sections
    public val createdAtMillis: Long get() = backup.createdAtMillis
}

/** How the restore of one backed-up extension went: installed again, or why not. */
public data class ExtensionRestore(val id: String, val name: String, val installed: Boolean, val reason: String? = null)

/** [skippedSecrets]: Secrets keys left as they were, since this device has a sealed value and no store to seal the new one (ADR 0023). */
public data class RestoreResult(val droppedGrants: Int, val extensions: List<ExtensionRestore> = emptyList(), val skippedSecrets: List<String> = emptyList())

/**
 * Reads and checks [bytes], decrypting them with [password] when [isEncryptedBackup], and compares its repos with the pinned ones. Writes nothing.
 * Throws [BackupRejected], for a wrong or missing password too.
 */
public suspend fun Library.previewRestore(bytes: ByteArray, password: String? = null): RestorePreview = withContext(defaultDispatcher) { decode(bytes, password) }.let { RestorePreview(it, compareRepos(it.repos)) }

/** [previewRestore] then [restoreBackup] with the default picks (tests, scripts). */
public suspend fun Library.restoreBackup(bytes: ByteArray, mode: RestoreMode = RestoreMode.MERGE): RestoreResult = restoreBackup(previewRestore(bytes), mode = mode)

/**
 * Restores the [sections] the file holds, by [mode] (ADR 0008): a table the file lacks is not touched; a table it has is merged or
 * replaced by its own rule. Repos: only the [trusted] ones are added (a different key replaces the pinned one). Grants: only those an installed
 * extension accepts, or that wait for an extension not installed yet. Extensions are then installed again from their trusted repos, and their
 * stored values follow. Downloads are merged; one without its file is MISSING. A subscription keeps its last refresh, and its local upload gap,
 * description and tags when the backup lacks them (docs/backup.md). Nothing is touched if the backup is invalid.
 */
public suspend fun Library.restoreBackup(
    preview: RestorePreview,
    trusted: Set<String> = preview.repos.filter { it.trustedByDefault }.map { it.url }.toSet(),
    sections: Set<BackupSection> = preview.sections,
    mode: RestoreMode = RestoreMode.MERGE,
): RestoreResult {
    val b = preview.backup
    val pick = sections intersect b.sections
    val replace = mode == RestoreMode.REPLACE
    val run = RestoreRun(b.createdAtMillis, trusted)
    val todo = b.tables.filter { it.table.section in pick }
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            for (p in todo) p.restore(this@restoreBackup, replace, run)
        }
    }
    ensureBuiltins()
    for (p in todo) p.afterCommit(this, replace, run)
    return RestoreResult(run.droppedGrants, run.extensions, run.skippedSecrets)
}
