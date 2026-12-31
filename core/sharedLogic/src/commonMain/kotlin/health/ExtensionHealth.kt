package io.gitlab.marcosfariasdev.tyba.sharedlogic.health

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Silent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SourceStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.CallCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChallengeKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HOUR_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.WatchTier
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.VideoWaits

/** How an extension is doing, most urgent first. */
public enum class HealthState {
    VERIFY,
    SIGN_IN,
    LIMITED,
    NOT_ANSWERING,
    FAILING,
    SLOW,
    WORKING,
    ;

    public val needsAttention: Boolean get() = this < SLOW
}

/** The calls of one hour. */
public data class HourCalls(val calls: Int, val refusals: Int)

/**
 * What this device saw of one source: its calls of the last 24 h ([hours], oldest first), the pace now, the last refresh ([stats]), the
 * channels followed from it and how long its videos may take.
 */
public data class ExtensionHealth(
    val source: String,
    val state: HealthState,
    val calls: CallCount,
    val hours: List<HourCalls>,
    val limit: RateLimit,
    val autoGapMillis: Long,
    val stats: SourceStats,
    val subscriptions: Int,
    val tiers: Map<WatchTier, Int>,
    val failedChannels: Int,
    val waits: VideoWaits,
    /** Whether this device can open a browser for it, at [challengeUrl]. */
    val browser: Boolean,
    val challengeUrl: String?,
)

/** The calls to one server, or to one path of it. */
public data class AddressCalls(val name: String, val calls: CallCount)

/** The calls to each server, the most asked first. */
public fun CallCount.hosts(): List<AddressCalls> = byName(addresses.entries.groupBy({ it.key.host }, { it.value }))

/** The calls to each path of [host], the most asked first. */
public fun CallCount.paths(host: String): List<AddressCalls> = byName(addresses.entries.filter { it.key.host == host }.groupBy({ it.key.path }, { it.value }))

private fun byName(groups: Map<String, List<CallCount>>): List<AddressCalls> = groups.map { (name, counts) -> AddressCalls(name, counts.fold(CallCount(), CallCount::plus)) }.sortedByDescending { it.calls.calls }

/** A source fails when more than a fifth of at least this many calls did. */
private const val FAILING_AFTER_CALLS = 10

internal fun healthState(challenge: ChallengeKind?, calls: CallCount, autoGapMillis: Long, stats: SourceStats, failedChannels: Int, waits: VideoWaits, now: Long): HealthState = when {
    challenge == ChallengeKind.VERIFY -> HealthState.VERIFY
    challenge == ChallengeKind.SIGN_IN -> HealthState.SIGN_IN
    (stats.retryAtMillis ?: 0) > now || (autoGapMillis > 0 && calls.refusals > 0) -> HealthState.LIMITED
    stats.silent == Silent.SOURCE -> HealthState.NOT_ANSWERING
    failedChannels > 0 || (calls.calls >= FAILING_AFTER_CALLS && calls.failures * 5 > calls.calls) -> HealthState.FAILING
    waits.slow -> HealthState.SLOW
    else -> HealthState.WORKING
}

/** The 24 hours that end with the one of [now], with [pending] counted in the last. */
internal fun hoursOf(stats: SourceStats, pending: CallCount, now: Long): List<HourCalls> {
    val current = now - now % HOUR_MILLIS
    val stored = stats.hours.associateBy { it.hour }
    return (23 downTo 0).map { back ->
        val hour = stored[current - back * HOUR_MILLIS]
        val extra = if (back == 0) pending else CallCount()
        HourCalls((hour?.calls ?: 0) + extra.calls, (hour?.refusals ?: 0) + extra.refusals)
    }
}
