package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Converters
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toFeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toQueueEntry
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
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
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(sub))
        lib.db.feed().upsertAll(listOf(item.toFeedItem(sub, 0)))
        assertEquals(sizes, lib.db.feed().get("ext", "i")!!.thumbnails)
    }
}
