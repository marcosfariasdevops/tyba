package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

/** Resolving what an item plays; filled by #724. */
public interface StreamRepository

// why: an empty slot; the #724 slice that moves this domain off Library gives it methods that read library
@Suppress("UnusedPrivateProperty")
internal class RoomStreamRepository(private val library: Library) : StreamRepository
