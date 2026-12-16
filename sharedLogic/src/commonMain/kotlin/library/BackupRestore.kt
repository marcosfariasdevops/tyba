package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RestoreRepo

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
