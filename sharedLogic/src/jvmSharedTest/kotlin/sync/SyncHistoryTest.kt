package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.fail

// why: fixed, so CI plays the same histories every time; TYBA_SYNC_SEEDS=first and TYBA_SYNC_SECONDS=n play new ones from there for n seconds
private val CI_SEEDS = 1L..40L

/** Runs [history] and returns what went wrong, or null. */
private fun failureOf(history: SyncHistory): Throwable? = runCatching {
    runTest {
        val fleet = SyncFleet(this, history)
        try {
            fleet.play()
        } finally {
            fleet.close()
        }
    }
}.exceptionOrNull()

// why: the first word says what kind of failure it is, so shrinking does not wander off to another one
private fun Throwable.kind() = message.orEmpty().substringBefore(':')

/** Drops every run of steps, then of the steps inside a sync, whose history still fails the same way without them. */
private fun shrink(history: SyncHistory, kind: String): SyncHistory {
    var best = history
    fun fails(steps: List<Step>) = failureOf(best.copy(steps = steps))?.kind() == kind
    var size = best.steps.size / 2
    while (size > 0) {
        var at = 0
        while (at < best.steps.size) {
            val fewer = best.steps.take(at) + best.steps.drop(at + size)
            if (fails(fewer)) best = best.copy(steps = fewer) else at += size
        }
        size /= 2
    }
    for (i in best.steps.indices) {
        val sync = best.steps[i] as? Step.Sync ?: continue
        val simpler = sync.meanwhile.indices.map { sync.copy(meanwhile = sync.meanwhile - sync.meanwhile[it]) } + Step.Sync(sync.from, sync.to)
        val kept = simpler.firstOrNull { s -> fails(best.steps.mapIndexed { j, old -> if (j == i) s else old }) } ?: continue
        best = best.copy(steps = best.steps.mapIndexed { j, old -> if (j == i) kept else old })
    }
    return best
}

/**
 * Random histories on two and three devices over real sync sessions (docs/sync.md). After the last syncs every device holds the same
 * rows of every synced table, nothing added and not deleted is gone, nothing deleted is back, no row lacks its parent, and nothing
 * more is sent. See [SyncModel] for what is expected and [Step] for what a history does.
 */
class SyncHistoryTest {
    @Test fun randomHistoriesEndWithTheSameRowsAndLoseNothing() {
        val first = System.getenv("TYBA_SYNC_SEEDS")?.toLong()
        val millis = System.getenv("TYBA_SYNC_SECONDS")?.toLong()?.times(1_000)
        val started = System.currentTimeMillis()
        val cut = started + (millis ?: 60_000)
        val seeds = if (first == null) CI_SEEDS.asSequence() else generateSequence(first) { it + 1 }.takeWhile { System.currentTimeMillis() < cut }
        var played = 0
        for (seed in seeds) {
            val history = historyOf(seed)
            val failure = failureOf(history)
            if (failure != null) {
                val small = shrink(history, failure.kind())
                fail("seed $seed: ${failureOf(small)?.message}\n$small\n(unshrunk: ${failure.message})", failure)
            }
            played++
        }
        println("$played histories, from seed ${first ?: CI_SEEDS.first}, in ${System.currentTimeMillis() - started} ms")
    }
}
