package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

/** This device's sync id and name, for the rows it writes (docs/sync.md); the id exists with sync off too. Koin holds one. */
public class ThisDevice internal constructor(private val sync: SyncService) {
    /** The sync id and the name. */
    public suspend fun idAndName(): Pair<String, String> = sync.identity().id to sync.name()
}
