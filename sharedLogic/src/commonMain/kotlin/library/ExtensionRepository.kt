package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

/** Extensions, their repos and trust; filled by #724. */
public interface ExtensionRepository

// why: an empty slot; the #724 slice that moves this domain off Library gives it methods that read library
@Suppress("UnusedPrivateProperty")
internal class RoomExtensionRepository(private val library: Library) : ExtensionRepository
