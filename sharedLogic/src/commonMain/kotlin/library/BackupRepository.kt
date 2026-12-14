package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

/** Backup and restore; filled by #724. */
public interface BackupRepository

// why: an empty slot; the #724 slice that moves this domain off Library gives it methods that read library
@Suppress("UnusedPrivateProperty")
internal class RoomBackupRepository(private val library: Library) : BackupRepository
