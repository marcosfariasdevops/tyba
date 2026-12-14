package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

/** Bookmarks; filled by #724. */
public interface BookmarkRepository

// why: an empty slot; the #724 slice that moves this domain off Library gives it methods that read library
@Suppress("UnusedPrivateProperty")
internal class RoomBookmarkRepository(private val library: Library) : BookmarkRepository
