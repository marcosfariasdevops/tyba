package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

/** Books opened from this device; filled by #724. */
public interface LocalBookRepository

// why: an empty slot; the #724 slice that moves this domain off Library gives it methods that read library
@Suppress("UnusedPrivateProperty")
internal class RoomLocalBookRepository(private val library: Library) : LocalBookRepository
