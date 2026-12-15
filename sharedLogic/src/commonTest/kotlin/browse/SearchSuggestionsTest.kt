package io.gitlab.marcosfariasdev.tyba.sharedlogic.browse

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HISTORY_SHOWN_EMPTY
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SEARCH_HISTORY_MAX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SUGGEST_DEBOUNCE_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SUGGEST_TIMEOUT_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchHistoryListPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchHistoryPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchSuggestions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SuggestionsSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.historyMatches
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.mergeSuggestions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.withSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.deviceOnly
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private class SuggestFx(scope: TestScope) {
    val history = MutableStateFlow<List<String>>(emptyList())
    val sourcesOn = MutableStateFlow(true)
    val asked = mutableListOf<Pair<String, String>>()
    var busy: Set<String> = emptySet()
    var answer: suspend (String, String) -> List<String> = { s, q -> listOf("$q $s") }
    val session = SuggestionsSession(scope.backgroundScope, history, sourcesOn, { s, q ->
        asked += s to q
        answer(s, q)
    }, { it in busy })
    val state get() = session.state.value
}

// why: advanceUntilIdle skips backgroundScope, where the session's history collector never ends
private fun TestScope.settle() {
    advanceTimeBy(SUGGEST_DEBOUNCE_MILLIS + SUGGEST_TIMEOUT_MILLIS + 1)
    runCurrent()
}

class SearchSuggestionsTest {
    @Test fun historyKeepsTheNewestFirstWithoutCaseRepeats() {
        assertEquals(listOf("Cats", "dogs"), withSearch(listOf("dogs", "cats"), "Cats"))
        assertEquals(SEARCH_HISTORY_MAX, withSearch((1..SEARCH_HISTORY_MAX).map { "q$it" }, "new").size)
    }

    @Test fun recordingFollowsThePrivacySwitch() = runTest {
        val lib = testGraph()
        lib.browse.recordSearch("  cats ")
        lib.browse.recordSearch("dogs")
        assertEquals(listOf("dogs", "cats"), lib.browse.searchHistory().first())
        lib.prefs.set(SearchHistoryPref, false)
        lib.browse.recordSearch("birds")
        assertEquals(emptyList(), lib.browse.searchHistory().first())
        lib.prefs.set(SearchHistoryPref, true)
        assertEquals(listOf("dogs", "cats"), lib.browse.searchHistory().first())
        lib.browse.removeSearch("dogs")
        assertEquals(listOf("cats"), lib.browse.searchHistory().first())
        lib.browse.clearSearchHistory()
        assertEquals(emptyList(), lib.browse.searchHistory().first())
    }

    @Test fun historyIsNotInBackups() {
        assertTrue(SearchHistoryListPref.deviceOnly)
    }

    @Test fun emptyQueryOffersTheLatestSearchesAndTextOffersMatchesOnly() {
        val past = (1..10).map { "cat $it" } + "dog"
        assertEquals(HISTORY_SHOWN_EMPTY, historyMatches(past, "").size)
        assertEquals(listOf("cat 1", "cat 2", "cat 3", "cat 4"), historyMatches(past, "CAT"))
        assertEquals(emptyList(), historyMatches(listOf("dog"), "dog"))
    }

    @Test fun sourceSuggestionsInterleaveAndSkipWhatIsShown() {
        val got = mergeSuggestions(listOf(listOf("a1", "Cat", "a2"), listOf("b1", "a1 ", "dog")), "cat", listOf("dog"))
        assertEquals(listOf("a1", "b1", "a2"), got)
    }

    @Test fun asksTheSourcesAfterAPauseInTyping() = runTest {
        val f = SuggestFx(this)
        f.history.value = listOf("cat videos", "dogs")
        f.session.onQuery("ca", listOf("x"))
        runCurrent()
        f.session.onQuery("cat", listOf("x", "y"))
        runCurrent()
        assertEquals(listOf("cat videos"), f.state.history)
        assertEquals(emptyList(), f.asked)
        advanceTimeBy(SUGGEST_DEBOUNCE_MILLIS + 1)
        assertEquals(listOf("x" to "cat", "y" to "cat"), f.asked)
        assertEquals(listOf("cat x", "cat y"), f.state.sources)
    }

    @Test fun aShortQueryOrTheSwitchOffAsksNothing() = runTest {
        val f = SuggestFx(this)
        f.session.onQuery("c", listOf("x"))
        settle()
        f.sourcesOn.value = false
        f.session.onQuery("cat", listOf("x"))
        settle()
        assertEquals(emptyList(), f.asked)
        assertTrue(f.state.isEmpty)
    }

    @Test fun busyFailingAndSlowSourcesAddNothing() = runTest {
        val f = SuggestFx(this)
        val never = CompletableDeferred<List<String>>()
        f.busy = setOf("busy")
        f.answer = { s, q ->
            when (s) {
                "bad" -> error("down")
                "slow" -> never.await()
                else -> listOf("$q ok")
            }
        }
        f.session.onQuery("cat", listOf("busy", "bad", "slow", "good"))
        settle()
        assertEquals(listOf("bad", "slow", "good"), f.asked.map { it.first })
        assertEquals(listOf("cat ok"), f.state.sources)
    }

    @Test fun clearingTheFieldDropsTheSourceSuggestions() = runTest {
        val f = SuggestFx(this)
        f.history.value = listOf("cat")
        f.session.onQuery("dog", listOf("x"))
        settle()
        assertEquals(listOf("dog x"), f.state.sources)
        f.session.onQuery("", listOf("x"))
        runCurrent()
        assertEquals(SearchSuggestions(listOf("cat")), f.state)
        f.session.clear()
        assertTrue(f.state.isEmpty)
    }
}
