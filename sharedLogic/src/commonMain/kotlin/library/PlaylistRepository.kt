package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

/** Playlists; filled by #724. */
public interface PlaylistRepository

// why: an empty slot; the #724 slice that moves this domain off Library gives it methods that read library
@Suppress("UnusedPrivateProperty")
internal class RoomPlaylistRepository(private val library: Library) : PlaylistRepository
