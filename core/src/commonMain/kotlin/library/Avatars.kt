package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.callSourceOrNull
import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

public const val AVATAR_CONCURRENCY: Int = 2

/** Fetches creator() for every subscription without an avatar whose source supports it, at most [AVATAR_CONCURRENCY] at a time; saves each avatar as it arrives. A failing call sets that subscription's lastError. Returns how many avatars were saved. */
public suspend fun Library.fetchMissingAvatars(): Int = coroutineScope {
    val gate = Semaphore(AVATAR_CONCURRENCY)
    val dao = db.subscriptions()
    dao.missingAvatars().groupBy { it.source }.filterKeys { supportsCreator(it) }.map { (source, subs) ->
        val queue = Channel<Subscription>(Channel.UNLIMITED).also { q -> subs.forEach { q.trySend(it) }; q.close() }
        List(minOf(AVATAR_CONCURRENCY, subs.size)) {
            async {
                // runtimes are per worker: QuickJS is not shared between coroutines
                try {
                  callSourceOrNull(source) { rt ->
                    var saved = 0
                    for (sub in queue) {
                        try {
                            val avatar = gate.withPermit { rt.creator(sub.creatorId) }.avatar
                            if (!avatar.isNullOrBlank()) { dao.setAvatar(source, sub.creatorId, avatar); saved++ }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            dao.setError(source, sub.creatorId, e.errorText())
                        }
                    }
                    saved
                  } ?: 0
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    0
                }
            }
        }
    }.flatten().awaitAll().sum()
}

/** Starts [fetchMissingAvatars] in [Library.scope] unless a run is already going; returns that run. */
public fun Library.fetchMissingAvatarsLater(): Job = synchronized(this) {
    avatarJob?.takeIf { it.isActive } ?: scope.launch {
        try {
            fetchMissingAvatars()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // a failed sweep must not crash the scope; the next run retries
        }
    }.also { avatarJob = it }
}
