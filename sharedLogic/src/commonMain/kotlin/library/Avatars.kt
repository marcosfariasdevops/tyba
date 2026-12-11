package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.Creator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSourceOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

public const val AVATAR_CONCURRENCY: Int = 2

/** Pause between avatar calls to a source under heavy load. */
public const val HEAVY_AVATAR_PAUSE_MILLIS: Long = 2_000

/**
 * Fetches creator() for every subscription without an avatar or a stored description whose source supports it, at most [AVATAR_CONCURRENCY]
 * at a time; saves each avatar, description and tags as they arrive (descriptions and tags feed group rules, docs/library.md).
 * A source under heavy load waits for the refresh round, takes only channels refreshed without error, one call at a time with a pause.
 * A failing call sets the lastError of a subscription that had no avatar. Returns how many avatars were saved.
 */
public suspend fun Library.fetchMissingAvatars(): Int = coroutineScope {
    val gate = Semaphore(AVATAR_CONCURRENCY)
    db.subscriptions().missingDetails().groupBy { it.source }.filterKeys { supportsCreator(it) }
        .map { (source, found) -> async { avatarsOf(source, found, gate) } }.awaitAll().sum()
}

private suspend fun Library.avatarsOf(source: String, found: List<Subscription>, gate: Semaphore): Int = coroutineScope {
    val heavy = isHeavyLoad(source)
    if (heavy) updates.first { !it.running }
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

private suspend fun Library.fetchAvatar(rt: ExtensionRuntime, sub: Subscription): Boolean = try {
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
    rememberCreatorIds(source, c, creatorId)
}

/** Starts [fetchMissingAvatars] in [Library.scope] unless a run is already going; returns that run. */
public fun Library.fetchMissingAvatarsLater(): Job = synchronized(this) {
    avatarJob?.takeIf { it.isActive } ?: scope.launch {
        try {
            fetchMissingAvatars()
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // why: a background pass must not fail its caller; the error log keeps the cause for the user to export
            CrashReports.error("avatars", e)
            // a failed sweep must not crash the scope; the next run retries
        }
    }.also { avatarJob = it }
}

/**
 * Fetches the avatars of [onScreen] channels that have none and whose source is under heavy load (after an import the sweep
 * leaves them for later), one call at a time, each channel asked at most once per app run.
 */
public fun Library.fetchAvatarsOnScreen(onScreen: List<Subscription>): Job? {
    val wanted = onScreen.filter { it.avatar == null && it.source != RSS_SOURCE && avatarsAsked.add(it.key) }
    if (wanted.isEmpty()) return null
    return scope.launch {
        onScreenAvatars.withLock {
            for ((source, subs) in wanted.groupBy { it.source }) {
                if (!isHeavyLoad(source) || !supportsCreator(source)) {
                    subs.forEach { avatarsAsked.remove(it.key) }
                    continue
                }
                try {
                    callSourceOrNull(source) { rt -> for (sub in subs) fetchAvatar(rt, sub) }
                } catch (e: CancellationException) {
                    throw e
                } catch (ignored: Exception) {
                    // why: a source that cannot open now is asked again when the channels come back on screen
                    subs.forEach { avatarsAsked.remove(it.key) }
                }
            }
        }
    }
}
