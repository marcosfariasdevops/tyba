package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

/** The play queue; filled by #724. */
public interface QueueRepository

// why: an empty slot; the #724 slice that moves this domain off Library gives it methods that read library
@Suppress("UnusedPrivateProperty")
internal class RoomQueueRepository(private val library: Library) : QueueRepository
