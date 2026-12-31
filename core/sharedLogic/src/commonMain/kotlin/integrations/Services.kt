package io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations

import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A service that knows which stretches of a video to skip (ADR 0005, ADR 0027). It sends nothing while the user has it off or when it cannot
 * know the item, and a failure counts as no segments, so playback never depends on it.
 */
public interface SegmentProvider {
    public suspend fun segments(item: PlayItem): List<Segment>
}

/** Counts of likes and dislikes; null fields are counts the service did not give. */
public data class Votes(val likes: Long?, val dislikes: Long?)

/** A service that counts a video's votes (ADR 0005, ADR 0027): null while the user has it off, for an item it cannot know and on any failure. */
public interface VoteProvider {
    public suspend fun votes(item: PlayItem): Votes?
}

private const val SERVICE_TIMEOUT_MILLIS = 10_000L

// why: user-triggered (a video playing); a service that is down, slow, refuses or answers with what does not parse only leaves its extra out
internal suspend fun <T : Any> askService(request: suspend () -> T?): T? = runCatchingExceptions { withTimeoutOrNull(SERVICE_TIMEOUT_MILLIS) { request() } }.getOrNull()
