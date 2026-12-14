package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

/** Media links; filled by #724. */
public interface MediaLinkRepository

// why: an empty slot; the #724 slice that moves this domain off Library gives it methods that read library
@Suppress("UnusedPrivateProperty")
internal class RoomMediaLinkRepository(private val library: Library) : MediaLinkRepository
