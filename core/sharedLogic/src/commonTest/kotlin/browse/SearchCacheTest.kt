package io.gitlab.marcosfariasdev.tyba.sharedlogic.browse

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private fun item(id: String) = """{ id: "$id", type: "video", title: "$id", url: "https://e/$id" }"""
private val A = """globalThis.extension = { async search(q, cursor) {
  return cursor === "p2" ? { items: [${item("a3")}] } : { items: [${item("a0")}, ${item("a1")}], nextCursor: "p2" }; } };"""
private val B = """globalThis.extension = { async search(q, cursor) { return { items: [${item("b0")}] }; } };"""
private val SHORT_FIRST = """globalThis.extension = { async search(q, cursor) {
  return cursor === "n" ? { items: [${item("a1")}] } : { items: [${item("a0")}], nextCursor: "n" }; } };"""
private val LONG_FIRST = """globalThis.extension = { async search(q, cursor) {
  return cursor === "n" ? { items: [${item("b2")}] } : { items: [${item("b0")}, ${item("b1")}], nextCursor: "n" }; } };"""
private val C = """globalThis.extension = { async search(q, cursor) { return { items: [${item("c0")}] }; } };"""
private val VIDEO = """globalThis.extension = { async search(q, cursor) { return { items: [${item("s")}] }; } };"""
private val MUSIC = """globalThis.extension = { async search(q, cursor) { return { items: [{ id: "s", type: "music", title: "s", url: "https://m/s" }] }; } };"""

class SearchCacheTest {
    private suspend fun graph(vararg exts: Pair<String, String>, idSpace: String? = null): TestGraph {
        val keys = Keys()
        val l = testGraph()
        l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
        for ((id, bundle) in exts) {
            val mb = lenientJson.encodeToString(manifest().copy(id = id, idSpace = idSpace))
            l.db.extensions().upsertInstalled(
                InstalledExtension(id, "https://repo.test/index.json", "Test", "1.0.0", mb, bundle, keys.sign(mb.encodeToByteArray(), bundle.encodeToByteArray())),
            )
        }
        return l
    }

    @Test fun servesFromCacheUntilTtl() = runBlocking<Unit> {
        val l = graph("a.ext" to A, "b.ext" to B)
        var t = 0L
        val cache = SearchCache({ t })
        val first = l.browse.searchScoped(cache, "q", listOf("a.ext", "b.ext"))
        assertEquals(listOf("a0", "b0", "a1"), first.items.map { it.item.id })
        l.extensions.uninstall("b.ext")
        val second = l.browse.searchScoped(cache, "q", listOf("a.ext", "b.ext"))
        assertEquals(first.items, second.items)
        assertEquals(emptyMap(), second.failed)
        t = SEARCH_CACHE_TTL_MILLIS
        assertTrue("b.ext" in l.browse.searchScoped(cache, "q", listOf("a.ext", "b.ext")).failed)
    }

    @Test fun fetchesOnlyNewSources() = runBlocking<Unit> {
        val l = graph("a.ext" to A, "b.ext" to B, "c.ext" to C)
        val cache = SearchCache({ 0L })
        l.browse.searchScoped(cache, "q", listOf("a.ext", "b.ext"))
        l.extensions.uninstall("a.ext")
        l.extensions.uninstall("b.ext")
        val page = l.browse.searchScoped(cache, "q", listOf("a.ext", "b.ext", "c.ext"))
        assertEquals(emptyMap(), page.failed)
        assertEquals(listOf("a0", "b0", "c0", "a1"), page.items.map { it.item.id })
    }

    @Test fun moreAppendsAndKeepsOthers() = runBlocking<Unit> {
        val l = graph("a.ext" to A, "b.ext" to B)
        val cache = SearchCache({ 0L })
        val first = l.browse.searchScoped(cache, "q", listOf("a.ext", "b.ext"))
        assertEquals(mapOf("a.ext" to "p2"), first.cursors)
        val next = l.browse.searchScoped(cache, "q", listOf("a.ext", "b.ext"), more = true)
        assertEquals(listOf("a0", "b0", "a1", "a3"), next.items.map { it.item.id })
        assertEquals(emptyMap(), next.cursors)
    }

    @Test fun moreKeepsTheShownOrderWhenSourcesPageUnevenly() = runBlocking<Unit> {
        val l = graph("a.ext" to SHORT_FIRST, "b.ext" to LONG_FIRST)
        val cache = SearchCache({ 0L })
        val first = l.browse.searchScoped(cache, "q", listOf("a.ext", "b.ext"))
        assertEquals(listOf("a0", "b0", "b1"), first.items.map { it.item.id })
        val next = l.browse.searchScoped(cache, "q", listOf("a.ext", "b.ext"), more = true)
        assertEquals(listOf("a0", "b0", "b1", "a1", "b2"), next.items.map { it.item.id })
    }

    @Test fun partsGrowIntoThePageAndTheCacheComesFirst() = runBlocking<Unit> {
        val l = graph("a.ext" to A, "b.ext" to B, "c.ext" to C)
        val session = l.browse.searchSession(CoroutineScope(coroutineContext + Job()))
        val states = mutableListOf<SearchState>()
        val collecting = launch { session.state.collect { states += it } }
        session.setScope(listOf("b.ext"))
        session.submit("q")
        session.state.first { it.results != null && !it.loading }
        session.setScope(listOf("a.ext", "b.ext", "c.ext", "gone.ext"))
        val last = session.state.first { it.loaded == 4 && !it.loading }
        collecting.cancel()
        val _ = states.mapNotNull { it.results }.zipWithNext { before, after -> assertEquals(before, after.take(before.size)) }
        assertEquals(setOf("a0", "a1", "b0", "c0"), last.results!!.map { it.item.id }.toSet())
        assertEquals("b.ext", last.groups.first())
        assertEquals(setOf("a.ext", "b.ext", "c.ext"), last.groups.toSet())
        assertEquals(mapOf("a.ext" to "p2"), last.cursors)
        assertEquals(setOf("gone.ext"), last.failed.keys)
    }

    @Test fun aCancelledSearchCancelsTheSourcesStillOut() = runTest {
        val browse = testGraph().browse as RoomBrowseRepository
        var cancelled = false
        val out = CompletableDeferred<Unit>()
        val search = launch {
            browse.searchScopedWith({ _, _, _ ->
                try {
                    out.complete(Unit)
                    awaitCancellation()
                } finally {
                    cancelled = true
                }
            }, SearchCache({ 0L }), "q", listOf("a"), more = false)
        }
        out.await()
        search.cancelAndJoin()
        assertTrue(cancelled)
    }

    @Test fun sharedIdSpaceDedupesPreferringMusic() = runBlocking<Unit> {
        val l = graph("yt.ext" to VIDEO, "ytm.ext" to MUSIC, idSpace = "youtube")
        val page = l.browse.searchScoped(SearchCache({ 0L }), "q", listOf("yt.ext", "ytm.ext"))
        assertEquals(listOf("ytm.ext"), page.items.map { it.source })
    }

    @Test fun keepsOnlyTheEntriesUsedLast() {
        val cache = SearchCache({ 0L })
        repeat(SEARCH_CACHE_ENTRIES + 1) { cache.put("q$it", "a.ext", emptyList(), null) }
        assertTrue(!cache.isFresh("q0", "a.ext"))
        assertTrue(cache.isFresh("q$SEARCH_CACHE_ENTRIES", "a.ext"))
    }

    @Test fun anEntryStampedInTheFutureIsNotFresh() {
        var now = 1_000L
        val c = SearchCache({ now })
        c.put("q", "a.ext", emptyList(), null)
        now = 990
        assertFalse(c.isFresh("q", "a.ext"))
    }
}
