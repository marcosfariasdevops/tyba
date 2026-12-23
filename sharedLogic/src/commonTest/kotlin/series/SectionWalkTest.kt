package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SRC = "walk.ext"

// why: the last page points back at p2, so only a cursor guard ends the walk
private const val CYCLE_BUNDLE = """
const it = (n) => ({ id: "c" + n, type: "video", title: "C" + n, url: "https://example.org/c" + n });
globalThis.extension = {
  async series(id) { return { id, title: "Show", url: "https://example.org/sr", sections: [ { id: "s1", title: "Section 1", number: 1 } ] }; },
  async section(seriesId, sectionId, cursor) {
    if (cursor === "p2") return { items: [it(3)], nextCursor: "p3" };
    if (cursor === "p3") return { items: [it(4)], nextCursor: "p2" };
    return { items: [it(1), it(2)], nextCursor: "p2" };
  } };"""

// why: a section whose cursor never ends, so the page cap is the only stop
private const val ENDLESS_BUNDLE = """
globalThis.extension = {
  async series(id) { return { id, title: "Show", url: "https://example.org/sr", sections: [ { id: "s1", title: "Section 1", number: 1 } ] }; },
  async section(seriesId, sectionId, cursor) {
    const n = cursor ? Number(cursor) : 1;
    return { items: [{ id: "c" + n, type: "video", title: "C" + n, url: "https://example.org/c" + n }], nextCursor: String(n + 1) };
  } };"""

// why: only the first page of s1 can be had
private const val BROKEN_BUNDLE = """
globalThis.extension = {
  async series(id) { return { id, title: "Show", url: "https://example.org/sr", sections: [ { id: "s1", title: "Section 1", number: 1 } ] }; },
  async section(seriesId, sectionId, cursor) {
    if (cursor || sectionId !== "s1") throw new Error("offline");
    return { items: [{ id: "c1", type: "video", title: "C1", url: "https://example.org/c1" }], nextCursor: "2" };
  } };"""

private const val NO_SECTION_ID_BUNDLE = """
globalThis.extension = {
  async series(id) { return { id, title: "Show", url: "https://example.org/sr", sections: [ { id: "s1", title: "Section 1", number: 1 } ] }; },
  async section() {
    return { items: [
      { id: "a", type: "video", title: "A", url: "https://example.org/a", entry: { seriesId: "sr", seriesTitle: "Show", sectionId: "", section: 7, number: 1 } },
      { id: "b", type: "video", title: "B", url: "https://example.org/b", entry: { seriesId: "sr", seriesTitle: "Show", sectionId: "other", section: 8, number: 2 } },
      { id: "c", type: "video", title: "C", url: "https://example.org/c" },
    ] };
  } };"""

class SectionWalkTest {
    private val keys = Keys()
    private val ref = EntryRef("sr", "Show", "s1", 1)

    private fun graph(bundle: String): TestGraph {
        val l = TestGraph(
            testDatabase(),
            extensionHttp = HttpFetcher { HttpResponse(it.url, 200, emptyMap(), "{}") },
            scope = CoroutineScope(UnconfinedTestDispatcher()),
            clock = { 1_000_000L },
        )
        val mb = lenientJson.encodeToString(manifest())
        runBlocking {
            l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
            l.db.extensions().upsertInstalled(
                InstalledExtension(SRC, "https://repo.test/index.json", "Test", "1.0.0", mb, bundle, keys.sign(mb.encodeToByteArray(), bundle.encodeToByteArray())),
            )
        }
        return l
    }

    @Test fun toEndStopsAtACursorItAlreadyFollowed() = runBlocking<Unit> {
        val l = graph(CYCLE_BUNDLE)
        val walk = SectionWalk(l.seriesRepository, SRC, ref).toEnd()
        assertEquals(listOf("c1", "c2", "c3", "c4"), walk.items.map { it.id })
        assertNull(walk.cursor)
        l.scope.cancel()
    }

    @Test fun toEndStopsAtItsPageCap() = runBlocking<Unit> {
        val l = graph(ENDLESS_BUNDLE)
        val walk = SectionWalk(l.seriesRepository, SRC, ref).toEnd(maxPages = 3)
        assertEquals(listOf("c1", "c2", "c3"), walk.items.map { it.id })
        assertNotNull(walk.cursor)
        l.scope.cancel()
    }

    @Test fun theFirstPagesStopAtTheCapAndAtAPageThatFails() = runBlocking<Unit> {
        val endless = graph(ENDLESS_BUNDLE)
        assertEquals(listOf("c1", "c2", "c3", "c4", "c5"), SectionWalk(endless.seriesRepository, SRC, ref).firstPages("c1").items.map { it.id })
        endless.scope.cancel()
        val broken = graph(BROKEN_BUNDLE)
        assertEquals(listOf("c1"), SectionWalk(broken.seriesRepository, SRC, ref).firstPages("c1").items.map { it.id })
        assertFails { SectionWalk(broken.seriesRepository, SRC, ref.copy(sectionId = "gone")).firstPages("c1") }
        broken.scope.cancel()
    }

    @Test fun moreStopsAtACursorItAlreadyFollowed() = runBlocking<Unit> {
        val l = graph(CYCLE_BUNDLE)
        var walk = SectionWalk(l.seriesRepository, SRC, ref).load()
        var steps = 0
        while (walk.cursor != null) {
            assertTrue(++steps <= 10, "the walk did not end")
            walk = walk.more()
        }
        assertEquals(listOf("c1", "c2", "c3", "c4"), walk.items.map { it.id })
        l.scope.cancel()
    }

    @Test fun allChaptersStopsAtACycle() = runBlocking<Unit> {
        val l = graph(CYCLE_BUNDLE)
        val one = Series("sr", "Show", "u", sections = listOf(Section("s1", "S1", 1)))
        assertEquals(listOf("c1", "c2", "c3", "c4"), l.seriesRepository.allChapters(SRC, one).map { it.id })
        l.scope.cancel()
    }

    @Test fun nextWalksPastAPageAndStopsAtTheCycle() = runBlocking<Unit> {
        val l = graph(CYCLE_BUNDLE)
        assertNull(l.seriesRepository.nextEntry(SRC, ref, "c4"))
        assertEquals("c3", l.seriesRepository.nextEntry(SRC, ref, "c2")?.id)
        l.scope.cancel()
    }

    @Test fun anEntryWithoutSectionIdGetsTheWalksSection() = runBlocking<Unit> {
        val l = graph(NO_SECTION_ID_BUNDLE)
        val items = SectionWalk(l.seriesRepository, SRC, ref).load().items.associateBy { it.id }
        val a = items.getValue("a").entry!!
        assertEquals("s1", a.sectionId)
        assertEquals(7, a.section)
        assertEquals(1.0, a.number)
        assertEquals("other", items.getValue("b").entry!!.sectionId)
        assertEquals(ref, items.getValue("c").entry)
        l.scope.cancel()
    }
}
