package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ThumbnailSizesTest {
    private val sizes = listOf(SizedImage("t320", 320), SizedImage("t640", 640))
    private val item = Item(id = "i", type = ContentType.VIDEO, title = "T", url = "u", thumbnail = "t640", thumbnails = sizes)
    private val sub = Subscription("ext", "c", "C")

    @Test fun anItemKeepsItsSizesThroughEveryConversion() {
        val play = item.toPlayItem("ext")
        assertEquals(sizes, play.thumbnails)
        assertEquals(sizes, play.toQueueEntry(0).toPlayItem().thumbnails)
        assertEquals(sizes, item.toFeedItem(sub, 0).thumbnails)
    }

    @Test fun converterRoundTripsAndReadsBadJsonAsNone() {
        val c = Converters()
        assertEquals(sizes, c.toSizes(c.fromSizes(sizes)))
        assertEquals(emptyList(), c.toSizes("not json"))
    }

    @Test fun aStoredFeedItemKeepsItsSizes() = runTest {
        val lib = testLibrary()
        lib.db.subscriptions().insertIgnore(listOf(sub))
        lib.db.feed().upsertAll(listOf(item.toFeedItem(sub, 0)))
        assertEquals(sizes, lib.db.feed().get("ext", "i")!!.thumbnails)
    }
}
