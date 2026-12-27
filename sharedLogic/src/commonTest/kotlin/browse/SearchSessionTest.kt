package io.gitlab.marcosfariasdev.tyba.sharedlogic.browse

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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

    /** Holds a source's answer back until its gate opens; the sources without one answer together. */
    val gates = mutableMapOf<String, CompletableDeferred<Unit>>()
    private val lib = testGraph()
    val distractions = MutableStateFlow(Distractions())
    var busy: Set<String> = emptySet()
    val session = SearchSession(scope.backgroundScope, SearchCache({ t }), { c, q, s, m, parts ->
        (lib.browse as RoomBrowseRepository).searchScopedWith({ qq, targets, tell ->
            calls += qq to targets
            val (held, ready) = answer(qq, targets).partition { it.key in gates }
            ready.forEach(tell)
            coroutineScope {
                held.forEach {
                    launch {
                        gates.getValue(it.key).await()
                        tell(it)
                    }
                }
            }
        }, c, q, s, m, parts)
    }, distractions, sourceBusy = { it in busy })

    /** The state once the running round is over (the fetch's cache work runs off the test dispatcher). */
    suspend fun idle(): SearchState {
        scope.runCurrent()
        return session.state.first { !it.loading }
    }

    fun hold(vararg sources: String) = sources.forEach { gates[it] = CompletableDeferred() }

    /** Opens the gate of [source] and waits until the state is what [seen] says. */
    suspend fun open(source: String, seen: (SearchState) -> Boolean): SearchState {
        gates.getValue(source).complete(Unit)
        return until(seen)
    }

    suspend fun until(seen: (SearchState) -> Boolean): SearchState {
        scope.runCurrent()
        return session.state.first(seen)
    }

    val state get() = session.state.value
}

private val SearchState.ids get() = results?.map { it.item.id }

class SearchSessionTest {
    @Test fun eachSourcesResultsShowAsItAnswersAndOnlyAddToTheOnesShown() = runTest {
        val f = SearchFx(this)
        f.answer = { _, targets -> targets.map { okResult(it.first, "${it.first}1", "${it.first}2") } }
        f.hold("a", "d")
        f.session.setScope(listOf("a", "b", "c", "d"))
        f.session.submit("q")
        val first = f.until { it.results != null }
        assertEquals(listOf("b1", "c1", "b2", "c2"), first.ids)
        assertTrue(first.loading && first.arriving)
        val second = f.open("d") { it.ids?.size == 6 }
        assertEquals(listOf("b1", "c1", "b2", "c2", "d1", "d2"), second.ids)
        assertTrue(second.loading && second.arriving)
        f.gates.getValue("a").complete(Unit)
        val last = f.idle()
        assertEquals(listOf("b1", "c1", "b2", "c2", "d1", "d2", "a1", "a2"), last.ids)
        assertEquals(listOf("b", "c", "d", "a"), last.groups)
        assertFalse(last.arriving)
    }

    @Test fun anIdTwoSourcesListStaysWhereItCameFirst() = runTest {
        val f = SearchFx(this)
        f.hold("x#a")
        f.session.setScope(listOf("x#a", "x#b"))
        f.answer = { _, targets -> targets.map { (key, _) -> SourceResult(key, "x", key.substringAfter('#'), listOf("same", key).map { Item(it, ContentType.VIDEO, it, "u") }, null, null) } }
        f.session.submit("q")
        val first = f.until { it.results != null }
        f.gates.getValue("x#a").complete(Unit)
        val last = f.idle()
        assertEquals(listOf("same", "x#b", "x#a"), last.ids)
        assertEquals(first.results, last.results!!.take(2))
        assertEquals(listOf("x#b", "x#a"), last.groups)
    }

    @Test fun thatNothingWasFoundShowsOnlyOnceEverySourceAnswered() = runTest {
        val f = SearchFx(this)
        f.answer = { _, targets -> targets.map { okResult(it.first) } }
        f.hold("b")
        f.session.setScope(listOf("a", "b"))
        f.session.submit("q")
        runCurrent()
        assertNull(f.state.results)
        assertEquals(BrowseView.LOADING, f.state.view(false))
        f.gates.getValue("b").complete(Unit)
        assertEquals(BrowseView.NO_RESULTS, f.idle().view(false))
    }

    @Test fun resultsThatAreAllHiddenSoFarKeepTheLoadingSign() = runTest {
        val f = SearchFx(this)
        f.answer = { _, targets -> targets.map { SourceResult(it.first, it.first, null, listOf(Item(it.first, ContentType.VIDEO, it.first, "u", short = it.first == "a")), null, null) } }
        f.distractions.value = Distractions(hideShorts = true)
        f.hold("b")
        f.session.setScope(listOf("a", "b"))
        f.session.submit("q")
        val first = f.until { it.loaded == 1 }
        assertEquals(BrowseView.LOADING, first.view(false))
        f.gates.getValue("b").complete(Unit)
        assertEquals(listOf("b"), f.idle().ids)
    }

    @Test fun aFailureShowsWithTheResultsAndThatAllFailedOnlyAtTheEnd() = runTest {
        val f = SearchFx(this)
        f.answer = { _, targets -> targets.map { if (it.first == "ok") okResult("ok", "1") else badResult(it.first, "boom ${it.first}") } }
        f.hold("ok", "z")
        f.session.setScope(listOf("z", "a", "ok"))
        f.session.submit("q")
        runCurrent()
        assertTrue(f.state.failed.isEmpty() && f.state.error == null)
        assertEquals(setOf("a"), f.open("ok") { it.results != null }.failed.keys)
        assertEquals(listOf("z", "a"), f.open("z") { !it.loading }.failed.keys.toList())
        assertNull(f.state.error)

        f.hold("z")
        f.session.setScope(listOf("a", "z"))
        f.session.submit("other")
        runCurrent()
        assertNull(f.state.error)
        assertEquals("boom a; boom z", f.open("z") { !it.loading }.error)
    }

    @Test fun aLateAnswerOfAReplacedSearchIsNotShown() = runTest {
        val f = SearchFx(this)
        f.hold("b")
        f.session.setScope(listOf("a", "b"))
        f.session.submit("old")
        f.until { it.ids == listOf("old-a") }
        val late = f.gates.remove("b")!!
        f.session.submit("new")
        f.idle()
        late.complete(Unit)
        runCurrent()
        assertEquals(listOf("new-a", "new-b"), f.state.ids)
        assertFalse(f.state.loading)
    }

    @Test fun loadMoreShowsEachPageAsItComesAndLoadsUntilTheLast() = runTest {
        val f = SearchFx(this)
        f.answer = { _, targets -> targets.map { (key, cursor) -> if (cursor == null) okResult(key, "${key}1", cursor = "p2") else okResult(key, "${key}2") } }
        f.session.setScope(listOf("a", "b"))
        f.session.submit("q")
        f.idle()
        f.hold("a")
        f.session.loadMore()
        val part = f.until { it.ids?.size == 3 }
        assertEquals(listOf("a1", "b1", "b2"), part.ids)
        assertTrue(part.loading)
        assertFalse(part.arriving)
        assertEquals(setOf("a"), part.cursors.keys)
        f.session.loadMore()
        f.gates.getValue("a").complete(Unit)
        assertEquals(listOf("a1", "b1", "b2", "a2"), f.idle().ids)
        assertEquals(2, f.calls.size)
        assertTrue(f.state.cursors.isEmpty())
    }

    @Test fun theListHearsOfNewResultsOnceTheRoundIsOverSoItsEndAsksForMore() = runTest {
        val f = SearchFx(this)
        f.answer = { _, targets -> targets.map { okResult(it.first, "${it.first}1", cursor = "p2") } }
        f.hold("b")
        f.session.setScope(listOf("a", "b"))
        f.session.submit("q")
        f.until { it.results != null }
        assertEquals(0, f.session.loaded.value)
        assertEquals(ListEnd.NONE, f.session.end.value)
        assertTrue(f.session.more.value)
        f.gates.getValue("b").complete(Unit)
        f.idle()
        runCurrent()
        assertEquals(2, f.session.loaded.value)
        assertEquals(ListEnd.AUTO, f.session.end.value)
    }

    @Test fun aScopeThatChangesWhileSourcesAreOutKeepsWhatIsShown() = runTest {
        val f = SearchFx(this)
        f.hold("b", "c")
        f.session.setScope(listOf("a", "b", "c"))
        f.session.submit("q")
        f.until { it.results != null }
        f.session.setScope(listOf("d", "a", "c"))
        val changed = f.until { it.ids?.size == 2 }
        assertEquals(listOf("q-a", "q-d"), changed.ids)
        assertEquals(listOf("d" to null, "c" to null), f.calls.last().second)
        f.gates.getValue("b").complete(Unit)
        f.gates.getValue("c").complete(Unit)
        assertEquals(listOf("q-a", "q-d", "q-c"), f.idle().ids)

        f.hold("e")
        f.session.setScope(listOf("a", "c", "d", "e"))
        runCurrent()
        f.session.setScope(listOf("a", "c"))
        assertEquals(listOf("q-a", "q-c"), f.idle().ids)
        f.gates.getValue("e").complete(Unit)
        runCurrent()
        assertEquals(listOf("q-a", "q-c"), f.state.ids)
        assertFalse(f.state.loading)
    }

    @Test fun aScopeThatGrowsAfterTheCacheExpiredKeepsWhatIsShown() = runTest {
        val f = SearchFx(this)
        f.session.setScope(listOf("a", "b"))
        f.session.submit("q")
        f.idle()
        f.t = SEARCH_CACHE_TTL_MILLIS
        f.answer = { _, targets -> targets.map { if (it.first == "a") badResult("a", "boom") else okResult(it.first, "q-${it.first}", "${it.first}2") } }
        f.hold("a", "b")
        f.session.setScope(listOf("a", "b", "c"))
        val first = f.until { it.ids?.contains("q-c") == true }
        assertEquals(listOf("q-a", "q-b", "q-c", "c2"), first.ids)
        assertEquals(listOf("q-a", "q-b", "q-c", "c2", "b2"), f.open("b") { it.ids?.size == 5 }.ids)
        val last = f.open("a") { !it.loading }
        assertEquals(listOf("q-a", "q-b", "q-c", "c2", "b2"), last.ids)
        assertEquals(setOf("a"), last.failed.keys)
    }

    @Test fun aNewSearchDoesNotBringBackResultsThatExpired() = runTest {
        val f = SearchFx(this)
        f.answer = { _, targets -> targets.map { okResult(it.first, "${it.first}-old", it.first) } }
        f.session.setScope(listOf("a", "b"))
        f.session.submit("q")
        f.idle()
        f.t = SEARCH_CACHE_TTL_MILLIS
        f.answer = { _, targets -> targets.map { okResult(it.first, it.first, "${it.first}-new") } }
        f.session.clear()
        f.session.setScope(listOf("a"))
        f.session.submit("q")
        f.idle()
        f.session.clear()
        f.session.setScope(listOf("a", "b"))
        f.session.submit("q")
        assertEquals(listOf("a", "a-new", "b", "b-new"), f.idle().ids)
    }

    @Test fun aFailureOfTheLastRoundIsToldUntilItsSourceAnswersAgain() = runTest {
        val f = SearchFx(this)
        var broken = true
        f.answer = { _, targets -> targets.map { (key, cursor) -> if (key == "b" && cursor != null && broken) badResult("b", "boom") else okResult(key, "$key${cursor ?: 0}", cursor = "${cursor ?: 0}1") } }
        f.session.setScope(listOf("a", "b"))
        f.session.submit("q")
        f.idle()
        f.session.loadMore()
        assertEquals(setOf("b"), f.idle().failed.keys)
        f.hold("b")
        val loaded = f.state.loaded
        f.session.loadMore()
        assertEquals(setOf("b"), f.until { it.loaded > loaded }.failed.keys)
        assertEquals(setOf("b"), f.open("b") { !it.loading }.failed.keys)
        broken = false
        f.session.loadMore()
        assertTrue(f.idle().failed.isEmpty())
    }

    @Test fun aRoundThatIsReplacedOrClearedStopsAskingItsSources() = runTest {
        val f = SearchFx(this)
        var stopped = 0
        var asked = 0
        f.answer = { _, _ ->
            asked++
            try {
                awaitCancellation()
            } finally {
                stopped++
            }
        }
        f.session.setScope(listOf("a"))
        f.session.submit("q")
        runCurrent()
        f.session.submit("q")
        f.until { asked == 2 }
        assertEquals(1, stopped)
        f.session.clear()
        runCurrent()
        assertEquals(2, stopped)
        assertEquals(SearchState(), f.state)
    }

    @Test fun askingAFailedSourceAgainKeepsTheOrderOfTheOthers() = runTest {
        val f = SearchFx(this)
        var broken = true
        f.answer = { q, targets -> targets.map { if (it.first == "b" && broken) badResult("b", "boom") else okResult(it.first, "$q-${it.first}") } }
        f.hold("a")
        f.session.setScope(listOf("a", "b", "c"))
        f.session.submit("q")
        f.until { it.results != null }
        f.gates.getValue("a").complete(Unit)
        assertEquals(listOf("q-c", "q-a"), f.idle().ids)
        broken = false
        f.session.submit("q")
        val again = f.idle()
        assertEquals(listOf("b" to null), f.calls.last().second)
        assertEquals(listOf("q-c", "q-a", "q-b"), again.ids)
        assertEquals(listOf("c", "a", "b"), again.groups)
        assertTrue(again.failed.isEmpty())
    }

    @Test fun clearingWhileSourcesAreOutDropsWhatCameIn() = runTest {
        val f = SearchFx(this)
        f.hold("b")
        f.session.setScope(listOf("a", "b"))
        f.session.submit("q")
        f.until { it.results != null }
        f.session.clear()
        assertEquals(SearchState(), f.state)
        f.gates.getValue("b").complete(Unit)
        runCurrent()
        assertEquals(SearchState(), f.state)
    }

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
