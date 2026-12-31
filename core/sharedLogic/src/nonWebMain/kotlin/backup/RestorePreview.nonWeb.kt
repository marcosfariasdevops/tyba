package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RestoreRepo

/** A read backup, checked, waiting for the user to pick the repos to trust and the [sections] to restore. */
public class RestorePreview internal constructor(internal val backup: CheckedBackup, public val repos: List<RestoreRepo>) {
    /** The sections the file holds. */
    public val sections: Set<BackupSection> get() = backup.sections
    public val createdAtMillis: Long get() = backup.createdAtMillis
}
