package io.gitlab.marcosfariasdev.tyba.sharedlogic.browse

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.RoomBrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SEARCH_CACHE_TTL_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchCache
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourceResult
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private typealias Targets = List<Pair<String, String?>>

private fun okResult(key: String, vararg ids: String, cursor: String? = null) = SourceResult(key, key, null, ids.map { Item(it, ContentType.VIDEO, it, "https://e/$it") }, cursor, null)

private fun badResult(key: String, msg: String) = SourceResult(key, key, null, emptyList(), null, msg)

private class SearchFx(val scope: TestScope) {
    var t = 0L
    val calls = mutableListOf<Pair<String, Targets>>()
    var answer: suspend (String, Targets) -> List<SourceResult> = { q, targets -> targets.map { okResult(it.first, "$q-${it.first}${it.second ?: ""}") } }
    private val lib = testGraph()
    val distractions = MutableStateFlow(Distractions())
    var busy: Set<String> = emptySet()
    val session = SearchSession(scope.backgroundScope, SearchCache({ t }), { c, q, s, m ->
        (lib.browse as RoomBrowseRepository).searchScopedWith({ qq, targets ->
            calls += qq to targets
            answer(qq, targets)
        }, c, q, s, m)
    }, distractions, sourceBusy = { it in busy })

    /** The state once the running round is over (the fetch's cache work runs off the test dispatcher). */
    suspend fun idle(): SearchState {
        scope.runCurrent()
        return session.state.first { !it.loading }
    }
    val state get() = session.state.value
}

class SearchSessionTest {
    @Test fun searchIsBusyOnlyWhenEverySourceWithACursorIs() = runTest {
        val f = SearchFx(this)
        f.answer = { _, targets -> targets.map { okResult(it.first, "${it.first}1", cursor = "next") } }
        f.session.setScope(listOf("x", "y"))
        f.session.submit("q")
        f.idle()
        assertEquals(ListEnd.AUTO, f.session.end.value)
        f.busy = setOf("x")
        f.session.nearEnd()
        f.idle()
        assertEquals(2, f.calls.size)
        f.busy = setOf("x", "y")
        f.session.nearEnd()
        assertEquals(ListEnd.BUSY, f.session.end.value)
        assertEquals(2, f.calls.size)
    }

    @Test fun staleGenerationDropped() = runTest {
        val f = SearchFx(this)
        val gate = CompletableDeferred<Unit>()
        f.answer = { q, targets ->
            if (q == "a") gate.await()
            targets.map { okResult(it.first, "$q-1") }
        }
        f.session.setScope(listOf("x"))
        f.session.submit("a")
        runCurrent()
        f.session.submit("b")
        runCurrent()
        gate.complete(Unit)
        f.idle()
        assertEquals("b", f.state.searched)
        assertEquals(listOf("b-1"), f.state.results!!.map { it.item.id })
        assertFalse(f.state.loading)
    }

    @Test fun clearDropsRunning() = runTest {
        val f = SearchFx(this)
        val gate = CompletableDeferred<Unit>()
        f.answer = { _, targets ->
            gate.await()
            targets.map { okResult(it.first, "1") }
        }
        f.session.setScope(listOf("x"))
        f.session.submit("a")
        runCurrent()
        f.session.clear()
        gate.complete(Unit)
        f.idle()
        assertEquals(SearchState(), f.state)
    }

    @Test fun allSourcesFailedIsError() = runTest {
        val f = SearchFx(this)
        f.answer = { _, targets -> targets.map { badResult(it.first, "boom ${it.first}") } }
        f.session.setScope(listOf("a", "b"))
        f.session.submit("q")
        f.idle()
        assertEquals("boom a; boom b", f.state.error)
        assertTrue(f.state.failed.isEmpty())
        assertFalse(f.state.loading)
    }

    @Test fun partialFailure() = runTest {
        val f = SearchFx(this)
        f.answer = { _, targets -> targets.map { if (it.first == "a") badResult("a", "boom") else okResult("b", "b1") } }
        f.session.setScope(listOf("a", "b"))
        f.session.submit("q")
        f.idle()
        assertEquals(listOf("b1"), f.state.results!!.map { it.item.id })
        assertEquals(setOf("a"), f.state.failed.keys)
        assertNull(f.state.error)
    }

    @Test fun scopeGrowFetchesOnlyAdded() = runTest {
        val f = SearchFx(this)
        f.session.setScope(listOf("a"))
        f.session.submit("q")
        f.idle()
        f.session.setScope(listOf("a", "b"))
        f.idle()
        assertEquals(listOf("b" to null), f.calls.last().second)
        assertEquals(setOf("q-a", "q-b"), f.state.results!!.map { it.item.id }.toSet())
    }

    @Test fun scopeShrinkFilters() = runTest {
        val f = SearchFx(this)
        f.answer = { _, targets -> targets.map { badResult("b", "boom").takeIf { _ -> it.first == "b" } ?: okResult("a", "a1", cursor = "n") } }
        f.session.setScope(listOf("a", "b"))
        f.session.submit("q")
        f.idle()
        val calls = f.calls.size
        assertEquals(setOf("b"), f.state.failed.keys)
        f.session.setScope(listOf("a"))
        f.idle()
        assertEquals(calls, f.calls.size)
        assertEquals(listOf("a1"), f.state.results!!.map { it.item.id })
        assertEquals(setOf("a"), f.state.cursors.keys)
        assertTrue(f.state.failed.isEmpty())
    }

    @Test fun repeatedQueryHitsCache() = runTest {
        val f = SearchFx(this)
        f.session.setScope(listOf("a"))
        f.session.submit("q")
        f.idle()
        f.session.submit("q")
        f.idle()
        assertEquals(emptyList(), f.calls.last().second)
        assertEquals(listOf("q-a"), f.state.results!!.map { it.item.id })
        f.t = SEARCH_CACHE_TTL_MILLIS
        f.session.submit("q")
        f.idle()
        assertEquals(listOf("a" to null), f.calls.last().second)
    }

    @Test fun submitBeforeScopeRunsLater() = runTest {
        val f = SearchFx(this)
        f.session.submit(" q ")
        f.idle()
        assertTrue(f.calls.isEmpty())
        f.session.setScope(listOf("a"))
        f.idle()
        assertEquals(1, f.calls.size)
        assertEquals("q", f.calls.single().first)
        assertEquals("q", f.state.searched)
    }

    @Test fun loadMoreAppendsAndIgnoredWhileLoading() = runTest {
        val f = SearchFx(this)
        val gate = CompletableDeferred<Unit>()
        f.answer = { _, targets ->
            if (targets.single().second != null) gate.await()
            targets.map { if (it.second == null) okResult("a", "a1", cursor = "p2") else okResult("a", "a2") }
        }
        f.session.setScope(listOf("a"))
        f.session.loadMore()
        f.session.submit("q")
        f.idle()
        f.session.loadMore()
        f.session.loadMore()
        runCurrent()
        assertEquals(2, f.calls.size)
        assertTrue(f.state.loading)
        gate.complete(Unit)
        f.idle()
        assertEquals(listOf("a1", "a2"), f.state.results!!.map { it.item.id })
        assertTrue(f.state.cursors.isEmpty())
        f.session.loadMore()
        runCurrent()
        assertEquals(2, f.calls.size)
    }

    @Test fun hiddenShortsAndLivesAreNotInTheResultsButStillCounted() = runTest {
        val f = SearchFx(this)
        f.answer = { _, targets ->
            targets.map { SourceResult(it.first, it.first, null, listOf(Item("v", ContentType.VIDEO, "v", "u"), Item("s", ContentType.VIDEO, "s", "u", short = true), Item("l", ContentType.LIVE, "l", "u")), null, null) }
        }
        f.distractions.value = Distractions(hideShorts = true, hideLives = true)
        f.session.setScope(listOf("x"))
        f.session.submit("a")
        f.idle()
        assertEquals(listOf("v"), f.state.results!!.map { it.item.id })
        assertEquals(3, f.state.loaded)
    }

    @Test fun togglingThePrefUpdatesTheShownResults() = runTest {
        val f = SearchFx(this)
        f.answer = { _, targets -> targets.map { SourceResult(it.first, it.first, null, listOf(Item("v", ContentType.VIDEO, "v", "u"), Item("s", ContentType.VIDEO, "s", "u", short = true)), null, null) } }
        f.session.setScope(listOf("x"))
        f.session.submit("a")
        f.idle()
        assertEquals(listOf("v", "s"), f.state.results!!.map { it.item.id })
        f.distractions.value = Distractions(hideShorts = true)
        runCurrent()
        assertEquals(listOf("v"), f.state.results!!.map { it.item.id })
        f.distractions.value = Distractions()
        runCurrent()
        assertEquals(listOf("v", "s"), f.state.results!!.map { it.item.id })
    }
}
