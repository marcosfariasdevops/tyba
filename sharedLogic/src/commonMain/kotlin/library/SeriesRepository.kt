package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

/** Series and their entries; filled by #724. */
public interface SeriesRepository

// why: an empty slot; the #724 slice that moves this domain off Library gives it methods that read library
@Suppress("UnusedPrivateProperty")
internal class RoomSeriesRepository(private val library: Library) : SeriesRepository
