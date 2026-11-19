package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private fun exploreItem(id: String, at: Long? = null) = Item(id, ContentType.VIDEO, id, "https://e/$id", publishedAtMillis = at)

private class ExploreFx(scope: TestScope) {
    val sections = mutableMapOf<String, List<FeedSection>>()
    val pages = mutableMapOf<Triple<String, String, String?>, Page<Item>>()
    val loads = mutableListOf<Triple<String, String, String?>>()
    val session = ExploreSession(
        scope.backgroundScope,
        { k -> sections[k] ?: error("no sections for $k") },
        { k, s, c -> loads += Triple(k, s, c); pages.getValue(Triple(k, s, c)) },
    )
    val state get() = session.state.value!!
}

private fun exploreSec(id: String) = FeedSection(id, id)

class ExploreSessionTest {
    @Test fun singleSourcePaging() = runTest {
        val f = ExploreFx(this)
        f.sections["a"] = listOf(exploreSec("s"))
        f.pages[Triple("a", "s", null)] = Page(listOf(exploreItem("1"), exploreItem("2")), "p2")
        f.pages[Triple("a", "s", "p2")] = Page(listOf(exploreItem("3")), "p3")
        f.pages[Triple("a", "s", "p3")] = Page(emptyList(), "p4")
        f.session.show(listOf("a"), emptySet())
        runCurrent()
        assertEquals(listOf("1", "2"), f.state.feed!!.items.map { it.item.id })
        assertEquals("p2", f.state.feed!!.cursor)
        f.session.loadMore()
        runCurrent()
        assertEquals(listOf("1", "2", "3"), f.state.feed!!.items.map { it.item.id })
        f.session.loadMore()
        runCurrent()
        assertNull(f.state.feed!!.cursor)
    }

    @Test fun allMergesNewestFirst() = runTest {
        val f = ExploreFx(this)
        f.sections["a"] = listOf(exploreSec("s1"), exploreSec("s2"))
        f.sections["b"] = listOf(exploreSec("t"))
        f.pages[Triple("a", "s1", null)] = Page(listOf(exploreItem("a-old", 1), exploreItem("a-new", 5)))
        f.pages[Triple("b", "t", null)] = Page(listOf(exploreItem("b-mid", 3)), "more")
        f.session.show(listOf("a", "b"), emptySet())
        runCurrent()
        assertEquals(EXPLORE_ALL, f.state.source)
        assertNull(f.state.section)
        assertEquals(listOf("a-new", "b-mid", "a-old"), f.state.feed!!.items.map { it.item.id })
        assertEquals("more", f.state.feed!!.cursor)
        assertEquals(2, f.loads.size)
    }

    @Test fun memberRule() = runTest {
        val f = ExploreFx(this)
        for (k in listOf("a", "b")) { f.sections[k] = listOf(exploreSec("s")); f.pages[Triple(k, "s", null)] = Page(listOf(exploreItem(k))) }
        f.session.show(listOf("a", "b"), setOf("a", "b"))
        runCurrent()
        assertEquals(EXPLORE_ALL, f.state.source)
        f.session.show(listOf("a", "b"), setOf("b"))
        runCurrent()
        assertEquals("b", f.state.source)
        assertEquals(listOf("b"), f.state.feed!!.items.map { it.item.id })
    }

    @Test fun pickSection() = runTest {
        val f = ExploreFx(this)
        f.sections["a"] = listOf(exploreSec("s1"), exploreSec("s2"))
        f.pages[Triple("a", "s1", null)] = Page(listOf(exploreItem("1")))
        f.pages[Triple("a", "s2", null)] = Page(listOf(exploreItem("2")))
        f.session.show(listOf("a"), emptySet())
        runCurrent()
        assertEquals("s1", f.state.section?.id)
        f.session.pickSection("a", "s2")
        runCurrent()
        assertEquals("s2", f.state.section?.id)
        assertEquals(listOf("2"), f.state.feed!!.items.map { it.item.id })
    }

    @Test fun sectionsErrorOnlyWhenNothingLoaded() = runTest {
        val f = ExploreFx(this)
        f.sections["b"] = listOf(exploreSec("s"))
        f.pages[Triple("b", "s", null)] = Page(listOf(exploreItem("1")))
        f.session.show(listOf("a", "b"), emptySet())
        runCurrent()
        assertNull(f.state.sectionsError)
        val g = ExploreFx(this)
        g.session.show(listOf("a", "b"), emptySet())
        runCurrent()
        assertEquals("no sections for a", g.state.sectionsError)
    }
}
