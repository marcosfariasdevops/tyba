package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

/** Tracking statuses, scores and tags; filled by #724. */
public interface TrackingRepository

// why: an empty slot; the #724 slice that moves this domain off Library gives it methods that read library
@Suppress("UnusedPrivateProperty")
internal class RoomTrackingRepository(private val library: Library) : TrackingRepository
