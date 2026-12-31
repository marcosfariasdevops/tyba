package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService

/** The lists of a signed-in tracker account as an import (docs/backup.md): read once, when the user asks, and never kept in step (ADR 0005). */
public interface TrackerLists {
    /**
     * Reads the lists of the account of [service] and writes nothing there or here; [ForeignImports.apply] brings them in. [onRead] gets how many works
     * of a kind were read so far, the series first, on any thread. Never throws for what the service answers.
     */
    public suspend fun read(service: TrackerService, onRead: (ForeignKind, Int) -> Unit = { _, _ -> }): ReadLists
}

/** What came of [TrackerLists.read]. */
public sealed interface ReadLists {
    /** Read, and waiting for the user's picks. */
    public data class Ready(val preview: ForeignPreview) : ReadLists

    /** Nobody is signed in, or the service refused the sign-in and wants a new one. */
    public data object SignedOut : ReadLists

    /** The service could not be asked; [reason] is shown to the user. */
    public data class Failed(val reason: String) : ReadLists
}
