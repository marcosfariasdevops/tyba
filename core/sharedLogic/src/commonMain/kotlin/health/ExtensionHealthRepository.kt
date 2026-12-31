package io.gitlab.marcosfariasdev.tyba.sharedlogic.health

import kotlinx.coroutines.flow.Flow

/** The health of every installed extension and of every source something is followed from, the ones that need attention first. */
public interface ExtensionHealthRepository {
    public fun health(): Flow<List<ExtensionHealth>>

    /** Forgets what [source] asked for in a browser, once the person did it. */
    public fun verified(source: String)
}
