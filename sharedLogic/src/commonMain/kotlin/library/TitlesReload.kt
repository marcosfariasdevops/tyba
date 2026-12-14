package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSourceOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.contentLanguageFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceTitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.titlesLanguagePick
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Gap between two background reloads of one source's works (docs/library.md). */
public const val TITLES_REST_GAP_MILLIS: Long = 5_000

/** Gap before a reload of a work on screen, after the source's last reload. */
public const val TITLES_SHOWN_GAP_MILLIS: Long = 1_000

/** When [source]'s titles language last changed on this device: text fetched before it is in the old language (docs/library.md); 0 = never. */
public fun titlesStaleBeforePref(source: String): Pref<Long> = Pref("device.content.titlesStaleBefore.$source", PrefScope.DEVICE, 0L, Long::toString) { v -> v.toLongOrNull()?.takeIf { it >= 0 } }

/** The `contentLanguage` [source] ran with when this device last looked; empty = not looked yet. */
public fun titlesSeenLanguagePref(source: String): Pref<String> = stringPref("device.content.titlesSeen.$source", PrefScope.DEVICE)

/**
 * The works whose titles predate a change of titles language, re-fetched by [reload] one at a time per source (docs/library.md). A source's next
 * reload waits [shownGapMillis] after its last when the work is on screen ([shown]), [restGapMillis] otherwise, and as long as [blockedFor]
 * says its rate limit holds calls back. Works on screen go before the rest; sources run side by side.
 */
internal class TitlesQueue(
    private val scope: CoroutineScope,
    private val now: () -> Long,
    private val blockedFor: (String) -> Long = { 0 },
    private val restGapMillis: Long = TITLES_REST_GAP_MILLIS,
    private val shownGapMillis: Long = TITLES_SHOWN_GAP_MILLIS,
    private val reload: suspend (SubKey) -> Unit,
) {
    private class Lane {
        val shown = LinkedHashSet<SubKey>()
        val rest = LinkedHashSet<SubKey>()
        val wake = Channel<Unit>(Channel.CONFLATED)
        var lastAt: Long? = null
        var job: Job? = null
    }

    private val lanes = HashMap<String, Lane>()

    /** Works waiting, on screen first, then the rest, per source in the order they will go. */
    fun pending(): List<SubKey> = synchronized(lanes) { lanes.values.flatMap { it.shown + it.rest } }

    /** Queues [keys] behind the works already waiting. */
    fun stale(keys: Collection<SubKey>) = synchronized(lanes) {
        for (k in keys) {
            val lane = lanes.getOrPut(k.source) { Lane() }
            if (k !in lane.shown) lane.rest.add(k)
            start(k.source, lane)
        }
    }

    /** Moves those of [keys] that wait ahead of the rest of their source, in the order given. */
    fun shown(keys: Collection<SubKey>) = synchronized(lanes) {
        for (k in keys) {
            val lane = lanes[k.source] ?: continue
            if (!lane.rest.remove(k)) continue
            lane.shown.add(k)
            lane.wake.trySend(Unit)
        }
    }

    private fun start(source: String, lane: Lane) {
        if (lane.job?.isActive == true) return
        lane.job = scope.launch { run(source, lane) }
    }

    private suspend fun run(source: String, lane: Lane) {
        while (true) {
            val (next, gap) = synchronized(lanes) {
                lane.shown.firstOrNull()?.let { it to shownGapMillis }
                    ?: lane.rest.firstOrNull()?.let { it to restGapMillis }
                    ?: run {
                        lane.job = null
                        return
                    }
            }
            val wait = maxOf(lane.lastAt?.let { it + gap - now() } ?: 0, blockedFor(source))
            if (wait > 0) {
                // why: a work coming on screen during a long wait goes on the shorter gap, so the wait starts over for it
                withTimeoutOrNull(wait) { lane.wake.receive() }
                continue
            }
            val taken = synchronized(lanes) { lane.shown.remove(next) || lane.rest.remove(next) }
            if (!taken) continue
            try {
                reload(next)
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                // why: a background pass must not fail its caller; the error log keeps the cause for the user to export
                CrashReports.error("titles-reload", e)
            }
            lane.lastAt = now()
        }
    }
}

/** The `contentLanguage` each installed source runs with now, by extension id, as [ExtensionRuntime][io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime] gets it. */
internal fun Library.titlesLanguages(): Flow<Map<String, String>> = combine(extensions.installed(), prefRows.filterNotNull()) { exts, rows ->
    val appTag = java.util.Locale.getDefault().toLanguageTag()
    exts.associate { e -> e.id to contentLanguageFor(titlesLanguagePick(rows.read(sourceTitlesLanguagePref(e.id)), rows.read(TitlesLanguagePref)), appTag) }
}.distinctUntilChanged()

/** Extension ids whose titles language just changed; screens that show their text load it again. */
public val Library.titlesChanged: SharedFlow<String> get() = titlesChanges.asSharedFlow()

internal fun newTitlesChanges(): MutableSharedFlow<String> = MutableSharedFlow(extraBufferCapacity = 64)

/** Watches the titles language of every source until the scope ends; [start] runs it. A change queues the source's works ([noteTitlesLanguage]). */
internal suspend fun Library.watchTitlesLanguage() {
    queueStaleTitles()
    titlesLanguages().collect { langs -> for ((source, lang) in langs) noteTitlesLanguage(source, lang) }
}

/**
 * Records that [source] runs with [language]. A change from the language seen before marks what is stored for [source] as stale
 * ([titlesStaleBeforePref]), tells [titlesChanged] and queues its subscriptions. The first look only records it: what is stored was fetched
 * with it as far as this device knows.
 */
internal suspend fun Library.noteTitlesLanguage(source: String, language: String) {
    val seen = prefValue(titlesSeenLanguagePref(source))
    if (seen == language) return
    set(titlesSeenLanguagePref(source), language)
    if (seen.isEmpty()) return
    set(titlesStaleBeforePref(source), clock())
    titlesChanges.tryEmit(source)
    queueStaleTitles(source)
}

/** Queues the subscriptions (of [source], or of every source) last refreshed before their source's titles language changed. */
internal suspend fun Library.queueStaleTitles(source: String? = null) {
    val subs = db.subscriptions().list().filter { source == null || it.source == source }
    val before = subs.map { it.source }.distinct().associateWith { prefValue(titlesStaleBeforePref(it)) }
    titlesQueue.stale(subs.filter { it.titlesStale(before.getValue(it.source)) }.map { it.key })
}

private fun Subscription.titlesStale(staleBefore: Long) = source != RSS_SOURCE && lastRefreshMillis?.let { it < staleBefore } == true

/** Moves the works on screen ahead of the rest of the reload (docs/library.md); those not waiting are left alone. */
public fun Library.titlesOnScreen(keys: Collection<SubKey>) {
    if (keys.isNotEmpty()) titlesQueue.shown(keys)
}

/** Whether a cache row of [sourceKey] written at [writtenAtMillis] is from before its titles language changed. */
internal suspend fun Library.titlesStale(sourceKey: String, writtenAtMillis: Long): Boolean {
    if (sourceKey.isEmpty()) return false
    return writtenAtMillis < prefValue(titlesStaleBeforePref(parseSourceKey(sourceKey).first))
}

/** One work of the reload: its uploads or latest section again, and a channel's header; a work refreshed since the change is skipped. */
internal suspend fun Library.reloadTitles(key: SubKey) {
    val sub = db.subscriptions().get(key.source, key.creatorId) ?: return
    if (!sub.titlesStale(prefValue(titlesStaleBeforePref(sub.source)))) return
    feed.refreshSubscription(sub.source, sub.creatorId)
    if (sub.kind == SubscriptionKind.CHANNEL && channels.supportsCreator(sub.source)) {
        val c = callSourceOrNull(sub.source) { it.creator(sub.creatorId) } ?: return
        write(CacheEntry.channelHeader(sub.source, sub.creatorId), c)
        storeDetails(sub.source, sub.creatorId, c)
    }
}
