package io.gitlab.marcosfariasdev.tyba.sharedlogic.channels

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab.LIVE
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab.SHORTS
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab.VIDEOS
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Post
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Cached
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun item(id: String) = Item(id, ContentType.VIDEO, id, "https://e/$id")
private fun list(vararg ids: String, cursor: String? = null) = TabPage(items = ids.map(::item), nextCursor = cursor)

private class Fixture(scope: TestScope, val cache: Map<CreatorTab, TabPage> = emptyMap(), var fetcher: suspend (CreatorTab, String?) -> TabPage = { _, _ -> TabPage() }) {
    val calls = mutableListOf<Pair<CreatorTab, String?>>()
    val distractions = MutableStateFlow(Distractions())
    var busy = false
    var fresh = false
    val tabs = ChannelTabs(scope.backgroundScope, { cache[it]?.let { p -> Cached(p, fresh) } }, { t, c ->
        calls += t to c
        fetcher(t, c)
    }, distractions, busy = { busy })
}

class ChannelTabsTest {
    @Test fun aFreshCachedPageStandsInForTheSourceAndKeepsItsCursor() = runTest {
        val f = Fixture(this, mapOf(VIDEOS to list("a", cursor = "n"))) { _, _ -> list("b") }
        f.fresh = true
        f.tabs.setTabs(listOf(VIDEOS))
        runCurrent()
        assertEquals(list("a", cursor = "n"), f.tabs.state(VIDEOS).value.page)
        assertEquals(emptyList<Pair<CreatorTab, String?>>(), f.calls)
        f.tabs.loadMore()
        runCurrent()
        assertEquals(listOf<Pair<CreatorTab, String?>>(VIDEOS to "n"), f.calls)
    }

    @Test fun aStaleCachedPageIsShownThenReplaced() = runTest {
        val f = Fixture(this, mapOf(VIDEOS to list("a"))) { _, _ -> list("b") }
        f.tabs.setTabs(listOf(VIDEOS))
        runCurrent()
        assertEquals(list("b"), f.tabs.state(VIDEOS).value.page)
        assertEquals(listOf<Pair<CreatorTab, String?>>(VIDEOS to null), f.calls)
    }

    @Test fun aBusyChannelSourcePausesTheSelectedTab() = runTest {
        val f = Fixture(this) { _, c -> if (c == null) list("a", cursor = "n") else list("b") }
        f.tabs.setTabs(listOf(VIDEOS))
        runCurrent()
        f.busy = true
        f.tabs.nearEnd()
        assertEquals(ListEnd.BUSY, f.tabs.end.value)
        assertEquals(1, f.calls.size)
        f.busy = false
        f.tabs.loadMore()
        runCurrent()
        assertEquals(2, f.calls.size)
    }

    @Test fun refreshFetchesTheSelectedTabsFirstPageAgain() = runTest {
        var round = 0
        val f = Fixture(this) { _, _ -> list("p${++round}") }
        f.tabs.setTabs(listOf(VIDEOS))
        runCurrent()
        assertEquals(list("p1"), f.tabs.state(VIDEOS).value.page)
        f.tabs.refresh()
        runCurrent()
        assertEquals(list("p2"), f.tabs.state(VIDEOS).value.page)
    }

    @Test fun defaultTab() = runTest {
        fun pick(avail: List<CreatorTab>, pref: CreatorTab? = null) = Fixture(this).tabs.also { it.setTabs(avail, pref) }.selected.value
        assertEquals(VIDEOS, pick(listOf(SHORTS, VIDEOS)))
        assertEquals(SHORTS, pick(listOf(SHORTS, LIVE)))
        assertEquals(LIVE, pick(listOf(SHORTS, VIDEOS, LIVE), LIVE))
        assertEquals(VIDEOS, pick(listOf(SHORTS, VIDEOS), LIVE))
    }

    @Test fun cachedPageThenFetch() = runTest {
        val gate = CompletableDeferred<TabPage>()
        val f = Fixture(this, mapOf(VIDEOS to list("a")), { _, _ -> gate.await() })
        f.tabs.setTabs(listOf(VIDEOS))
        runCurrent()
        val s = f.tabs.state(VIDEOS)
        assertEquals(list("a"), s.value.page)
        assertTrue(s.value.loading)
        gate.complete(list("b", cursor = "n"))
        runCurrent()
        assertEquals(list("b", cursor = "n"), s.value.page)
        assertEquals("n", s.value.cursor)
        assertFalse(s.value.loading)
    }

    @Test fun loadMoreMergesDistinct() = runTest {
        val f = Fixture(this)
        f.fetcher = { _, c ->
            if (c == null) {
                list("1", "2", cursor = "p2")
            } else {
                TabPage(listOf(item("2"), item("3")), listOf(PlaylistRef("p", "p", "u")), listOf(Post("q", "u")))
            }
        }
        f.tabs.setTabs(listOf(VIDEOS))
        runCurrent()
        f.tabs.loadMore()
        runCurrent()
        val s = f.tabs.state(VIDEOS).value
        assertEquals(listOf("1", "2", "3"), s.page!!.items.map { it.id })
        assertEquals(listOf("p"), s.page.playlists.map { it.id })
        assertEquals(listOf("q"), s.page.posts.map { it.id })
        assertNull(s.cursor)
        assertEquals(listOf<Pair<CreatorTab, String?>>(VIDEOS to null, VIDEOS to "p2"), f.calls)
        f.tabs.loadMore()
        runCurrent()
        assertEquals(2, f.calls.size)
    }

    @Test fun aFirstPageWithRepeatedIdsPublishesEachOnce() = runTest {
        val f = Fixture(this)
        f.fetcher = { _, _ -> TabPage(listOf(item("1"), item("1")), listOf(PlaylistRef("p", "p", "u"), PlaylistRef("p", "p", "u")), listOf(Post("q", "u"), Post("q", "u"))) }
        f.tabs.setTabs(listOf(VIDEOS))
        runCurrent()
        val page = f.tabs.state(VIDEOS).value.page!!
        assertEquals(listOf("1"), page.items.map { it.id })
        assertEquals(listOf("p"), page.playlists.map { it.id })
        assertEquals(listOf("q"), page.posts.map { it.id })
    }

    @Test fun loadMoreIgnoredWhileLoading() = runTest {
        val gate = CompletableDeferred<TabPage>()
        val f = Fixture(this, fetcher = { _, c -> if (c == null) list("1", cursor = "p2") else gate.await() })
        f.tabs.setTabs(listOf(VIDEOS))
        runCurrent()
        f.tabs.loadMore()
        runCurrent()
        assertTrue(f.tabs.state(VIDEOS).value.loadingMore)
        f.tabs.loadMore()
        runCurrent()
        assertEquals(2, f.calls.size)
        gate.complete(list("2"))
    }

    @Test fun startsOncePerTab() = runTest {
        val f = Fixture(this)
        f.tabs.setTabs(listOf(VIDEOS, SHORTS))
        runCurrent()
        f.tabs.select(SHORTS)
        f.tabs.select(VIDEOS)
        f.tabs.setTabs(listOf(VIDEOS, SHORTS))
        runCurrent()
        assertEquals(listOf<Pair<CreatorTab, String?>>(VIDEOS to null, SHORTS to null), f.calls)
    }

    @Test fun errorKeepsCachedOrEmpty() = runTest {
        val boom: suspend (CreatorTab, String?) -> TabPage = { _, _ -> throw IllegalStateException("boom") }
        val f = Fixture(this, mapOf(VIDEOS to list("a")), boom)
        f.tabs.setTabs(listOf(VIDEOS, SHORTS))
        f.tabs.select(SHORTS)
        runCurrent()
        f.tabs.state(VIDEOS).value.let {
            assertEquals("boom", it.error)
            assertEquals(list("a"), it.page)
            assertFalse(it.loading)
        }
        f.tabs.state(SHORTS).value.let {
            assertEquals("boom", it.error)
            assertEquals(TabPage(), it.page)
            assertFalse(it.loading)
        }
    }

    @Test fun aFurtherPageThatFailsSaysSoUntilItIsAskedForAgain() = runTest {
        var online = false
        val f = Fixture(this)
        f.fetcher = { _, c ->
            when {
                c == null -> list("1", cursor = "p2")
                online -> list("2")
                else -> throw IllegalStateException("boom")
            }
        }
        f.tabs.setTabs(listOf(VIDEOS))
        runCurrent()
        assertFalse(f.tabs.state(VIDEOS).value.moreFailed)
        f.tabs.loadMore()
        runCurrent()
        f.tabs.state(VIDEOS).value.let {
            assertTrue(it.moreFailed)
            assertEquals("boom", it.error)
            assertEquals(listOf("1"), it.page!!.items.map { i -> i.id })
        }
        online = true
        f.tabs.loadMore()
        runCurrent()
        f.tabs.state(VIDEOS).value.let {
            assertFalse(it.moreFailed)
            assertNull(it.error)
            assertEquals(listOf("1", "2"), it.page!!.items.map { i -> i.id })
        }
    }

    @Test fun aFirstPageThatFailsIsNotAFurtherOne() = runTest {
        val f = Fixture(this) { _, _ -> throw IllegalStateException("boom") }
        f.tabs.setTabs(listOf(VIDEOS))
        runCurrent()
        assertEquals("boom", f.tabs.state(VIDEOS).value.error)
        assertFalse(f.tabs.state(VIDEOS).value.moreFailed)
    }

    @Test fun aFirstPageAskedForAgainIsLoadingAndNotEmpty() = runTest {
        val again = CompletableDeferred<TabPage>()
        var asked = 0
        val f = Fixture(this) { _, _ -> if (asked++ == 0) throw IllegalStateException("boom") else again.await() }
        f.tabs.setTabs(listOf(VIDEOS))
        runCurrent()
        assertEquals(TabView.EMPTY, f.tabs.state(VIDEOS).value.view(VIDEOS))
        f.tabs.refresh()
        runCurrent()
        assertEquals(TabView.LOADING, f.tabs.state(VIDEOS).value.view(VIDEOS))
        again.complete(list("a"))
        runCurrent()
        assertEquals(list("a"), f.tabs.state(VIDEOS).value.page)
    }

    @Test fun aFailedRefreshAskedForAgainKeepsItsRows() = runTest {
        val again = CompletableDeferred<TabPage>()
        var asked = 0
        val f = Fixture(this) { _, _ ->
            when (asked++) {
                0 -> list("a")
                1 -> throw IllegalStateException("boom")
                else -> again.await()
            }
        }
        f.tabs.setTabs(listOf(VIDEOS))
        runCurrent()
        repeat(2) {
            f.tabs.refresh()
            runCurrent()
        }
        assertEquals(list("a"), f.tabs.state(VIDEOS).value.page)
        again.complete(TabPage())
    }

    @Test fun selectUnknownTabIgnored() = runTest {
        val f = Fixture(this)
        f.tabs.setTabs(listOf(VIDEOS))
        f.tabs.select(LIVE)
        runCurrent()
        assertEquals(VIDEOS, f.tabs.selected.value)
        assertEquals(1, f.calls.size)
    }

    @Test fun hiddenShortsAndLivesLeaveTheTabsAndTheItems() = runTest {
        val page = TabPage(items = listOf(item("v"), Item("s", ContentType.VIDEO, "s", "u", short = true), Item("l", ContentType.LIVE, "l", "u")))
        val f = Fixture(this, mapOf(VIDEOS to page), { _, _ -> page })
        f.distractions.value = Distractions(hideShorts = true, hideLives = true)
        runCurrent()
        f.tabs.setTabs(listOf(VIDEOS, SHORTS, LIVE))
        runCurrent()
        assertEquals(listOf(VIDEOS), f.tabs.tabs.value)
        assertEquals(listOf("v"), f.tabs.state(VIDEOS).value.page!!.items.map { it.id })
        assertEquals(3, f.tabs.state(VIDEOS).value.loaded)
    }

    @Test fun togglingThePrefUpdatesLoadedTabsAndLeavesAHiddenSelection() = runTest {
        val page = TabPage(items = listOf(Item("s", ContentType.VIDEO, "s", "u", short = true)))
        val f = Fixture(this, mapOf(SHORTS to page), { _, _ -> page })
        f.tabs.setTabs(listOf(VIDEOS, SHORTS), SHORTS)
        runCurrent()
        assertEquals(SHORTS, f.tabs.selected.value)
        f.distractions.value = Distractions(hideShorts = true)
        runCurrent()
        assertEquals(listOf(VIDEOS), f.tabs.tabs.value)
        assertEquals(VIDEOS, f.tabs.selected.value)
        assertTrue(f.tabs.state(SHORTS).value.page!!.items.isEmpty())
        f.distractions.value = Distractions()
        runCurrent()
        assertEquals(listOf(VIDEOS, SHORTS), f.tabs.tabs.value)
        assertEquals(1, f.tabs.state(SHORTS).value.page!!.items.size)
    }
}
