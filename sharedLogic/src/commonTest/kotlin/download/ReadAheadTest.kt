package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private fun ref(series: String = "A") = EntryRef(series, "Series $series", "1", 1, 1.0)

private fun item(id: String, entry: EntryRef? = ref()) = Item(id, ContentType.COMIC, "Chapter $id", "u", entry = entry)

private fun row(
    id: String,
    source: String = "s",
    series: String? = "A",
    type: ContentType = ContentType.COMIC,
    status: DownloadStatus = DownloadStatus.DONE,
    kind: DownloadKind = DownloadKind.MANUAL,
    pinned: Boolean = false,
) = DownloadEntry(
    source, id, type, "Title $id", "u", kind = kind, status = status, pinned = pinned, createdAtMillis = 1,
    entry = series?.let { EntryRef(it, "Series $it", "1", 1, 1.0) },
)

class ReadAheadTest {
    private class Chain(val chain: Map<String, Item?>) {
        val calls = mutableListOf<Pair<EntryRef, String>>()
        suspend fun next(r: EntryRef, id: String): Item? {
            calls += r to id
            return chain[id]
        }
    }

    @Test fun returnsExactlyCountChaptersInOrder() = runTest {
        val c = Chain(mapOf("c1" to item("c2"), "c2" to item("c3"), "c3" to item("c4"), "c4" to item("c5")))
        assertEquals(listOf("c2", "c3", "c4"), chaptersAhead("c1", ref(), 3, c::next).map { it.id })
        assertEquals(listOf("c1", "c2", "c3"), c.calls.map { it.second })
    }

    @Test fun eachStepGetsTheEntryOfTheChapterBefore() = runTest {
        val r0 = ref("R0")
        val r2 = ref("R2")
        val r3 = ref("R3")
        val c = Chain(mapOf("c1" to item("c2", r2), "c2" to item("c3", r3), "c3" to item("c4", ref("R4"))))
        chaptersAhead("c1", r0, 3, c::next)
        assertEquals(listOf(r0, r2, r3), c.calls.map { it.first })
    }

    @Test fun fallsBackToThePreviousRefWhenAnItemHasNoEntry() = runTest {
        val r0 = ref("R0")
        val r3 = ref("R3")
        val c = Chain(mapOf("c1" to item("c2", null), "c2" to item("c3", r3), "c3" to item("c4", null)))
        chaptersAhead("c1", r0, 3, c::next)
        assertEquals(listOf(r0, r0, r3), c.calls.map { it.first })
    }

    @Test fun stopsAtTheEnd() = runTest {
        val c = Chain(mapOf("c1" to item("c2"), "c2" to item("c3"), "c3" to null))
        assertEquals(listOf("c2", "c3"), chaptersAhead("c1", ref(), 5, c::next).map { it.id })
        assertEquals(3, c.calls.size)
    }

    @Test fun stopsWhenNextRepeatsTheCurrentChapter() = runTest {
        val c = Chain(mapOf("c1" to item("c2"), "c2" to item("c1")))
        assertEquals(listOf("c2"), chaptersAhead("c1", ref(), 5, c::next).map { it.id })
    }

    @Test fun stopsWhenNextRepeatsAnEarlierReturnedChapter() = runTest {
        val c = Chain(mapOf("c1" to item("c2"), "c2" to item("c3"), "c3" to item("c2")))
        assertEquals(listOf("c2", "c3"), chaptersAhead("c1", ref(), 5, c::next).map { it.id })
        assertEquals(3, c.calls.size)
    }

    @Test fun countZeroReturnsNothingWithoutCallingNext() = runTest {
        val c = Chain(mapOf("c1" to item("c2")))
        assertEquals(emptyList(), chaptersAhead("c1", ref(), 0, c::next))
        assertEquals(0, c.calls.size)
    }

    @Test fun negativeCountReturnsNothingWithoutCallingNext() = runTest {
        val c = Chain(mapOf("c1" to item("c2")))
        assertEquals(emptyList(), chaptersAhead("c1", ref(), -3, c::next))
        assertEquals(0, c.calls.size)
    }

    @Test fun exceptionsFromNextPropagate() = runTest {
        val e = runCatching { chaptersAhead("c1", ref(), 2) { _, _ -> error("boom") } }.exceptionOrNull()
        assertEquals("boom", e?.message)
    }

    private fun pick(rows: List<DownloadEntry>, finished: Set<String> = rows.map { downloadKey(it.source, it.itemId) }.toSet()) = readToDelete(rows, "s", "A", "cur", finished).map { it.itemId }

    @Test fun picksAFinishedDoneRowOfTheSeries() {
        assertEquals(listOf("c1"), pick(listOf(row("c1"))))
    }

    @Test fun keepsTheOrderOfTheRows() {
        assertEquals(listOf("c3", "c1", "c2"), pick(listOf(row("c3"), row("c1"), row("c2"))))
    }

    @Test fun picksManualAndArchiveRows() {
        assertEquals(listOf("m", "a"), pick(listOf(row("m", kind = DownloadKind.MANUAL), row("a", kind = DownloadKind.ARCHIVE))))
    }

    @Test fun skipsAnotherSource() {
        assertEquals(emptyList(), pick(listOf(row("c1", source = "other"))))
    }

    @Test fun skipsAnotherSeries() {
        assertEquals(emptyList(), pick(listOf(row("c1", series = "B"))))
    }

    @Test fun skipsARowWithNoEntry() {
        assertEquals(emptyList(), pick(listOf(row("c1", series = null))))
    }

    @Test fun skipsABook() {
        assertEquals(emptyList(), pick(listOf(row("c1", type = ContentType.BOOK))))
    }

    @Test fun skipsAVideo() {
        assertEquals(emptyList(), pick(listOf(row("c1", type = ContentType.VIDEO))))
    }

    @Test fun skipsARowThatIsNotDone() {
        assertEquals(emptyList(), pick(listOf(row("r", status = DownloadStatus.RUNNING), row("q", status = DownloadStatus.QUEUED))))
    }

    @Test fun skipsAPinnedRow() {
        assertEquals(emptyList(), pick(listOf(row("c1", pinned = true))))
    }

    @Test fun skipsARowNotFinished() {
        assertEquals(listOf("c2"), pick(listOf(row("c1"), row("c2")), finished = setOf(downloadKey("s", "c2"))))
    }

    @Test fun finishedIsMatchedBySourceAndItemId() {
        assertEquals(emptyList(), pick(listOf(row("c1")), finished = setOf("c1", downloadKey("other", "c1"))))
    }

    @Test fun skipsTheCurrentChapter() {
        assertEquals(listOf("c1"), pick(listOf(row("cur"), row("c1"))))
    }

    @Test fun prefDefaults() = runTest {
        val lib = testLibrary()
        assertEquals(0, lib.pref(DownloadAheadPref).first())
        assertFalse(lib.pref(DeleteReadPref).first())
    }

    @Test fun prefKeysAreTheSettingNames() {
        assertEquals(DOWNLOAD_AHEAD_SETTING, DownloadAheadPref.key)
        assertEquals(DELETE_READ_SETTING, DeleteReadPref.key)
    }

    @Test fun prefsRoundTrip() = runTest {
        val lib = testLibrary()
        lib.set(DownloadAheadPref, 4)
        assertEquals(4, lib.pref(DownloadAheadPref).first())
        lib.set(DownloadAheadPref, MAX_DOWNLOAD_AHEAD)
        assertEquals(MAX_DOWNLOAD_AHEAD, lib.pref(DownloadAheadPref).first())
        lib.set(DeleteReadPref, true)
        assertTrue(lib.pref(DeleteReadPref).first())
    }

    @Test fun invalidAheadValuesReadAsTheDefault() = runTest {
        val lib = testLibrary()
        for (raw in listOf("bogus", "-1", (MAX_DOWNLOAD_AHEAD + 1).toString(), "2.5", "")) {
            lib.db.settings().put(Setting(DownloadAheadPref.key, raw))
            assertEquals(0, lib.pref(DownloadAheadPref).first(), "raw '$raw'")
        }
    }
}
