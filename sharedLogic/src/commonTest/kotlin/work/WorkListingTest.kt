package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SectionReads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfState
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

private val server = WorkKey("server", "s")
private val harbor = WorkKey("harbor", "h")
private val header = Series("s", "Show", "https://example.org/s", type = ContentType.VIDEO)

private fun entry(key: WorkKey, id: String, sectionId: String, section: Int?, number: Int?, unavailable: String? = null) = Item(
    id,
    ContentType.VIDEO,
    "${key.source} $id",
    "https://example.org/$id",
    entry = EntryRef(key.seriesId, "Show", sectionId, section, number?.toDouble()),
    unavailable = unavailable,
)

private val serverSections = listOf(Section("sp", "Specials", 0), Section("a", "Season 1", 1))
private val harborSections = listOf(Section("1", "", 1), Section("2", "Year two", 2), Section("x", "Extras"))

/** The page of a work of several sources, as one series (ADR 0030). */
class WorkListingTest {
    // why: both sources use the ids e1 and e2, for other entries
    private val ofServer = listOf(entry(server, "sp1", "sp", 0, 1), entry(server, "e1", "a", 1, 1), entry(server, "e2", "a", 1, 2))
    private val ofHarbor = listOf(entry(harbor, "e2", "1", 1, 1), entry(harbor, "e1", "2", 2, 1), entry(harbor, "clip", "x", null, null))

    private fun listing(vararg order: WorkKey = arrayOf(server, harbor)): WorkListing {
        val listed = mapOf(server to Listed(ofServer, null, serverSections), harbor to Listed(ofHarbor, null, harborSections))
        return WorkListing(workEntries(order.toList(), listed, emptyMap()), header)
    }

    private suspend fun TestGraph.watch(source: String, id: String, at: Long, finished: Boolean) = db.history().upsert(HistoryEntry(source, id, ContentType.VIDEO, id, "https://example.org/$id", lastWatchedAtMillis = at, finished = finished))

    // why: a parameter with the default, because detekt's InjectDispatcher flags Dispatchers.Default used in a body
    private suspend fun TestGraph.shelf(work: WorkListing, chosen: String? = null, dispatcher: CoroutineDispatcher = Dispatchers.Default, until: (ShelfState) -> Boolean): ShelfState {
        val scope = CoroutineScope(dispatcher.limitedParallelism(1) + SupervisorJob())
        return try {
            val sections = seriesRepository.sections(scope, server.source, server.seriesId, chosenVolume = chosen, selectable = true)
            sections.show(work.series, work)
            assertEquals(work, sections.state.value.work)
            withTimeout(10_000) { sections.state.map { it.shelf }.filterNotNull().flatMapLatest { it.state }.first(until) }
        } finally {
            scope.cancel()
        }
    }

    @Test fun theSectionsOfEverySourceAreListedOnceWithTheSpecialsLast() {
        assertEquals(listOf("Season 1" to 2, "Year two" to 1, "Specials" to 1, "Extras" to 1), listing().series.sections.map { it.title to it.entryCount })
    }

    @Test fun theOnlySectionOfASourceDoesNotNameTheWorksPart() {
        val entries = workEntries(listOf(server), mapOf(server to Listed(listOf(entry(server, "e1", "all", null, 1)), null, listOf(Section("all", "Episodes")))), emptyMap())
        assertEquals(listOf(""), WorkListing(entries, header).series.sections.map { it.title })
    }

    @Test fun anEntryOfTwoSourcesIsOneRowThatThePreferredSourcePlays() = runBlocking<Unit> {
        val l = testGraph()
        for ((order, plays) in listOf(listOf(server, harbor) to "server e1", listOf(harbor, server) to "harbor e2")) {
            val work = listing(*order.toTypedArray())
            val open = l.shelf(work) { it.open?.complete == true }.open!!
            assertEquals(2, open.entries.size)
            assertEquals(order.map { it.source }, open.entries.first().itemIds.map { work.play(it)?.source })
            assertEquals(plays, work.play(open.entries.first().shown.id)?.title)
            assertEquals(order.first(), work.sourceOf(open.entries.first().shown.id))
        }
    }

    @Test fun anItemHasItsIdHereAndBack() {
        val work = listing()
        val play = work.play("harbor\ne1")!!
        assertEquals("harbor" to "e1", play.source to play.itemId)
        assertEquals(EntryRef("h", "Show", "2", 2, 1.0), play.entry)
        assertEquals("harbor\ne1", work.idOf("harbor", "e1"))
        assertEquals(EntryRef("s", "Show", "work:2", 2, 1.0), work.placeOf(play))
        assertNull(work.idOf("harbor", "gone"))
        assertNull(work.play("gone"))
    }

    @Test fun theCopiesOfAnEntryAreGivenTogetherThePreferredFirst() {
        val entries = listing(harbor, server).entries.map { all -> all.map { it.title } }
        assertEquals(listOf(listOf("harbor e2", "server e1"), listOf("server e2"), listOf("harbor e1"), listOf("server sp1"), listOf("harbor clip")), entries)
    }

    @Test fun anEntryWatchedOnOneSourceIsWatchedForTheWork() = runBlocking<Unit> {
        val l = testGraph()
        l.watch("harbor", "e2", 1, finished = true)
        val shelf = l.shelf(listing()) { it.open?.run { complete == true && finished == 1 } == true && it.continuing != null }
        assertEquals(listOf(1, 0, 0, 0), shelf.volumes.map { it.finished })
        assertEquals("server\ne2", shelf.continuing, "the next entry is played from the preferred source")
        val reads = listing().over(l.seriesRepository).sectionReads("server", "s").first()
        assertEquals(SectionReads(1, false), reads["work:1"])
    }

    @Test fun thePageGoesOnFromTheSourceLastWatchedAndPastWhatCannotOpen() = runBlocking<Unit> {
        val l = testGraph()
        l.watch("server", "e1", 1, finished = true)
        l.watch("harbor", "e2", 2, finished = false)
        val merged = listing().over(l.seriesRepository)
        assertEquals("harbor\ne2", merged.entryToContinue("server", "s")?.itemId)

        val gone = Listed(ofServer.map { if (it.id == "e2") it.copy(unavailable = "gone") else it }, null, serverSections)
        val work = WorkListing(workEntries(listOf(server, harbor), mapOf(server to gone, harbor to Listed(ofHarbor, null, harborSections)), emptyMap()), header)
        l.watch("harbor", "e2", 3, finished = true)
        assertEquals("harbor\ne1", work.over(l.seriesRepository).entryToContinue("server", "s")?.itemId)
    }

    @Test fun nothingWatchedIsNothingToContinue() = runBlocking<Unit> {
        assertNull(listing().over(testGraph().seriesRepository).entryToContinue("server", "s"))
    }

    @Test fun anOwnVolumeKeepsTheIdsOfTheSources() = runBlocking<Unit> {
        val l = testGraph()
        val merged = listing().over(l.seriesRepository)
        val made = merged.addCustomVolume("server", "s", "Mine", itemIds = listOf("server\ne1", "harbor\ne2"))
        assertEquals(listOf("e1", "e2"), made.itemIds)
        merged.updateCustomVolume(made.copy(itemIds = listOf("server\ne2", "kept")))
        assertEquals(listOf("e2", "kept"), l.seriesRepository.customVolumes("server", "s").first().single().itemIds)
        assertEquals(listOf("server\ne2", "kept"), merged.customVolumes("server", "s").first().single().itemIds)

        val other = merged.addCustomVolume("server", "s", "Other")
        merged.moveToCustomVolume("server", "s", other.id, listOf("harbor\nclip"))
        assertEquals(listOf("harbor\nclip"), merged.customVolumes("server", "s").first().last().itemIds)
        val shelf = l.shelf(listing()) { s -> s.volumes.any { it.custom?.title == "Mine" && it.entries.size == 1 } }
        assertEquals(listOf("Mine", "Other", null), shelf.volumes.map { it.custom?.title })
    }

    @Test fun twoListingsOfTheSameEntriesAreEqual() {
        assertEquals(listing(), listing())
        assertEquals(listing().hashCode(), listing().hashCode())
        assertNotEquals(listing(), listing(harbor, server))
    }
}
