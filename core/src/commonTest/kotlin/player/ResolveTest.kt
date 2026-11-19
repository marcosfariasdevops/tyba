package io.gitlab.marcosfariasdev.tyba.core.player

import io.gitlab.marcosfariasdev.tyba.core.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.core.download.encodeDetail
import io.gitlab.marcosfariasdev.tyba.core.library.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.core.library.DownloadKind
import io.gitlab.marcosfariasdev.tyba.core.library.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.core.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ResolveTest {
    private val rss = PlayItem(RSS_SOURCE, "p", ContentType.PODCAST, "P", "https://x/p.mp3")

    @Test fun rssItemIsItsEnclosure() = runTest {
        val r = testLibrary().resolveMedia(rss)
        assertEquals("https://x/p.mp3", r.streams.streams.single().url)
        assertNull(r.detail); assertNull(r.partIndex); assertNull(r.local)
    }

    @Test fun localDownloadWinsUnlessForDownload() = runTest {
        val l = testLibrary()
        val f = kotlin.io.path.createTempDirectory().toFile().resolve("p.mp3").apply { writeText("x") }
        l.db.downloads().upsert(
            DownloadEntry(
                source = RSS_SOURCE, itemId = "p", type = ContentType.PODCAST, title = "P", url = "https://x/p.mp3", kind = DownloadKind.MANUAL,
                status = DownloadStatus.DONE, path = f.path, detailJson = encodeDetail(Detail(Item("p", ContentType.PODCAST, "P", "u"))), createdAtMillis = 1,
            ),
        )
        val local = l.resolveMedia(rss)
        assertNotNull(local.local)
        assertEquals(f.path, local.streams.streams.single().url)
        val remote = l.resolveMedia(rss, forDownload = true)
        assertNull(remote.local)
        assertEquals("https://x/p.mp3", remote.streams.streams.single().url)
    }

    @Test fun missingExtensionFails() = runTest {
        assertFailsWith<ExtensionRejected> { testLibrary().resolveMedia(PlayItem("ext.none", "v", ContentType.VIDEO, "T", "u")) }
    }
}
