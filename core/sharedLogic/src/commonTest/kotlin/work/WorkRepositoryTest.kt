package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val REPO = "https://repo.test/index.json"

// why: one bundle serves every source; an entry is "section.number", or a bare word for one with no number, and a source whose name the fake http refuses fails
private const val BUNDLE = """
const DATA = {
  home: { s1: ["1.1", "1.2"], s2: ["2.1"] },
  bare: { s1: ["1.1"], s2: ["2.1"] },
  other: { s1: ["1.2", "1.1"], s2: ["2.1", "2.2"], s3: ["3.1"], s0: ["extra"] },
};
globalThis.extension = {
  async series(id) { return { id, title: "Show", url: "https://example.org/" + id, sections: Object.keys(DATA[id]).map(s => ({ id: s, title: s, number: Number(s[1]) })) }; },
  async section(id, sectionId) {
    await http.get("https://example.org/" + id + "/" + sectionId);
    return { items: DATA[id][sectionId].map(e => {
      const n = e.split(".");
      return { id: id + e, type: "video", title: e, url: "https://example.org/" + id + e,
        entry: { seriesId: id, seriesTitle: "Show", sectionId, section: id === "bare" ? undefined : Number(sectionId[1]), number: n[1] ? Number(n[1]) : undefined } };
    }) };
  } };"""

private val home = WorkSourceInfo(WorkKey("se.a", "home"), "Show", "https://example.org/home", null, ContentType.VIDEO)
private val other = WorkSourceInfo(WorkKey("se.b", "other"), "Show", "https://example.org/other", null, ContentType.VIDEO)

/** The entries of a work over all its sources, and what another source would bring (ADR 0030). */
class WorkRepositoryTest {
    private val calls = copyOnWriteList<String>()

    /** What the url of a call that fails has in it. */
    private var broken: String? = null

    private suspend fun graph(): TestGraph {
        val keys = Keys()
        val l = testGraph(
            extensionHttp = HttpFetcher {
                calls.add(it.url)
                broken?.let { b -> check(b !in it.url) { "gone" } }
                HttpResponse(it.url, 200, emptyMap(), "{}")
            },
        )
        l.db.extensions().insertRepos(listOf(Repo(REPO, Base64.encode(keys.public))))
        for (id in listOf("se.a", "se.b")) {
            val mb = lenientJson.encodeToString(Manifest(id, id, "1.0.0", "2.0.0", listOf("example.org"), setOf(Capability.CREATOR), audience = Audience.GENERAL))
            l.db.extensions().upsertInstalled(InstalledExtension(id, REPO, id, "1.0.0", mb, BUNDLE, keys.sign(mb.encodeToByteArray(), BUNDLE.encodeToByteArray())))
        }
        return l
    }

    private val TestGraph.works get() = get<WorkRepository>()
    private val TestGraph.sources get() = get<WorkSourceRepository>()

    private suspend fun TestGraph.entries(key: WorkKey, until: (WorkEntries) -> Boolean = { !it.loading }) = withTimeout(10_000) { works.entries(key).first(until) }

    /** Each row as its place and the sources that have it. */
    private fun WorkEntries.shown() = rows.map { row -> (row.place?.let { "${it.section}.${it.number?.toInt()}" } ?: "-") + " " + row.sources.joinToString("+") { it.seriesId } }

    @Test fun aWorkOfOneSourceListsItsEntries() = runBlocking<Unit> {
        val entries = graph().entries(home.key)
        assertEquals(listOf("1.1 home", "1.2 home", "2.1 home"), entries.shown())
        assertEquals(listOf(SourceListing(home.key, 3)), entries.listings)
    }

    @Test fun anEntryWithNoSectionOfItsOwnGoesByTheNumberOfItsSection() = runBlocking<Unit> {
        val entries = graph().entries(WorkKey("se.a", "bare"))
        assertEquals(listOf("1.1 bare", "2.1 bare"), entries.shown())
        assertEquals(listOf(1, 2), entries.sections.values.single().map { it.number })
    }

    @Test fun theEntriesOfEverySourceAreListedOnceInOrder() = runBlocking<Unit> {
        val l = graph()
        l.sources.join(home, other)
        val shown = listOf("1.1 home+other", "1.2 home+other", "2.1 home+other", "2.2 other", "3.1 other", "- other")
        val entries = l.entries(other.key)
        assertEquals(shown, entries.shown())
        assertEquals(listOf(3, 6), entries.listings.map { it.entries })
        assertEquals("other1.1", entries.rows.first().copies.last().item.id)

        l.sources.reorder(home.key, listOf(other.key, home.key))
        assertEquals("1.1 other+home", l.entries(home.key).shown().first())
    }

    @Test fun anEntryPlacedByHandMovesWithoutReadingTheSourcesAgain() = runBlocking<Unit> {
        val l = graph()
        l.sources.join(home, other)
        withTimeout(10_000) {
            var read = 0
            l.works.entries(home.key).first { now ->
                if (!now.loading && read == 0) {
                    read = calls.size
                    l.sources.placeEntry(EntryKey("se.b", "other2.2"), "other", EntryPlace(2, 1.0))
                }
                now.shown().none { it.startsWith("2.2") } && !now.loading
            }
            assertEquals(read, calls.size)
        }
    }

    @Test fun aSourceThatFailsLeavesTheOthersAndIsReadAgain() = runBlocking<Unit> {
        val l = graph()
        l.sources.join(home, other)
        broken = "/other/"
        val retries = MutableSharedFlow<Unit>()
        withTimeout(10_000) {
            var failed: WorkEntries? = null
            val fixed = l.works.entries(home.key, retries).first { now ->
                if (failed == null && !now.loading) {
                    failed = now
                    broken = null
                    launch { retries.emit(Unit) }
                }
                !now.loading && now.listings.all { it.error == null }
            }
            val first = assertNotNull(failed)
            assertEquals(listOf("1.1 home", "1.2 home", "2.1 home"), first.shown())
            assertEquals(listOf(false, true), first.listings.map { it.error != null })
            assertEquals(6, fixed.rows.size)
        }
        assertEquals(1, calls.count { it.endsWith("/home/s1") }, "the source that answered is not read again")
    }

    @Test fun aRetryKeepsWhatIsShownUntilTheSourceAnswers() = runBlocking<Unit> {
        val l = graph()
        l.sources.join(home, other)
        // why: read once, so the source has pages to show when it fails
        l.entries(home.key)
        broken = "/other/"
        val retries = MutableSharedFlow<Unit>()
        val shown = mutableListOf<List<String>>()
        withTimeout(10_000) {
            var failed = false
            l.works.entries(home.key, retries).first { now ->
                if (failed) shown += now.shown()
                if (!failed && !now.loading) {
                    failed = true
                    broken = null
                    launch { retries.emit(Unit) }
                }
                failed && !now.loading && now.listings.all { it.error == null }
            }
        }
        assertEquals(setOf(6), shown.map { it.size }.toSet())
    }

    @Test fun aSourceThatFailsShowsWhatWasKept() = runBlocking<Unit> {
        val l = graph()
        l.entries(home.key)
        broken = "/home/"
        val entries = l.entries(home.key)
        assertEquals(listOf("1.1 home", "1.2 home", "2.1 home"), entries.shown())
    }

    @Test fun aPreviewTellsWhatASourceBringsAndWritesNothing() = runBlocking<Unit> {
        val l = graph()
        val preview = l.works.preview(home.key, other.key)
        assertEquals(listOf(3, 2, 1), listOf(preview.matched.size, preview.added.size, preview.unplaced.size))
        assertEquals(listOf(SectionPreview(0, 0, 0, 1), SectionPreview(1, 2, 0, 0), SectionPreview(2, 1, 1, 0), SectionPreview(3, 0, 1, 0)), preview.sections)
        assertEquals(emptyList(), l.db.workSources().listAll())
    }

    @Test fun aPreviewTellsThatASourceDidNotAnswer() = runBlocking<Unit> {
        val l = graph()
        broken = "/other/"
        val preview = l.works.preview(home.key, other.key)
        assertEquals(listOf(false, true), preview.entries.listings.map { it.error != null })
        assertTrue(preview.sections.isEmpty())
    }

    @Test fun anEntryKeptApartByHandIsListedAsPlacedAndNotAsWithoutAPlace() = runBlocking<Unit> {
        val l = graph()
        l.sources.placeEntry(EntryKey("se.b", "other1.1"), "other", EntryPlace(null, null))
        val preview = l.works.preview(home.key, other.key)
        assertEquals(listOf(2, 2, 1), listOf(preview.matched.size, preview.added.size, preview.unplaced.size))
        assertEquals(listOf("other1.1" to EntryPlace(null, null)), preview.byHand.map { it.item.id to it.place })
    }

    @Test fun aPreviewIsMatchedAgainWithThePlacesGivenSinceAndReadsNoSource() = runBlocking<Unit> {
        val l = graph()
        val before = l.works.preview(home.key, other.key)
        val read = calls.size
        val special = before.unplaced.single().copies.single().item.id
        assertEquals(emptyList(), before.byHand)

        val placed = before.withPlace(special, EntryPlace(1, 2.0))
        assertEquals(listOf(3, 2, 0), listOf(placed.matched.size, placed.added.size, placed.unplaced.size))
        assertEquals(listOf(special to EntryPlace(1, 2.0)), placed.byHand.map { it.item.id to it.place })
        assertEquals(home.key to "home1.2", placed.sameAs(special)?.let { it.source to it.item.id })
        assertEquals(null, before.withPlace(special, EntryPlace(1, 9.0)).sameAs(special), "no other entry has that number")

        assertEquals(before.sections, placed.withPlace(special, null).sections)
        assertEquals(read, calls.size)
        assertEquals(emptyList(), l.db.entryPlaces().listAll())
    }
}
