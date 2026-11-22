package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ItemStatusTest {
    private fun history(pos: Long = 0, dur: Long? = null, finished: Boolean = false) = HistoryEntry(
        "s", "i", ContentType.VIDEO, "T", "u", positionMillis = pos, durationMillis = dur, lastWatchedAtMillis = 1, finished = finished,
    )

    private fun download(status: DownloadStatus, id: String = "i") = DownloadEntry(
        "s", id, ContentType.VIDEO, "T", "u", kind = DownloadKind.MANUAL, status = status, createdAtMillis = 1,
    )

    @Test fun noneForUnknownItem() = runTest {
        assertEquals(ItemStatus.NONE, testLibrary().itemStatus("s", "i").first())
    }

    @Test fun historyGivesWatchedAndProgress() = runTest {
        val lib = testLibrary()
        lib.db.history().upsert(history(30_000, 60_000))
        assertEquals(ItemStatus(false, 0.5f), lib.itemStatus("s", "i").first { it != ItemStatus.NONE })
        lib.db.history().upsert(history(30_000, 60_000, finished = true))
        assertEquals(ItemStatus(true, 1f), lib.itemStatus("s", "i").first { it.watched })
        lib.db.history().upsert(history(30_000, null))
        assertNull(lib.itemStatus("s", "i").first { !it.watched }.progress)
    }

    @Test fun doneDownloadIsDownloaded() = runTest {
        val lib = testLibrary()
        for (s in DownloadStatus.entries) {
            lib.db.downloads().upsert(download(s, "i-$s"))
            if (s == DownloadStatus.DONE) {
                assertEquals(true, lib.itemStatus("s", "i-$s").first { it.downloaded }.downloaded)
            } else {
                // a non-DONE row looks like no row: a DONE sentinel written after it proves the lookup has seen it
                lib.db.downloads().upsert(download(DownloadStatus.DONE, "sentinel-$s"))
                lib.itemStatus("s", "sentinel-$s").first { it.downloaded }
                assertEquals(false, lib.itemStatus("s", "i-$s").first().downloaded, "$s")
            }
        }
    }

    @Test fun updatesOnChange() = runTest {
        val lib = testLibrary()
        val seen = Channel<ItemStatus>(Channel.UNLIMITED)
        backgroundScope.launch { lib.itemStatus("s", "i").collect { seen.send(it) } }
        // why: the lookup is a StateFlow, which skips values a slow collector missed, so the first write waits until NONE was seen
        assertEquals(ItemStatus.NONE, seen.receive())
        lib.db.history().upsert(history(30_000, 60_000))
        assertEquals(ItemStatus(false, 0.5f), seen.receive())
        lib.db.history().upsert(history(30_000, 60_000).copy(lastWatchedAtMillis = 2))
        lib.db.history().delete("s", "i")
        assertEquals(ItemStatus.NONE, seen.receive())
    }

    @Test fun watchProgressTable() {
        assertEquals(1f, watchProgress(true, 0, null))
        assertEquals(0.25f, watchProgress(false, 15, 60))
        assertNull(watchProgress(false, 0, 60))
        assertNull(watchProgress(false, 10, null))
    }
}
