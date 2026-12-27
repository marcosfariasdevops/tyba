package io.gitlab.marcosfariasdev.tyba.sharedlogic.titles

import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Pacers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.contentLanguageFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.keptLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.otherLanguagesRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceTitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.titlesLanguagePick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.storeDetails
import io.gitlab.marcosfariasdev.tyba.sharedlogic.locale.deviceLanguageTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.stringPref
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
    private val lock = newLock()

    /** Works waiting, on screen first, then the rest, per source in the order they will go. */
    fun pending(): List<SubKey> = lock.withLock { lanes.values.flatMap { it.shown + it.rest } }

    /** Queues [keys] behind the works already waiting. */
    fun stale(keys: Collection<SubKey>) = lock.withLock {
        for (k in keys) {
            val lane = lanes.getOrPut(k.source) { Lane() }
            if (k !in lane.shown) lane.rest.add(k)
            start(k.source, lane)
        }
    }

    /** Moves those of [keys] that wait ahead of the rest of their source, in the order given. */
    fun shown(keys: Collection<SubKey>) = lock.withLock {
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
            val nextWork: Pair<SubKey, Long>? = lock.withLock {
                lane.shown.firstOrNull()?.let { it to shownGapMillis }
                    ?: lane.rest.firstOrNull()?.let { it to restGapMillis }
                    ?: run {
                        lane.job = null
                        null
                    }
            }
            val (next, gap) = nextWork ?: return
            val wait = maxOf(lane.lastAt?.let { it + gap - now() } ?: 0, blockedFor(source))
            if (wait > 0) {
                // why: a work coming on screen during a long wait goes on the shorter gap, so the wait starts over for it
                withTimeoutOrNull(wait) { lane.wake.receive() }
                continue
            }
            val taken = lock.withLock { lane.shown.remove(next) || lane.rest.remove(next) }
            if (!taken) continue
            runCatchingContained {
                reload(next)
            }.onFailure { e ->
                // why: a background pass must not fail its caller; the error log keeps the cause for the user to export
                CrashReports.error("titles-reload", e)
            }
            lane.lastAt = now()
        }
    }
}

/**
 * Reloads the subscriptions' text after a source's titles language changed (docs/library.md): it notes each source's language, marks what was
 * fetched before a change as stale, tells the screens ([changed]) and queues the works for [TitlesQueue].
 */
public class TitlesReload internal constructor(
    private val db: TybaDatabase,
    private val prefs: PrefStore,
    private val pacers: Pacers,
    private val extensions: ExtensionRepository,
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope]. */
    private val scope: CoroutineScope,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
    // why: lazy, since the source calls read this reload's stale marks, and the feed and the channels are built over the source calls
    feed: Lazy<FeedRepository>,
    channels: Lazy<ChannelRepository>,
    sourceCalls: Lazy<SourceCalls>,
) {
    private val feed: FeedRepository by feed
    private val channels: ChannelRepository by channels
    private val sourceCalls: SourceCalls by sourceCalls

    // why: one queue for the app's lifetime, so the gap between one source's reloads holds whichever screen asked (docs/library.md)
    private val queue: TitlesQueue by lazy { TitlesQueue(scope, clock, pacers::blockedFor) { reload(it) } }
    private val changes: MutableSharedFlow<String> = MutableSharedFlow(extraBufferCapacity = 64)

    /** Extension ids whose titles language just changed; screens that show their text load it again. */
    public val changed: SharedFlow<String> get() = changes.asSharedFlow()

    /**
     * The noted value of each installed source now, by extension id (ADR 0026): `<resolved rule>|<kept list comma-joined>`, where the rule is
     * what the runtime gets as `contentLanguage` and the kept list is [keptLanguagesFor]. A change of either pref or the list order changes it.
     */
    private fun languages(): Flow<Map<String, String>> = combine(extensions.installed(), prefs.prefRows.filterNotNull()) { exts, rows ->
        val appTag = deviceLanguageTag()
        val kept = keptLanguagesFor(rows.read(KeptLanguagesPref), appTag)
        val other = rows.read(OtherLanguagesPref)
        val legacy = rows.read(TitlesLanguagePref)
        exts.associate { e ->
            val pick = titlesLanguagePick(rows.read(sourceTitlesLanguagePref(e.id)), otherLanguagesRule(other, legacy))
            e.id to noted(contentLanguageFor(pick, appTag), kept)
        }
    }.distinctUntilChanged()

    /** Watches the titles language of every source until the scope ends; [start] runs it. A change queues the source's works ([noteLanguage]). */
    internal suspend fun watchLanguage() {
        queueStale()
        languages().collect { langs -> for ((source, lang) in langs) noteLanguage(source, lang) }
    }

    /**
     * Records that [source] runs with [language] (the `<resolved rule>|<kept list>` value from [languages]). A change from the value seen
     * before marks what is stored for [source] as stale ([titlesStaleBeforePref]), tells [changed] and queues its subscriptions. The first
     * look only records it: what is stored was fetched with it as far as this device knows. A value stored before the read list joined it
     * has no `|`; with the same rule it counts as seen, so an upgrade reloads nothing.
     */
    internal suspend fun noteLanguage(source: String, language: String) {
        val seen = prefs.prefValue(titlesSeenLanguagePref(source))
        if (seen == language) return
        prefs.set(titlesSeenLanguagePref(source), language)
        if (seen.isEmpty()) return
        // why: no source sends anything for the read list before it is set, so text fetched under the same rule is still right
        if ('|' !in seen && seen == language.substringBefore('|')) return
        prefs.set(titlesStaleBeforePref(source), clock())
        changes.tryEmit(source)
        queueStale(source)
    }

    private fun noted(rule: String, kept: List<String>): String = "$rule|${kept.joinToString(",")}"

    /** Queues the subscriptions (of [source], or of every source) last refreshed before their source's titles language changed. */
    private suspend fun queueStale(source: String? = null) {
        val subs = db.subscriptions().list().filter { source == null || it.source == source }
        val before = subs.map { it.source }.distinct().associateWith { prefs.prefValue(titlesStaleBeforePref(it)) }
        queue.stale(subs.filter { it.titlesStale(before.getValue(it.source)) }.map { it.key })
    }

    /** Moves the works on screen ahead of the rest of the reload (docs/library.md); those not waiting are left alone. */
    public fun onScreen(keys: Collection<SubKey>) {
        if (keys.isNotEmpty()) queue.shown(keys)
    }

    /** Whether a cache row of [sourceKey] written at [writtenAtMillis] is from before its titles language changed. */
    internal suspend fun stale(sourceKey: String, writtenAtMillis: Long): Boolean {
        if (sourceKey.isEmpty()) return false
        return writtenAtMillis < prefs.prefValue(titlesStaleBeforePref(parseSourceKey(sourceKey).first))
    }

    /** One work of the reload: its uploads or latest section again, and a channel's header; a work refreshed since the change is skipped. */
    internal suspend fun reload(key: SubKey) {
        val sub = db.subscriptions().get(key.source, key.creatorId) ?: return
        if (!sub.titlesStale(prefs.prefValue(titlesStaleBeforePref(sub.source)))) return
        feed.refreshSubscription(sub.source, sub.creatorId)
        if (sub.kind == SubscriptionKind.CHANNEL && channels.supportsCreator(sub.source)) {
            val c = sourceCalls.callSourceOrNull(sub.source) { it.creator(sub.creatorId) } ?: return
            sourceCalls.write(CacheEntry.channelHeader(sub.source, sub.creatorId), c)
            storeDetails(db, clock, sub.source, sub.creatorId, c)
        }
    }
}

private fun Subscription.titlesStale(staleBefore: Long) = source != RSS_SOURCE && lastRefreshMillis?.let { it < staleBefore } == true
