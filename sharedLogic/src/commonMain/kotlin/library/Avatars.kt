package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.Creator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSourceOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

public const val AVATAR_CONCURRENCY: Int = 2

/** Pause between avatar calls to a source under heavy load. */
public const val HEAVY_AVATAR_PAUSE_MILLIS: Long = 2_000

/** One source's share of [FeedRepository.fetchMissingAvatars]: its workers take [found] (or, under heavy load, the channels refreshed without error) from one queue. */
internal suspend fun Library.avatarsOf(source: String, found: List<Subscription>, gate: Semaphore): Int = coroutineScope {
    val heavy = isHeavyLoad(source)
    if (heavy) feed.updates.first { !it.running }
    val subs = if (heavy) db.subscriptions().missingDetails().filter { it.source == source && it.lastRefreshMillis != null && !it.failed } else found
    val queue = Channel<Subscription>(Channel.UNLIMITED).also { q ->
        subs.forEach { q.trySend(it) }
        q.close()
    }
    val workers = if (heavy) 1 else minOf(AVATAR_CONCURRENCY, subs.size)
    List(workers) {
        async {
            // runtimes are per worker: QuickJS is not shared between coroutines
            try {
                callSourceOrNull(source) { rt ->
                    var saved = 0
                    for (sub in queue) {
                        if (gate.withPermit { fetchAvatar(rt, sub) }) saved++
                        if (heavy) delay(HEAVY_AVATAR_PAUSE_MILLIS)
                    }
                    saved
                } ?: 0
            } catch (e: CancellationException) {
                throw e
            } catch (ignored: Exception) {
                0
            }
        }
    }.awaitAll().sum()
}

/** Fetches and stores [sub]'s details and, when it has none, its avatar; true when an avatar was saved. */
internal suspend fun Library.fetchAvatar(rt: ExtensionRuntime, sub: Subscription): Boolean = try {
    val c = rt.creator(sub.creatorId)
    storeDetails(sub.source, sub.creatorId, c)
    val avatar = c.avatar
    if (sub.avatar == null && !avatar.isNullOrBlank()) {
        db.subscriptions().setAvatar(sub.source, sub.creatorId, avatar)
        true
    } else {
        false
    }
} catch (e: CancellationException) {
    throw e
} catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
    // why: a channel that has its avatar only lacked a description; its refresh says whether it is healthy
    if (sub.avatar == null) db.subscriptions().setError(sub.source, sub.creatorId, e.errorText())
    false
}

/** Saves the description and tags of [c] on the subscription, if there is one (docs/library.md), and the external ids it gives (ADR 0006). */
internal suspend fun Library.storeDetails(source: String, creatorId: String, c: Creator) {
    db.subscriptions().setDetails(source, creatorId, c.description.orEmpty(), tagsText(c.tags))
    db.rememberCreatorIds(clock, source, c, creatorId)
}
