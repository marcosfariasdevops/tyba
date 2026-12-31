package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SECTIONS_SRC = "test.ext"
private fun entry(id: String) = Item(id, ContentType.PODCAST, id.uppercase(), "u")

// why: a podcast keeps the section tabs (docs/library.md), so the holder pages its sections itself
private val show = Series("sr", "Show", "u", type = ContentType.PODCAST, sections = listOf(Section("s1", "S1", 1), Section("s2", "S2", 2)))

@OptIn(ExperimentalCoroutinesApi::class)
private class Rig(
    val chosenSection: String? = null,
    val cached: (String) -> List<Item>? = { null },
    val loader: suspend (String, Int) -> List<Item> = { _, _ -> listOf(entry("c1")) },
    val paging: suspend (SectionWalk) -> SectionWalk = { it },
    val cursor: String? = null,
) {
    private val threads = TestThreads()
    val dispatcher = threads.dispatcher.limitedParallelism(1)
    val scope = CoroutineScope(dispatcher + SupervisorJob())
    val library = testGraph()
    val loads = MutableStateFlow(emptyList<String>())
    val progressAsks = mutableListOf<List<String>>()
    val shelfScopes = mutableListOf<CoroutineScope>()
    val holder = SeriesSections(
        scope, library.seriesRepository, SECTIONS_SRC, chosenSection, null,
        cached = { ref -> cached(ref.sectionId!!)?.let { SectionWalk(library.seriesRepository, SECTIONS_SRC, ref, it, null) } },
        load = { w ->
            val id = w.ref.sectionId!!
            loads.update { it + id }
            SectionWalk(library.seriesRepository, SECTIONS_SRC, w.ref, loader(id, loads.value.count { it == id }), cursor)
        },
        next = paging,
        progressOf = { ids ->
            progressAsks += ids
            flowOf(emptyMap())
        },
        shelfOf = { s, _, series, chosen ->
            shelfScopes += s
            library.seriesRepository.shelf(s, SECTIONS_SRC, series, chosen)
        },
    )

    fun loadsOf(id: String) = loads.value.count { it == id }
    fun page(id: String) = holder.state.value.pages[id]
    suspend fun until(check: (SeriesSectionsState) -> Boolean) = withTimeout(5_000) { holder.state.first(check) }
    fun run(block: suspend Rig.() -> Unit) = try {
        runBlocking(dispatcher) { block() }
    } finally {
        scope.cancel()
        threads.close()
    }
}

class SeriesSectionsTest {
    @Test
    fun theCachedPageShowsThenTheFetchReplacesIt() {
        val gate = CompletableDeferred<Unit>()
        Rig(cached = { listOf(entry("c0")) }, loader = { _, _ ->
            gate.await()
            listOf(entry("c1"), entry("c2"))
        }).run {
            holder.show(show)
            until { it.pages["s1"] != null }
            assertEquals(listOf("c0"), page("s1")!!.items.map { it.itemId })
            assertEquals(-1, page("s1")!!.generation)
            gate.complete(Unit)
            until { it.pages["s1"]?.generation == 0 }
            assertEquals(listOf("c1", "c2"), page("s1")!!.items.map { it.itemId })
        }
    }

    @Test
    fun aRepeatedEntryShowsOnce() {
        Rig(loader = { _, _ -> listOf(entry("c1"), entry("c1"), entry("c2")) }).run {
            holder.show(show)
            until { it.pages["s1"]?.generation == 0 }
            assertEquals(listOf("c1", "c2"), page("s1")!!.items.map { it.itemId })
        }
    }

    @Test
    fun theOpenAndTheFirstSectionLoad() {
        Rig(chosenSection = "s2").run {
            holder.show(show)
            until { it.pages["s1"]?.generation == 0 && it.pages["s2"]?.generation == 0 }
            assertEquals(1, loadsOf("s2"))
            assertEquals(1, loadsOf("s1"))
            assertEquals("s2", holder.state.value.section?.id)
        }
    }

    @Test
    fun aPickedSectionTheSeriesLacksFallsBackToTheFirst() {
        Rig(chosenSection = "gone").run {
            holder.show(show)
            until { it.pages["s1"] != null }
            assertEquals("s1", holder.state.value.section?.id)
        }
    }

    @Test
    fun showingTheSameSeriesAgainFetchesNothing() {
        Rig().run {
            holder.show(show)
            holder.show(show)
            holder.select("s1")
            until { it.pages["s1"]?.generation == 0 }
            holder.select("s1")
            assertEquals(1, loadsOf("s1"))
        }
    }

    @Test
    fun aReloadMidFlightDoesNotFetchTwice() {
        val gate = CompletableDeferred<Unit>()
        Rig(loader = { _, n ->
            if (n == 1) gate.await()
            listOf(entry("c1"))
        }).run {
            holder.show(show)
            while (loadsOf("s1") < 1) kotlinx.coroutines.yield()
            val reloading = scope.launch { holder.reload() }
            kotlinx.coroutines.delay(100)
            assertEquals(1, loadsOf("s1"))
            assertTrue(reloading.isActive)
            gate.complete(Unit)
            withTimeout(5_000) { reloading.join() }
            assertEquals(1, loadsOf("s1"))
            holder.reload()
            assertEquals(2, loadsOf("s1"))
            assertEquals(2, page("s1")!!.generation)
        }
    }

    @Test
    fun anErrorKeepsThePreviousItems() {
        Rig(loader = { _, n -> if (n == 1) listOf(entry("c1"), entry("c2")) else throw IllegalStateException("boom") }).run {
            holder.show(show)
            until { it.pages["s1"]?.generation == 0 }
            holder.reload()
            assertEquals(listOf("c1", "c2"), page("s1")!!.items.map { it.itemId })
            assertEquals("boom", page("s1")!!.error)
            assertEquals(1, page("s1")!!.generation)
        }
    }

    @Test
    fun anErrorWithNothingLoadedKeepsTheCachedCopy() {
        Rig(cached = { listOf(entry("c0")) }, loader = { _, _ -> throw IllegalStateException("boom") }).run {
            holder.show(show)
            until { it.pages["s1"]?.error != null }
            assertEquals(listOf("c0"), page("s1")!!.items.map { it.itemId })
        }
    }

    @Test
    fun moreAppendsAndAFailureStopsPaging() {
        var fail = false
        lateinit var rig: Rig
        rig = Rig(
            cursor = "p2",
            paging = { w ->
                if (fail) throw IllegalStateException("down")
                SectionWalk(rig.library.seriesRepository, SECTIONS_SRC, w.ref, w.items + entry("c3"), "p3")
            },
        )
        rig.run {
            holder.show(show)
            until { it.pages["s1"]?.generation == 0 }
            holder.more("s1")
            until { it.pages["s1"]?.items?.lastOrNull()?.itemId == "c3" }
            fail = true
            holder.more("s1")
            until { it.pages["s1"]?.error != null }
            assertEquals(listOf("c1", "c3"), page("s1")!!.items.map { it.itemId })
            assertEquals("down", page("s1")!!.error)
            assertNull(page("s1")!!.next)
        }
    }

    @Test
    fun retryingALaterPageKeepsLoadedItemsAndRepeatsTheCursor() {
        val cursors = mutableListOf<String?>()
        var fail = true
        lateinit var rig: Rig
        rig = Rig(
            cursor = "p2",
            paging = { w ->
                cursors += w.cursor
                if (fail) {
                    fail = false
                    throw IllegalStateException("down")
                }
                SectionWalk(rig.library.seriesRepository, SECTIONS_SRC, w.ref, w.items + entry("c3"), "p3")
            },
        )
        rig.run {
            holder.show(show)
            until { it.pages["s1"]?.generation == 0 }
            holder.more("s1")
            until { it.pages["s1"]?.error != null }
            assertEquals(listOf("c1"), page("s1")!!.items.map { it.itemId })
            assertEquals("down", page("s1")!!.error)
            assertEquals(listOf<String?>("p2"), cursors)
            holder.retry("s1")
            until { state ->
                state.pages["s1"]?.error == null &&
                    (state.pages["s1"]?.items?.lastOrNull()?.itemId == "c3" || rig.loadsOf("s1") > 1)
            }
            assertEquals(listOf("c1", "c3"), page("s1")!!.items.map { it.itemId })
            assertEquals("p3", page("s1")!!.next)
            assertEquals(listOf<String?>("p2", "p2"), cursors)
            assertEquals(1, loadsOf("s1"))
        }
    }

    @Test
    fun loadingAllGoesOnWhileThePageOfAReplacedOneIsOnItsWay() {
        val gate = CompletableDeferred<Unit>()
        var asks = 0
        lateinit var rig: Rig
        rig = Rig(
            cursor = "p2",
            paging = { w ->
                if (++asks == 1) gate.await()
                SectionWalk(rig.library.seriesRepository, SECTIONS_SRC, w.ref, w.items + entry("c3"), null)
            },
        )
        rig.run {
            holder.show(show)
            until { it.pages["s1"]?.generation == 0 }
            holder.more("s1")
            while (asks < 1) kotlinx.coroutines.yield()
            holder.reload()
            holder.rest("s1")
            kotlinx.coroutines.yield()
            gate.complete(Unit)
            until { it.loadingRest.isEmpty() }
            assertEquals(listOf("c1", "c3"), page("s1")!!.items.map { it.itemId })
            assertNull(page("s1")!!.next)
        }
    }

    @Test
    fun progressFollowsTheLoadedIds() {
        Rig(chosenSection = "s2", loader = { id, _ -> listOf(entry("$id-a"), entry("$id-b")) }).run {
            holder.show(show)
            until { it.pages["s1"]?.generation == 0 && it.pages["s2"]?.generation == 0 }
            withTimeout(5_000) { while (progressAsks.lastOrNull()?.size != 4) kotlinx.coroutines.delay(10) }
            assertEquals(setOf("s1-a", "s1-b", "s2-a", "s2-b"), progressAsks.last().toSet())
            assertEquals(4, progressAsks.last().size)
        }
    }

    @Test
    fun theEntryToContinueHasItsProgressBeforeItsSectionLoads() {
        Rig(loader = { id, _ -> listOf(entry("$id-a")) }).run {
            holder.follow("s2-b")
            holder.show(show)
            until { it.pages["s1"]?.generation == 0 }
            withTimeout(5_000) { while (progressAsks.lastOrNull()?.size != 2) kotlinx.coroutines.delay(10) }
            assertEquals(listOf("s1-a", "s2-b"), progressAsks.last())
            assertEquals(0, loadsOf("s2"))
        }
    }

    @Test
    fun aComicHandsOverToItsShelfAndClosingCancelsIt() {
        Rig().run {
            holder.show(show.copy(type = ContentType.COMIC))
            until { it.shelf != null }
            assertEquals(0, loadsOf("s1"))
            assertEquals(1, shelfScopes.size)
            assertTrue(shelfScopes[0].isActive)
            holder.close()
            assertFalse(shelfScopes[0].isActive)
        }
    }

    @Test
    fun aChangedSeriesMakesANewShelf() {
        Rig().run {
            val comic = show.copy(type = ContentType.COMIC)
            holder.show(comic)
            holder.show(comic)
            assertEquals(1, shelfScopes.size)
            holder.show(comic.copy(title = "Other"))
            assertEquals(2, shelfScopes.size)
            assertFalse(shelfScopes[0].isActive)
            assertTrue(shelfScopes[1].isActive)
        }
    }

    @Test
    fun aVolumePickedAsTheShelfIsReplacedStaysChosen() {
        Rig().run {
            val comic = show.copy(type = ContentType.COMIC)
            holder.show(comic)
            val first = until { it.shelf != null }.shelf!!
            // why: nothing suspends between these, as when a work's listing arrives right after a tap
            first.open("s2")
            holder.show(comic.copy(contentRating = ContentRating.EROTICA))
            val second = holder.state.value.shelf!!
            assertEquals("s2", second.state.value.chosen)
            // why: the page draws the replaced shelf until its next frame, so a tap can still land there
            first.open("s1")
            assertEquals("s1", withTimeout(5_000) { second.state.first { it.chosen == "s1" } }.chosen)
        }
    }

    @Test
    fun aHeaderThatDiffersOnlyInItsTextKeepsTheShelf() {
        Rig().run {
            val comic = show.copy(type = ContentType.COMIC)
            holder.show(comic)
            holder.show(comic.copy(description = "New", ongoing = true))
            assertEquals(1, shelfScopes.size)
            assertTrue(shelfScopes[0].isActive)
        }
    }

    @Test
    fun aHeaderWithAnotherRatingAsksTheOpenSectionAgain() {
        Rig().run {
            holder.show(show)
            until { it.pages["s1"]?.generation == 0 }
            holder.show(show.copy(description = "New"))
            assertEquals(1, loadsOf("s1"))
            holder.show(show.copy(contentRating = ContentRating.EROTICA))
            until { it.pages["s1"]?.generation == 1 }
            assertEquals(2, loadsOf("s1"))
        }
    }

    @Test
    fun aVideoSeriesIsShelvedAndAMusicSeriesIsNot() {
        Rig().run {
            holder.show(show.copy(type = ContentType.VIDEO))
            val video = until { it.shelf != null }
            assertTrue(video.shelved)
            assertEquals(0, loadsOf("s1"))
        }
        Rig().run {
            holder.show(show.copy(type = ContentType.MUSIC))
            val music = until { it.pages["s1"] != null }
            assertFalse(music.shelved)
            assertNull(music.shelf)
        }
    }

    private val repository = testGraph().seriesRepository

    private fun SectionWalk.with(vararg ids: String, cursor: String? = null) = SectionWalk(repository, source, ref, items + ids.map(::entry), cursor)

    @Test
    fun theRestOfASectionLoadsInOneGo() {
        val gate = CompletableDeferred<Unit>()
        Rig(cursor = "p2", paging = {
            gate.await()
            if (it.cursor == "p2") it.with("c2", cursor = "p3") else it.with("c3")
        }).run {
            holder.show(show)
            until { it.pages["s1"]?.generation == 0 }
            holder.rest("s1")
            until { "s1" in it.loadingRest }
            gate.complete(Unit)
            until { it.loadingRest.isEmpty() }
            assertEquals(listOf("c1", "c2", "c3"), page("s1")!!.items.map { it.itemId })
            // why: nothing is left, so nothing starts
            holder.rest("s1")
            assertTrue(holder.state.value.loadingRest.isEmpty())
        }
    }

    @Test
    fun theRestWaitsForThePageOnItsWay() {
        val gate = CompletableDeferred<Unit>()
        val cursors = mutableListOf<String?>()
        Rig(cursor = "p2", paging = {
            cursors += it.cursor
            gate.await()
            if (it.cursor == "p2") it.with("c2", cursor = "p3") else it.with("c3")
        }).run {
            holder.show(show)
            until { it.pages["s1"]?.generation == 0 }
            holder.more("s1")
            holder.rest("s1")
            until { "s1" in it.loadingRest }
            assertEquals(listOf("c1"), page("s1")!!.items.map { it.itemId })
            gate.complete(Unit)
            until { it.loadingRest.isEmpty() }
            assertEquals(listOf("c1", "c2", "c3"), page("s1")!!.items.map { it.itemId })
            assertEquals(listOf<String?>("p2", "p3"), cursors)
        }
    }

    @Test
    fun aFailureOfTheRestKeepsWhatArrivedAndGoesOnFromThere() {
        var down = true
        Rig(cursor = "p2", paging = {
            if (it.cursor == "p2") {
                it.with("c2", cursor = "p3")
            } else {
                check(!down) { "boom" }
                it.with("c3")
            }
        }).run {
            holder.show(show)
            until { it.pages["s1"]?.generation == 0 }
            holder.rest("s1")
            until { it.pages["s1"]?.error != null && it.loadingRest.isEmpty() }
            assertEquals(listOf("c1", "c2"), page("s1")!!.items.map { it.itemId })
            assertNull(page("s1")!!.next)
            assertTrue(page("s1")!!.partial)
            down = false
            holder.rest("s1")
            until { it.pages["s1"]?.items?.size == 3 && it.loadingRest.isEmpty() }
            assertNull(page("s1")!!.error)
            assertFalse(page("s1")!!.partial)
        }
    }

    @Test
    fun pagesThatNeverEndStopAtTheCap() {
        var asked = 0
        Rig(cursor = "p0", paging = { it.with(cursor = "p${++asked}") }).run {
            holder.show(show)
            until { it.pages["s1"]?.generation == 0 }
            holder.rest("s1", maxPages = 3)
            until { it.loadingRest.isEmpty() }
            assertEquals(3, asked)
            assertTrue(page("s1")!!.partial)
        }
    }
}
