package io.gitlab.marcosfariasdev.tyba.sharedlogic.views

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val VIDEOS = ViewFacet("MEDIA", "VIDEOS")
private val NEWS = ViewFacet(GROUP_FACET, "7", name = "News")
private val QUERY = ViewQuery(listOf(VIDEOS, NEWS, ViewFacet("SOURCE", "rss", excluded = true, name = "RSS")), mode = "RECENT", text = "tides", hideFinished = false)

class SavedViewsTest {
    private fun views(graph: TestGraph): SavedViewRepository = graph.get()

    private suspend fun SavedViewRepository.names(count: Int) = views(ViewSurface.FEED).first { it.size == count }.map { it.name }

    private suspend fun TestGraph.stored(id: String) = db.settings().get("view.feed.$id")

    @Test fun aViewKeepsItsNameAndWhatItAsksAndBelongsToOneList() = runTest {
        val views = views(testGraph(clock = { 5L }))
        val id = views.create(ViewSurface.FEED, "  Morning  ", QUERY)
        assertEquals(listOf(SavedView(id, "Morning", QUERY, 5)), views.views(ViewSurface.FEED).first { it.isNotEmpty() })
        assertEquals(emptyList(), views.views(ViewSurface.COLLECTION).value)
    }

    @Test fun renameAndUpdateChangeOnlyTheirPart() = runTest {
        val views = views(testGraph())
        val id = views.create(ViewSurface.FEED, "Morning", QUERY)
        views.rename(ViewSurface.FEED, id, "Evening")
        assertEquals(QUERY, views.views(ViewSurface.FEED).first { it.singleOrNull()?.name == "Evening" }.single().query)
        val next = ViewQuery(listOf(VIDEOS), mode = "INBOX")
        views.update(ViewSurface.FEED, id, next)
        assertEquals("Evening", views.views(ViewSurface.FEED).first { it.singleOrNull()?.query == next }.single().name)
    }

    @Test fun theOrderIsTheUsersAndANewViewGoesLast() = runTest {
        var now = 0L
        val views = views(testGraph(clock = { ++now }))
        val (a, b, c) = listOf("A", "B", "C").map { views.create(ViewSurface.FEED, it, ViewQuery()) }
        assertEquals(listOf("A", "B", "C"), views.names(3))
        views.reorder(ViewSurface.FEED, listOf(c, a, b))
        views.views(ViewSurface.FEED).first { l -> l.map { it.name } == listOf("C", "A", "B") }
        views.create(ViewSurface.FEED, "D", ViewQuery())
        assertEquals(listOf("C", "A", "B", "D"), views.names(4))
    }

    @Test fun deletingAViewLeavesTheOthersAndTheListOpensOnItsDefaultAgain() = runTest {
        val views = views(testGraph())
        val a = views.create(ViewSurface.FEED, "A", ViewQuery())
        val b = views.create(ViewSurface.FEED, "B", ViewQuery())
        views.setStartView(ViewSurface.FEED, a)
        assertEquals(a, views.startView(ViewSurface.FEED).first { it != null })
        assertNull(views.startView(ViewSurface.COLLECTION).value)
        views.delete(ViewSurface.FEED, b)
        assertEquals(listOf("A"), views.names(1))
        assertEquals(a, views.startView(ViewSurface.FEED).first { it != null })
        views.delete(ViewSurface.FEED, a)
        assertEquals(emptyList(), views.names(0))
        assertNull(views.startView(ViewSurface.FEED).first { it == null })
    }

    @Test fun theOpeningViewIsReadFromTheStoreAndIsNullOnceItIsGone() = runTest {
        val views = views(testGraph(clock = { 5L }))
        assertNull(views.openingView(ViewSurface.FEED))
        val id = views.create(ViewSurface.FEED, "Morning", QUERY)
        views.setStartView(ViewSurface.FEED, id)
        assertEquals(SavedView(id, "Morning", QUERY, 5), views.openingView(ViewSurface.FEED))
        assertNull(views.openingView(ViewSurface.COLLECTION))
        views.setStartView(ViewSurface.FEED, "gone")
        assertNull(views.openingView(ViewSurface.FEED))
    }

    @Test fun aChangeToAViewThatIsGoneBringsNothingBack() = runTest {
        val graph = testGraph()
        views(graph).rename(ViewSurface.FEED, "gone", "Name")
        views(graph).update(ViewSurface.FEED, "gone", QUERY)
        assertNull(graph.stored("gone"))
    }

    @Test fun whatANewerVersionAddedStaysThroughARenameAndAnUpdate() = runTest {
        val graph = testGraph()
        val views = views(graph)
        graph.db.settings().put(Setting("view.feed.n", """{"form":1,"name":"New","created":3,"facets":[{"kind":"MEDIA","id":"VIDEOS","weight":2}],"color":"red"}"""))
        assertEquals(SavedView("n", "New", ViewQuery(listOf(VIDEOS)), 3), views.views(ViewSurface.FEED).first { it.isNotEmpty() }.single())
        views.rename(ViewSurface.FEED, "n", "Newer")
        assertEquals("""{"form":1,"name":"Newer","created":3,"facets":[{"kind":"MEDIA","id":"VIDEOS","weight":2}],"color":"red"}""", graph.stored("n"))
        views.update(ViewSurface.FEED, "n", ViewQuery(mode = "INBOX"))
        val stored = graph.stored("n").orEmpty()
        assertTrue(""""color":"red"""" in stored, stored)
        assertEquals(ViewQuery(mode = "INBOX"), savedViewOf("n", stored)?.query)
    }

    @Test fun aRowThatIsNoViewIsLeftOutAndKept() = runTest {
        val graph = testGraph()
        val broken = listOf("x", "[1]", "{}", """{"name":" "}""", """{"name":["a"]}""")
        broken.forEachIndexed { n, value -> graph.db.settings().put(Setting("view.feed.$n", value)) }
        views(graph).create(ViewSurface.FEED, "Mine", ViewQuery())
        assertEquals(listOf("Mine"), views(graph).names(1))
        views(graph).update(ViewSurface.FEED, "0", QUERY)
        views(graph).update(ViewSurface.FEED, "1", QUERY)
        assertEquals("x", graph.stored("0"))
        assertEquals("[1]", graph.stored("1"))
    }

    @Test fun aFormOnlyANewerVersionKnowsIsListedAndNotReadable() {
        val newer = assertNotNull(savedViewOf("a", """{"form":2,"name":"Later","facets":[{"kind":"MEDIA","id":"VIDEOS"}]}"""))
        assertEquals("Later", newer.name)
        assertFalse(newer.readable)
        val odd = assertNotNull(savedViewOf("a", """{"form":1,"name":"Odd","facets":"all"}"""))
        assertEquals("Odd", odd.name)
        assertFalse(odd.readable)
        assertTrue(odd.fit(setOf("MEDIA")) { it }.blocked)
    }

    @Test fun aViewWhosePicksAreAllThereFits() {
        val fit = SavedView("a", "A", QUERY).fit(setOf("MEDIA", GROUP_FACET, "SOURCE")) { it }
        assertEquals(ViewFit(QUERY), fit)
        assertFalse(fit.blocked)
    }

    @Test fun aPickThatIsGoneIsToldAndOnlyAnEmptiedFacetBlocks() {
        val other = ViewFacet(GROUP_FACET, "8", name = "Sports")
        val left = ViewFacet(GROUP_FACET, "9", excluded = true, name = "Kids")
        val view = SavedView("a", "A", ViewQuery(listOf(VIDEOS, NEWS, other, left)))
        val kinds = setOf("MEDIA", GROUP_FACET)
        val one = view.fit(kinds) { f -> f.takeIf { it != NEWS } }
        assertEquals(listOf(NEWS), one.gone)
        assertEquals(listOf(VIDEOS, other, left), one.query.facets)
        assertFalse(one.blocked)
        assertFalse(view.fit(kinds) { f -> f.takeIf { it != left } }.blocked)
        val none = view.fit(kinds) { f -> f.takeIf { it != NEWS && it != other } }
        assertTrue(none.blocked, "a view of two groups that are gone would read as every group")
    }

    @Test fun onlyWhatWouldNotWidenTheViewCanBeRemoved() {
        val other = ViewFacet(GROUP_FACET, "8", name = "Sports")
        val left = ViewFacet(GROUP_FACET, "9", excluded = true, name = "Kids")
        val source = ViewFacet("SOURCE", "old", name = "Old site")
        val kinds = setOf("MEDIA", GROUP_FACET, "SOURCE")
        val view = SavedView("a", "A", ViewQuery(listOf(VIDEOS, NEWS, other, left, source)))
        assertEquals(listOf(NEWS, left), view.fit(kinds) { f -> f.takeIf { it !in listOf(NEWS, left, source) } }.removable, "the source is the only one the view shows")
        assertEquals(listOf(left), view.fit(kinds) { f -> f.takeIf { it !in listOf(NEWS, other, left) } }.removable)
        assertEquals(emptyList(), view.fit(setOf("MEDIA", GROUP_FACET)) { null }.removable, "a view of a newer version is never changed")
    }

    @Test fun removedPicksLeaveTheViewAndTheRestOfItStays() = runTest {
        val graph = testGraph()
        val views = views(graph)
        graph.db.settings().put(Setting("view.feed.n", """{"form":1,"name":"New","created":3,"facets":[{"kind":"SOURCE","id":"rss","weight":2},{"kind":"SOURCE","id":"old"},{"kind":"SOURCE","id":"rss","out":true}],"color":"red"}"""))
        views.removeFacets(ViewSurface.FEED, "n", listOf(ViewFacet("SOURCE", "old", name = "Old site"), ViewFacet("SOURCE", "rss", excluded = true)))
        assertEquals("""{"form":1,"name":"New","created":3,"facets":[{"kind":"SOURCE","id":"rss","weight":2}],"color":"red"}""", graph.stored("n"))
    }

    @Test fun removingPicksNeverLeavesAFacetTheViewShowsWithNone() = runTest {
        val graph = testGraph()
        val views = views(graph)
        val kids = ViewFacet(GROUP_FACET, "9", excluded = true)
        val id = views.create(ViewSurface.FEED, "A", ViewQuery(listOf(VIDEOS, NEWS, kids)))
        // why: another device can take the last other group out of the view between the question and the answer
        views.removeFacets(ViewSurface.FEED, id, listOf(NEWS, kids))
        assertEquals(listOf(VIDEOS, NEWS), savedViewOf(id, graph.stored(id).orEmpty())?.query?.facets)
    }

    @Test fun aFacetThisVersionDoesNotKnowBlocksTheView() {
        val fit = SavedView("a", "A", ViewQuery(listOf(VIDEOS, ViewFacet("MOOD", "calm")))).fit(setOf("MEDIA")) { it }
        assertTrue(fit.unreadable)
        assertTrue(fit.blocked)
        assertEquals(listOf(VIDEOS), fit.query.facets)
    }

    @Test fun aRenamedValueIsRenamedInTheViewsOfItsListOnly() = runTest {
        val views = views(testGraph())
        val cozy = ViewFacet("WORK_TAG", "Cozy")
        val a = views.create(ViewSurface.COLLECTION, "A", ViewQuery(listOf(cozy, ViewFacet("SOURCE", "Cozy"))))
        views.create(ViewSurface.FEED, "F", ViewQuery(listOf(cozy)))
        views.renameFacet(ViewSurface.COLLECTION, "WORK_TAG", "Cozy", "Calm")
        val renamed = views.views(ViewSurface.COLLECTION).first { l -> l.singleOrNull()?.query?.facets?.first()?.id == "Calm" }.single()
        assertEquals(a, renamed.id)
        assertEquals(listOf(ViewFacet("WORK_TAG", "Calm"), ViewFacet("SOURCE", "Cozy")), renamed.query.facets)
        assertEquals(listOf(cozy), views.views(ViewSurface.FEED).first { it.isNotEmpty() }.single().query.facets)
    }

    @Test fun aRenamedGroupIsRenamedInTheViewsThatPickIt() = runTest {
        val graph = testGraph()
        val views = views(graph)
        val news = graph.db.groups().insert(Group(name = "News", position = 0))
        val other = graph.db.groups().insert(Group(name = "Other", position = 1))
        val picks = listOf(ViewFacet(GROUP_FACET, "$news", name = "News"), ViewFacet(GROUP_FACET, "404", name = "news"), ViewFacet(GROUP_FACET, "$other", name = "Other"))
        views.create(ViewSurface.FEED, "A", ViewQuery(picks))
        graph.groups.rename(news, "World")
        val renamed = views.views(ViewSurface.FEED).first { l -> l.singleOrNull()?.query?.facets?.first()?.name == "World" }.single()
        assertEquals(listOf("$news" to "World", "$news" to "World", "$other" to "Other"), renamed.query.facets.map { it.id to it.name })
    }

    @Test fun aViewWritesNoOtherSetting() = runTest {
        val graph = testGraph()
        graph.prefs.set(boolPref("feed.hideWatched", PrefScope.SYNCED, false), true)
        val before = graph.db.settings().list().map { it.key }.toSet()
        val id = views(graph).create(ViewSurface.FEED, "A", QUERY)
        assertEquals(before + "view.feed.$id", graph.db.settings().list().map { it.key }.toSet())
    }
}
