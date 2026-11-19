package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.download.DownloadChoice
import io.gitlab.marcosfariasdev.tyba.core.download.UNAVAILABLE_ERROR
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals

class ItemActionsTest {
    private fun item(type: ContentType = ContentType.VIDEO) = PlayItem("s", "i", type, "T", "u")

    private fun row(status: DownloadStatus, error: String? = null) = DownloadEntry(
        "s", "i", ContentType.VIDEO, "T", "u", kind = DownloadKind.MANUAL, status = status, error = error, createdAtMillis = 1,
    )

    @Test fun table() {
        val single = DownloadChoice.Single(Stream("u", StreamKind.PROGRESSIVE))
        val none = emptySet<BuiltinPlaylist>()
        fun offer(o: DownloadOffer?) = ItemActions(download = o)
        val cases = listOf(
            itemActions(item(), none, null) to offer(DownloadOffer.AVAILABLE),
            itemActions(item(ContentType.LIVE), none, null) to offer(null),
            itemActions(item(), none, null, live = true) to offer(null),
            itemActions(item(), none, row(DownloadStatus.DONE)) to offer(DownloadOffer.DONE),
            itemActions(item(), none, null, offline = true) to offer(DownloadOffer.DONE),
            itemActions(item(), none, row(DownloadStatus.QUEUED)) to offer(DownloadOffer.QUEUED),
            itemActions(item(), none, row(DownloadStatus.RUNNING)) to offer(DownloadOffer.QUEUED),
            itemActions(item(), none, row(DownloadStatus.PAUSED)) to offer(DownloadOffer.QUEUED),
            itemActions(item(), none, row(DownloadStatus.FAILED)) to offer(DownloadOffer.RETRY),
            itemActions(item(), none, row(DownloadStatus.MISSING)) to offer(DownloadOffer.RETRY),
            itemActions(item(), none, row(DownloadStatus.FAILED, UNAVAILABLE_ERROR)) to offer(DownloadOffer.UNAVAILABLE),
            itemActions(item(), none, null, choice = DownloadChoice.Unavailable) to offer(DownloadOffer.UNAVAILABLE),
            itemActions(item(), none, null, choice = single) to offer(DownloadOffer.AVAILABLE),
            itemActions(item(), setOf(BuiltinPlaylist.LIKED, BuiltinPlaylist.WATCH_LATER), null) to
                ItemActions(liked = true, disliked = false, watchLater = true),
        )
        cases.forEachIndexed { i, (got, want) -> assertEquals(want, got, "case $i") }
    }

    @Test fun flowFollowsLibrary() = runTest {
        val lib = testLibrary()
        val seen = mutableListOf<ItemActions>()
        backgroundScope.launch { lib.itemActions(item()).toList(seen) }
        suspend fun await(n: Int) { while (seen.size < n) yield() }
        await(1)
        lib.toggleBuiltin(BuiltinPlaylist.LIKED, item())
        await(2)
        lib.db.downloads().upsert(row(DownloadStatus.QUEUED))
        await(3)
        lib.db.downloads().upsert(row(DownloadStatus.DONE))
        await(4)
        yield()
        assertEquals(
            listOf(
                ItemActions(),
                ItemActions(liked = true),
                ItemActions(liked = true, download = DownloadOffer.QUEUED),
                ItemActions(liked = true, download = DownloadOffer.DONE),
            ),
            seen.toList(),
        )
    }
}
