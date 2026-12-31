package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.encodeDetail
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ResolveTest {
    private val rss = PlayItem(RSS_SOURCE, "p", ContentType.PODCAST, "P", "https://x/p.mp3")

    @Test fun rssItemIsItsEnclosure() = runTest {
        val r = testGraph().streams.resolveMedia(rss)
        assertEquals("https://x/p.mp3", r.streams.streams.single().url)
        assertNull(r.detail)
        assertNull(r.partIndex)
        assertNull(r.local)
    }

    @Test fun localDownloadWinsUnlessForDownload() = runTest {
        val l = testGraph()
        val f = (tempDirectory() / "p.mp3").also { it.writeBytes("x".encodeToByteArray()) }.toString()
        l.db.downloads().upsert(
            DownloadEntry(
                source = RSS_SOURCE, itemId = "p", type = ContentType.PODCAST, title = "P", url = "https://x/p.mp3", kind = DownloadKind.MANUAL,
                status = DownloadStatus.DONE, path = f, detailJson = encodeDetail(Detail(Item("p", ContentType.PODCAST, "P", "u"))), createdAtMillis = 1,
            ),
        )
        val local = l.streams.resolveMedia(rss)
        assertNotNull(local.local)
        assertEquals(f, local.streams.streams.single().url)
        val remote = l.streams.resolveMedia(rss, forDownload = true)
        assertNull(remote.local)
        assertEquals("https://x/p.mp3", remote.streams.streams.single().url)
    }

    @Test fun missingExtensionFails() = runTest {
        assertFailsWith<ExtensionRejected> { testGraph().streams.resolveMedia(PlayItem("ext.none", "v", ContentType.VIDEO, "T", "u")) }
    }

    private val web = Stream("https://x/v.mp4", StreamKind.PROGRESSIVE)

    @Test fun extensionSubtitlesKeepOnlyWebAddresses() {
        val r = Streams(
            listOf(web),
            listOf("https://x/a.vtt", "file:///etc/passwd", "/home/u/.ssh/id_rsa", "content://x").map { Subtitle(it, "en") },
        ).fromExtension()
        assertEquals(listOf("https://x/a.vtt"), r.subtitles.map { it.url })
    }

    @Test fun extensionTranslateUrlMustBeWeb() {
        val r = Streams(
            listOf(web),
            listOf(Subtitle("https://x/a.vtt", "en", translateUrl = "file:///x?{lang}"), Subtitle("https://x/b.vtt", "en", translateUrl = "https://t/{lang}")),
        ).fromExtension()
        assertNull(r.subtitles[0].translateUrl)
        assertEquals("https://x/a.vtt", r.subtitles[0].url)
        assertEquals("https://t/{lang}", r.subtitles[1].translateUrl)
    }

    @Test fun extensionStreamMustBeWeb() {
        listOf("file:///etc/passwd", "/etc/passwd").forEach {
            assertFailsWith<ExtensionRejected> { Streams(listOf(Stream(it, StreamKind.PROGRESSIVE))).fromExtension() }
        }
        assertEquals("HTTPS://X/V.MP4", Streams(listOf(Stream("HTTPS://X/V.MP4", StreamKind.PROGRESSIVE))).fromExtension().streams.single().url)
    }
}
