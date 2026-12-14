package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

/** The Updates tab; filled by #724. */
public interface UpdatesRepository

// why: an empty slot; the #724 slice that moves this domain off Library gives it methods that read library
@Suppress("UnusedPrivateProperty")
internal class RoomUpdatesRepository(private val library: Library) : UpdatesRepository
