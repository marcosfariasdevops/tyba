package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Part
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.WalkUnfinishedException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun item(id: String) = PlayItem("s", id, ContentType.VIDEO, id, "u")

private fun row(i: Int, id: String, current: Boolean = false) = QueueEntry(position = i, source = "s", itemId = id, type = ContentType.VIDEO, title = id, url = "u", current = current)

private fun listItem(id: String) = Item(id, ContentType.VIDEO, id, "u")

/** The queue's pointer rules of Queue.kt over a plain list. */
private class ListSource(var rows: List<QueueEntry> = emptyList(), var next: PlayItem? = null, var previous: PlayItem? = null) : NavigationSource {
    var entryCalls = 0
    override val queue = MutableStateFlow(rows)

    override suspend fun advanceQueue(): PlayItem? {
        val at = rows.indexOfFirst { it.current }
        val target = rows.getOrNull(at + 1) ?: return null
        rows = rows.map { it.copy(current = it === target) }
        return item(target.itemId)
    }

    override suspend fun retreatQueue(playing: PlayItem): PlayItem? {
        val at = rows.indexOfFirst { it.current }
        if (at < 0 || rows[at].itemId != playing.itemId) return null
        val prev = rows.getOrNull(at - 1)
        rows = rows.map { it.copy(current = it === prev) }
        return prev?.let { item(it.itemId) }
    }

    override suspend fun nextEntry(np: NowPlaying) = next.also { entryCalls++ }
    override suspend fun previousEntry(np: NowPlaying) = previous.also { entryCalls++ }
    override suspend fun entries(item: PlayItem, ref: EntryRef): EntriesPage? = null
    override suspend fun moreEntries(np: NowPlaying, ref: EntryRef): EntriesPage? = null
}

private fun parts(index: Int, count: Int) = NowPlaying(item("v"), loading = false, detail = Detail(listItem("v"), parts = (1..count).map { Part("p$it", "$it") }), partIndex = index)

private fun entries(playing: String, ids: List<String>, section: Int = 1, last: Boolean = false) = NowPlaying(item(playing), loading = false, entryRef = EntryRef("sr", "Show", "s$section", section), entries = ids.map(::listItem), lastEntry = last)

class NavigationTest {
    private class Case(
        val name: String,
        val np: NowPlaying?,
        val rows: List<QueueEntry> = emptyList(),
        val played: List<PlayItem> = emptyList(),
        val nextEntry: Boolean = false,
        val previousEntry: Boolean = false,
        val expected: Pair<Boolean, Boolean>,
    )

    private val cases = listOf(
        Case("nothing, empty queue", null, expected = false to false),
        Case("nothing, one up next", null, rows = listOf(row(0, "q")), expected = false to true),
        Case("part 1 of 3", parts(0, 3), expected = false to true),
        Case("last part of 3", parts(2, 3), expected = true to false),
        Case("entries not loaded", entries("e1", emptyList()), expected = false to false),
        Case("second of two, last", entries("e2", listOf("e1", "e2"), last = true), previousEntry = true, expected = true to false),
        Case("first of two, not last", entries("e1", listOf("e1", "e2")), nextEntry = true, expected = false to true),
        Case("first loaded of section 2", entries("e1", listOf("e1", "e2"), section = 2, last = true), previousEntry = true, expected = true to false),
        Case("pointer on the playing row at 1", NowPlaying(item("b"), loading = false), rows = listOf(row(0, "a"), row(1, "b", current = true)), expected = true to false),
        Case("pointer at 1 on another item", NowPlaying(item("x"), loading = false), rows = listOf(row(0, "a"), row(1, "b", current = true)), expected = false to false),
        Case("back-stack holds one", NowPlaying(item("x"), loading = false), played = listOf(item("old")), expected = true to false),
    )

    private fun navigationOf(c: Case): Pair<Navigation, ListSource> {
        val source = ListSource(
            c.rows,
            next = if (c.nextEntry) item("next") else null,
            previous = if (c.previousEntry) item("prev") else null,
        )
        val nav = Navigation(source)
        nav.queueChanged(c.rows)
        c.played.forEach(nav::left)
        return nav to source
    }

    @Test fun buttonsTable() {
        for (c in cases) assertEquals(c.expected, navigationOf(c).first.buttons(c.np), c.name)
    }

    @Test fun buttonsAgreeWithBehaviour() = runBlocking {
        for (c in cases) {
            val next = navigationOf(c).first.let { it.nextPart(c.np) != null || it.nextItem { c.np } != null }
            assertEquals(navigationOf(c).first.buttons(c.np).second, next, "${c.name} next")
            val np = c.np ?: continue
            val nav = navigationOf(c).first
            val previous = nav.previousPart(np) != null || navigationOf(c).first.previousItem(np.item) { np } != null
            assertEquals(nav.buttons(np).first, previous, "${c.name} previous")
        }
    }

    @Test fun partsComeFirst() {
        val nav = Navigation(ListSource(listOf(row(0, "a", current = true), row(1, "b"))))
        nav.queueChanged(nav.source.let { (it as ListSource).rows })
        assertEquals(1, nav.nextPart(parts(0, 2)))
    }

    @Test fun theQueueWinsOverTheNextEntry() = runBlocking {
        val source = ListSource(listOf(row(0, "a", current = true), row(1, "q")), next = item("next"))
        val nav = Navigation(source)
        assertEquals("q", nav.nextItem { entries("a", listOf("a", "b")) }?.itemId)
        assertEquals(0, source.entryCalls)
    }

    @Test fun theQueueIsAskedEvenWhenTheCachedListIsEmpty() = runBlocking {
        val source = ListSource(listOf(row(0, "a", current = true), row(1, "q")))
        val nav = Navigation(source)
        nav.queueChanged(emptyList())
        assertEquals("q", nav.nextItem { null }?.itemId)
    }

    @Test fun noEntryIsAskedWhenTheEntryIsNotLoadedOrLast() = runBlocking {
        val source = ListSource(next = item("next"))
        val nav = Navigation(source)
        assertNull(nav.nextItem { entries("e1", emptyList()) })
        assertNull(nav.nextItem { entries("e2", listOf("e1", "e2"), last = true) })
        assertEquals(0, source.entryCalls)
    }

    @Test fun previousGoesQueueThenEntryThenBackStack() = runBlocking {
        val source = ListSource(listOf(row(0, "a"), row(1, "b", current = true)), previous = item("prev"))
        val nav = Navigation(source)
        nav.left(item("old"))
        assertEquals("a", nav.previousItem(item("b")) { entries("b", listOf("b")) }?.itemId)
        source.rows = emptyList()
        assertEquals("prev", nav.previousItem(item("e2")) { entries("e2", listOf("e1", "e2")) }?.itemId)
        source.previous = null
        assertEquals("old", nav.previousItem(item("e1")) { entries("e1", listOf("e1")) }?.itemId)
        assertNull(nav.previousItem(item("e1")) { entries("e1", listOf("e1")) })
    }

    @Test fun entriesThatFailedAreAskedForAgainAndAreNotTheEnd() = runBlocking {
        val source = ListSource(next = item("next"), previous = item("prev"))
        val nav = Navigation(source)
        val failed = entries("e1", emptyList()).copy(entriesFailed = true)
        assertEquals(true to true, nav.buttons(failed))
        assertFailsWith<WalkUnfinishedException> { nav.nextItem { failed } }
        assertFailsWith<WalkUnfinishedException> { nav.previousItem(failed.item) { failed } }
        assertEquals(0, source.entryCalls)
        nav.left(item("old"))
        assertEquals("old", nav.previousItem(failed.item) { failed }?.itemId, "there is somewhere to go back to")
        assertEquals("next", nav.nextItem { entries("e1", listOf("e1", "e2")) }?.itemId)
    }

    @Test fun theBackStackKeepsTheNewestFifty() = runBlocking {
        val nav = Navigation(ListSource())
        val np = NowPlaying(item("x"), loading = false)
        (1..51).forEach { nav.left(item("i$it")) }
        for (n in 51 downTo 2) assertEquals("i$n", nav.previousItem(np.item) { np }?.itemId)
        assertNull(nav.previousItem(np.item) { np })
    }

    @Test fun restartAfterFiveSeconds() {
        val nav = Navigation(ListSource())
        assertTrue(nav.restarts(5_001))
        assertFalse(nav.restarts(5_000))
    }
}
