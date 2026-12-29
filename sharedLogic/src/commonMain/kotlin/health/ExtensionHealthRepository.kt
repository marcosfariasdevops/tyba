package io.gitlab.marcosfariasdev.tyba.sharedlogic.health

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.last24h
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.sourceStatsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Pacers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.rateLimitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.failed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.videoWaits
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.SourceOverview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The health of every installed extension and of every source something is followed from, the ones that need attention first. */
public class ExtensionHealthRepository(
    private val feed: FeedRepository,
    private val extensions: ExtensionRepository,
    private val db: TybaDatabase,
    private val prefs: PrefStore,
    private val pacers: Pacers,
    private val clock: () -> Long,
) {
    public fun health(): Flow<List<ExtensionHealth>> = combine(feed.updateOverview(), extensions.installed(), db.subscriptions().observe(), pacers.changes) { overview, installed, subs, _ ->
        Triple(overview, installed.map { it.id }, subs)
    }.conflate().map { (overview, installed, subs) -> healthOf(overview, installed, subs) }.distinctUntilChanged()

    /** Forgets what [source] asked for in a browser, once the person did it. */
    public fun verified(source: String): Unit = pacers.challenged(source, null)

    private suspend fun healthOf(overview: List<SourceOverview>, installed: List<String>, subs: List<Subscription>): List<ExtensionHealth> {
        val followed = overview.associateBy { it.source }
        val failed = subs.filter { it.failed }.groupingBy { it.source }.eachCount()
        val now = clock()
        return (installed + followed.keys).distinct().map { source ->
            val line = followed[source]
            val stats = prefs.prefValue(sourceStatsPref(source))
            val pending = pacers.pending(source)
            val calls = stats.last24h(now) + pending
            val gap = pacers.autoGap(source)
            val waits = prefs.videoWaits(source)
            val failedChannels = failed[source] ?: 0
            ExtensionHealth(
                source,
                healthState(pacers.challenge(source), calls, gap, stats, failedChannels, waits, now),
                calls,
                hoursOf(stats, pending, now),
                if (source == RSS_SOURCE) RateLimit.Off else prefs.prefValue(rateLimitPref(source)),
                gap,
                stats,
                line?.subscriptions ?: 0,
                line?.tiers.orEmpty(),
                failedChannels,
                waits,
            )
        }.sortedWith(compareBy<ExtensionHealth> { it.state }.thenByDescending { it.subscriptions })
    }
}
