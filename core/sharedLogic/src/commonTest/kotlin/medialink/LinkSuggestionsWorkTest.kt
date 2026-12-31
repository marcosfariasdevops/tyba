package io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink

import androidx.room.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feedWrites
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** What finding the suggested links costs (docs/library.md): the cheap refusals drop no pair, and a refresh round does not repeat the work. */
@OptIn(ExperimentalAtomicApi::class)
class LinkSuggestionsWorkTest {
    // why: the rules with no shortcut in them, for the shortcuts to be held against
    private fun plainNames(a: String, b: String): Boolean {
        val x = normalizeText(a)
        val y = normalizeText(b)
        if (x.isEmpty() || y.isEmpty()) return false
        val (short, long) = if (x.length <= y.length) x to y else y to x
        return x.replace(" ", "") == y.replace(" ", "") || (short.length >= 4 && long.startsWith("$short ")) || similarity(x, y) >= NAME_SIMILARITY
    }

    private fun plainTitles(a: String, b: String): Boolean {
        val x = normalizeText(a)
        val y = normalizeText(b)
        if (x.isEmpty() || y.isEmpty()) return false
        fun numbers(s: String) = Regex("\\d+").findAll(s).map { it.value }.toList()
        return x == y || (numbers(x) == numbers(y) && similarity(x, y) >= TITLE_SIMILARITY)
    }

    private fun Random.text(length: Int) = (1..length).map { LETTERS.random(this) }.joinToString("")

    /** Random names, most of them an earlier one with a few edits, more words or other spaces, so many pairs sit near the thresholds. */
    private fun Random.names(count: Int): List<String> {
        val out = mutableListOf(text(12))
        while (out.size < count) {
            val old = out.random(this)
            out += when (nextInt(6)) {
                0 -> text(nextInt(24))

                1 -> old + " " + text(nextInt(1, 9))

                2 -> old.replace(" ", "")

                3 -> old.uppercase() + "!"

                else -> (0..nextInt(5)).fold(old) { s, _ ->
                    val at = nextInt(s.length + 1)
                    s.take(at) + text(nextInt(2)) + s.drop(at + nextInt(2))
                }
            }
        }
        return out
    }

    private fun Random.follows(kind: SubscriptionKind) = names(60).mapIndexed { i, name -> Subscription(listOf("a", "b", "c").random(this), "c$i", name, kind = kind) }

    private fun pairsBy(follows: List<Subscription>, same: (Subscription, Subscription) -> Boolean) = follows.flatMapIndexed { i, a -> follows.drop(i + 1).filter { b -> same(a, b) }.map { b -> a to b } }

    @Test fun theCheapRefusalDropsNoPairOfChannels() {
        var found = 0
        repeat(150) { seed ->
            val follows = Random(seed).follows(SubscriptionKind.CHANNEL)
            val expected = pairsBy(follows) { a, b -> a.source != b.source && plainNames(a.name, b.name) }
            assertEquals(expected, nameCandidates(follows, MediaLinks.EMPTY, emptySet()), "seed $seed")
            found += expected.size
        }
        assertTrue(found > 1_000, "only $found pairs")
    }

    @Test fun theCheapRefusalDropsNoPairOfSeries() {
        var found = 0
        repeat(150) { seed ->
            val follows = Random(seed).follows(SubscriptionKind.SERIES)
            val expected = pairsBy(follows) { a, b -> plainTitles(a.name, b.name) }
            assertEquals(expected, seriesCandidates(follows, MediaLinks.EMPTY, emptySet()), "seed $seed")
            found += expected.size
        }
        assertTrue(found > 1_000, "only $found pairs")
    }

    /** SQLite that calls [onRead] for each read of one follow's newest items, which is what comparing two follows costs. */
    private class Reads(private val real: SQLiteDriver = BundledSQLiteDriver(), private val onRead: () -> Unit) : SQLiteDriver {
        override fun open(fileName: String): SQLiteConnection = Connection(real.open(fileName))

        private inner class Connection(private val real: SQLiteConnection) : SQLiteConnection by real {
            override fun prepare(sql: String): SQLiteStatement {
                val items = "FROM feed_items WHERE source = ? AND creatorId = ? ORDER BY" in sql
                return if (items) Statement(real.prepare(sql)) else real.prepare(sql)
            }
        }

        private inner class Statement(private val real: SQLiteStatement) : SQLiteStatement by real {
            private var started = false

            override fun step(): Boolean {
                if (!started) onRead()
                started = true
                return real.step()
            }

            override fun reset() {
                started = false
                real.reset()
            }
        }
    }

    // why: a parameter with the default, because detekt's InjectDispatcher flags Dispatchers.Default used in a body
    private fun graph(threads: CoroutineDispatcher = Dispatchers.Default, onRead: () -> Unit): TestGraph = testGraph(db = Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(Reads(onRead = onRead)).setQueryCoroutineContext(threads).build())

    private suspend fun TestGraph.follow(vararg follows: Subscription) {
        db.subscriptions().insertIgnore(follows.toList())
        feedWrites.store(
            follows.flatMap { s ->
                (1..3).map { i -> FeedItem(s.source, "${s.source}-${s.creatorId}-$i", s.creatorId, s.name, ContentType.VIDEO, "Talk number $i", "https://x/$i", durationSeconds = 600, publishedAtMillis = T0 + i * DAY) }
            },
        )
    }

    // why: the suggestions are found on the default dispatcher in real time, which the test's own clock would skip past
    private fun live(threads: CoroutineDispatcher = Dispatchers.Default, body: suspend CoroutineScope.() -> Unit) = runTest { withContext(threads) { withTimeout(60.seconds, body) } }

    private val a = Subscription("yt", "1", "Alice")
    private val b = Subscription("pt", "2", "alice")

    @Test fun aRefreshRoundDoesNotCompareAgain() = live {
        val reads = AtomicInt(0)
        val lib = graph { val _ = reads.incrementAndFetch() }
        lib.follow(a, b)
        val seen = Channel<List<LinkSuggestion>>(Channel.UNLIMITED)
        val watching = launch { lib.mediaLinkRepository.linkSuggestions().collect(seen::send) }
        val first = seen.receive()
        assertEquals(1, first.size)
        val before = reads.load()
        for (at in 1L..5L) {
            for (s in listOf(a, b)) lib.db.subscriptions().setRefreshed(s.source, s.creatorId, at, "no answer")
            delay(100.milliseconds)
        }
        assertEquals(before, reads.load())
        lib.mediaLinkRepository.dismissLinkSuggestion(first.single())
        assertEquals(emptyList(), seen.receive())
        watching.cancel()
    }

    @Test fun aNewNameIsComparedAtOnce() = live {
        val lib = graph {}
        lib.follow(a, b.copy(name = "Bob"))
        val seen = Channel<List<LinkSuggestion>>(Channel.UNLIMITED)
        val watching = launch { lib.mediaLinkRepository.linkSuggestions().collect(seen::send) }
        assertEquals(emptyList(), seen.receive())
        lib.db.subscriptions().upsert(b)
        assertEquals(setOf("Alice", "alice"), seen.receive().single().let { setOf(it.a.name, it.b.name) })
        watching.cancel()
    }

    private companion object {
        const val LETTERS = "aabcdeé 1 -2"
        const val DAY = 86_400_000L
        const val T0 = 1_700_000_000_000L
    }
}
