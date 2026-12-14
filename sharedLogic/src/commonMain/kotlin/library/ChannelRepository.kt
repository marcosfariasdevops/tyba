package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

/** Channels and their pages; filled by #724. */
public interface ChannelRepository

// why: an empty slot; the #724 slice that moves this domain off Library gives it methods that read library
@Suppress("UnusedPrivateProperty")
internal class RoomChannelRepository(private val library: Library) : ChannelRepository
