package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.SavepointCounter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlacedEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.Copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.forCopy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackSeriesPref
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.runBlocking
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val WORKS = 60
private const val ENTRIES = 10
private const val NUMBERS = 6

private val HistoryEntry.at get() = EntryKey(source, itemId)

/** Marking entries of a work of several sources (ADR 0030) read and unread, many at once: what history holds after it, and what it reads for it. */
class WorkMarksTest {
    private var now = 1_000_000L

    private suspend fun join(db: TybaDatabase, series: List<WorkKey>, type: ContentType) = db.workSources().upsertAll(series.mapIndexed { i, s -> WorkSource(s.source, s.seriesId, series[0].source, series[0].seriesId, i, "Work", "u", null, type, 1, 1) })

    /** A work with three series, two of which can be of one source, and what the feed, history and the user's hand have of its entries. */
    private inner class Work(private val l: TestGraph, id: Int, private val random: Random) {
        val type = if (random.nextBoolean()) ContentType.VIDEO else ContentType.COMIC
        val series = listOf(WorkKey("a", "x$id"), WorkKey("b", "x$id"), WorkKey(if (random.nextInt(3) == 0) "a" else "c", "y$id"))
        val entries = series.flatMap { s -> (1..ENTRIES).map { EntryKey(s.source, "${s.source}${s.seriesId}.$it") to refIn(s) } }.toMap()

        private fun number() = (1 + random.nextInt(NUMBERS)).toDouble().takeIf { random.nextInt(12) > 0 }

        private fun season() = listOf(null, 1, 2).random(random)

        private fun refIn(s: WorkKey) = EntryRef(s.seriesId, "Work", "s", season(), number())

        fun item(key: EntryKey) = PlayItem(key.source, key.itemId, type, "Entry", "u", entries.getValue(key).seriesId, "Work", entry = entries.getValue(key))

        /** Stores the work; what the rules say of its history from then on. */
        suspend fun store(): Rules {
            val db = l.db
            join(db, series, type)
            val places = mutableListOf<PlacedEntry>()
            for (s in series) db.subscriptions().upsert(Subscription(s.source, s.seriesId, "Work", kind = SubscriptionKind.SERIES))
            for ((key, ref) in entries) {
                // why: history keeps the number an entry had when it was opened, and its source can number it anew since; a row can also hold no entry
                val then = if (random.nextInt(8) == 0) ref.copy(number = number()) else ref.takeIf { random.nextInt(20) > 0 }
                val row = HistoryEntry(
                    key.source, key.itemId, type, "Entry", "u", ref.seriesId, "Work", positionMillis = 5L * random.nextInt(5), durationMillis = 90L.takeIf { random.nextBoolean() },
                    lastWatchedAtMillis = 10L + random.nextInt(50), finished = random.nextBoolean(), entry = then,
                )
                if (random.nextInt(3) == 0) db.history().upsert(row)
                if (random.nextInt(3) == 0) db.feed().upsertAll(listOf(FeedItem(key.source, key.itemId, ref.seriesId, "Work", type, "Entry", "u", publishedAtMillis = random.nextLong(100), fetchedAtMillis = 5, entry = ref)))
                if (random.nextInt(12) == 0) places += PlacedEntry(key.source, key.itemId, ref.seriesId, season(), number(), 1)
            }
            db.entryPlaces().upsertAll(places)
            for (s in series) l.get<ListedEntries>().put(s, entries.filterKeys { it.source == s.source }.filterValues { it.seriesId == s.seriesId }.mapKeys { it.key.itemId })
            l.get<Copies>().rematchFollows(series.mapTo(HashSet()) { SubKey(it.source, it.seriesId) })
            val copies = entries.keys.associateWith { db.matches().copiesOf(it.source, it.itemId) }
            return Rules(history(), type == ContentType.VIDEO, places.associate { EntryKey(it.source, it.itemId) to EntryPlace(it.section, it.number) }, copies, l.thisDevice.idAndName())
        }

        suspend fun history(): Map<EntryKey, HistoryEntry> = l.db.history().list().associateBy { it.at }.filterKeys { it in entries }
    }

    /**
     * The rules of docs/library.md ("Sources of a work") for one entry at a time, over the whole history as the entry before left it: [rows] are what history
     * must hold. [copies] are the other sources' items for an entry in the feed.
     */
    private class Rules(history: Map<EntryKey, HistoryEntry>, private val video: Boolean, private val places: Map<EntryKey, EntryPlace>, private val copies: Map<EntryKey, List<FeedItem>>, private val device: Pair<String, String>) {
        val rows = history.toMutableMap()

        private fun placeOf(key: EntryKey, ref: EntryRef) = places[key] ?: EntryPlace(ref.section, ref.number)

        /** What history holds of the entry on the work's other series: the same number in the same season. */
        private fun same(key: EntryKey, ref: EntryRef): List<EntryKey> {
            val place = placeOf(key, ref)
            val number = place.number ?: return emptyList()
            val numbered = (rows - key).mapNotNull { (k, row) -> row.entry?.let { k to it } }.filter { (k, r) -> placeOf(k, r).number == number }
            val seasons = (numbered.map { (k, r) -> placeOf(k, r).section } + place.section).filterNotNull().toSet()
            // an entry that names no season is of the only one that has its number; an episode is of the first, unless a later one has it
            val unnamed = if (video) 1.takeIf { (seasons - 1).isEmpty() } else seasons.singleOrNull()
            fun seasonOf(p: EntryPlace) = p.section ?: unnamed
            return numbered.filter { (k, r) -> seasonOf(placeOf(k, r)) == seasonOf(place) && WorkKey(k.source, r.seriesId) != WorkKey(key.source, ref.seriesId) }.map { it.first }
        }

        fun read(item: PlayItem, atMillis: Long) {
            val key = EntryKey(item.source, item.itemId)
            val old = rows[key] ?: HistoryEntry(item.source, item.itemId, item.type, item.title, item.url, item.creatorId, item.creatorName, lastWatchedAtMillis = 0, entry = item.entry)
            val length = old.durationMillis ?: 0
            val row = old.copy(positionMillis = if (video || length == 0L) length else length - 1, lastWatchedAtMillis = atMillis, finished = true, deviceId = device.first, deviceName = device.second)
            rows[key] = row
            for (copy in copies.getValue(key)) {
                val there = EntryKey(copy.source, copy.itemId)
                val before = rows[there]
                rows[there] = when {
                    video && row.entry != null -> row.forCopy(copy)
                    before == null -> row.forCopy(copy).copy(positionMillis = 0)
                    else -> before.copy(finished = true)
                }
            }
            for (other in same(key, row.entry ?: return)) rows[other] = rows.getValue(other).copy(finished = true)
        }

        fun unread(key: EntryKey, listed: EntryRef) {
            val elsewhere = same(key, rows[key]?.entry ?: listed)
            rows -= key
            for (copy in copies.getValue(key)) EntryKey(copy.source, copy.itemId).let { there -> rows[there]?.let { rows[there] = it.copy(finished = false) } }
            for (other in elsewhere) rows[other] = rows.getValue(other).let { it.copy(finished = false, positionMillis = if (video) 0 else it.positionMillis) }
        }
    }

    @Test fun marksOfManyEntriesLeaveWhatMarkingEachInTurnWould() = runBlocking<Unit> {
        val l = testGraph(clock = { now })
        val random = Random(2257)
        repeat(WORKS) { id ->
            val work = Work(l, id, random)
            val rules = work.store()
            assertEquals(rules.rows.toMap(), work.history(), "work $id as stored")
            repeat(2) { round ->
                now += 1_000
                // why: entries of several sources, so that a selection holds copies of its own entries
                val read = work.entries.keys.shuffled(random).take(12)
                read.forEachIndexed { i, key -> rules.read(work.item(key), now + i) }
                l.history.markWatched(read.map(work::item))
                assertEquals(rules.rows.toMap(), work.history(), "work $id, ${work.type}, round $round: $read marked read")

                val source = work.series.random(random).source
                val unread = work.entries.keys.filter { it.source == source }.shuffled(random).take(7)
                for (key in unread) rules.unread(key, work.entries.getValue(key))
                l.history.markUnwatched(source, unread.map { it.itemId })
                assertEquals(rules.rows.toMap(), work.history(), "work $id, ${work.type}, round $round: $unread marked unread")
            }
        }
    }

    private val a = WorkKey("a", "x")
    private val b = WorkKey("b", "x")

    private fun chapter(source: String, n: Int) = PlayItem(source, "$source$n", ContentType.COMIC, "Ch $n", "u", "x", "Work", entry = EntryRef("x", "Work", null, null, n.toDouble()))

    private fun begun(source: String, n: Int) = chapter(source, n).let { HistoryEntry(source, it.itemId, it.type, it.title, it.url, it.creatorId, it.creatorName, positionMillis = 3, durationMillis = 20, lastWatchedAtMillis = 5, entry = it.entry) }

    @Test fun theMarksOfAWorkAreReadOnceForASelection() = runBlocking<Unit> {
        val reads = SavepointCounter("SELECT h.source, h.itemId, h.episode, h.title, h.finished FROM work_sources")
        val l = testGraph(db = reads.database())
        join(l.db, listOf(a, b), ContentType.COMIC)
        l.db.history().insertAll((1..5).map { begun("b", it) })
        l.prefs.set(TrackSeriesPref, false)
        // the rows read, and the end after them: five begun and the one just marked, then all ten once more to count the progress
        assertEquals((5 + 1 + 1) + (10 + 1), reads.count { l.history.markWatched((1..5).map { chapter("a", it) }) }.sum())
        assertTrue(l.db.history().list().all { it.finished })
        assertEquals(10 + 1, reads.count { l.history.markUnwatched("a", (1..5).map { "a$it" }) }.sum())
        assertEquals((1..5).map { "b$it" }.toSet(), l.db.history().list().filterNot { it.finished }.map { it.itemId }.toSet())
    }

    @Test fun aCopyThatTookAnotherNumberIsNoLongerOfItsOldOne() = runBlocking<Unit> {
        val l = testGraph()
        val db = l.db
        join(db, listOf(a, b), ContentType.VIDEO)
        fun ref(season: Int?, number: Int) = EntryRef("x", "Work", null, season, number.toDouble())
        fun fed(source: String, itemId: String) = FeedItem(source, itemId, "x", "Work", ContentType.VIDEO, itemId, "u", entry = ref(1, 5))
        fun begun(itemId: String, entry: EntryRef) = HistoryEntry("b", itemId, ContentType.VIDEO, itemId, "u", "x", "Work", positionMillis = 3, lastWatchedAtMillis = 5, entry = entry)
        fun episode(itemId: String, entry: EntryRef) = PlayItem("a", itemId, ContentType.VIDEO, itemId, "u", "x", "Work", entry = entry)
        for (s in listOf(a, b)) db.subscriptions().upsert(Subscription(s.source, s.seriesId, "Work", kind = SubscriptionKind.SERIES))
        db.feed().upsertAll(listOf(fed("a", "a5"), fed("b", "b5")))
        l.get<Copies>().rematchFollows(setOf(SubKey("a", "x")))
        // b5 was episode 3 of season 2 when it was begun, and is episode 5 of season 1 now
        db.history().insertAll(listOf(begun("b5", ref(2, 3)), begun("b3", ref(1, 3))))

        // the first episode has the marks read while b5 is still where it was
        l.history.markWatched(listOf(episode("a1", ref(1, 1)), episode("a5", ref(1, 5)), episode("a3", ref(null, 3))))

        assertEquals(ref(1, 5), db.history().get("b", "b5")?.entry)
        assertEquals(true, db.history().get("b", "b3")?.finished, "no later season has an episode 3 any more, so the one with no season is of the first")
    }

    /** [items] whose last one cannot be read. */
    private fun <T> breaking(items: List<T>): List<T> = object : AbstractList<T>() {
        override val size get() = items.size

        override fun get(index: Int): T = if (index == items.lastIndex) error("broken") else items[index]
    }

    @Test fun aSelectionThatFailsHalfwayChangesNothingOnAnySource() = runBlocking<Unit> {
        val l = testGraph()
        join(l.db, listOf(a, b), ContentType.COMIC)
        l.db.history().insertAll((1..3).map { begun("b", it) })
        val before = l.db.history().list()
        assertFailsWith<IllegalStateException> { l.history.markWatched(breaking((1..3).map { chapter("a", it) })) }
        assertEquals(before, l.db.history().list())

        l.history.markWatched((1..3).map { chapter("a", it) })
        val read = l.db.history().list()
        assertEquals(6, read.count { it.finished })
        assertFailsWith<IllegalStateException> { l.history.markUnwatched("a", breaking((1..3).map { "a$it" })) }
        assertEquals(read, l.db.history().list())
    }
}
