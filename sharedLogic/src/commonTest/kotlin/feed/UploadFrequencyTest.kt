package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DAY_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HOUR_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.uploadFrequency
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UploadFrequencyTest {
    private fun uploads(creator: String, gap: Long, n: Int = 4) = (0 until n).map { FeedItem("a", "$creator-$it", creator, creator, ContentType.VIDEO, "t", "https://x/$creator/$it", publishedAtMillis = 1 + it * gap) }

    @Test fun bucketsFollowTheGap() {
        assertEquals(UploadFrequency.DAILY, uploadFrequency(DAY_MILLIS))
        assertEquals(UploadFrequency.DAILY, uploadFrequency(36 * HOUR_MILLIS))
        assertEquals(UploadFrequency.FEW_PER_WEEK, uploadFrequency(3 * DAY_MILLIS))
        assertEquals(UploadFrequency.WEEKLY, uploadFrequency(7 * DAY_MILLIS))
        assertEquals(UploadFrequency.WEEKLY, uploadFrequency(14 * DAY_MILLIS))
        assertEquals(UploadFrequency.RARELY, uploadFrequency(30 * DAY_MILLIS))
        assertEquals(UploadFrequency.RARELY, uploadFrequency(null))
    }

    @Test fun feedKeepsTheChosenFrequenciesAndStoresGapsOnWrite() = runBlocking<Unit> {
        val l = testGraph()
        val gaps = mapOf("daily" to DAY_MILLIS, "few" to 3 * DAY_MILLIS, "weekly" to 7 * DAY_MILLIS, "monthly" to 30 * DAY_MILLIS)
        l.db.subscriptions().insertIgnore((gaps.keys + "new").map { Subscription("a", it, it) })
        for ((c, gap) in gaps) l.feedWrites.store(uploads(c, gap))
        l.feedWrites.store(uploads("new", DAY_MILLIS, n = 2))
        assertEquals(30 * DAY_MILLIS, l.db.subscriptions().get("a", "monthly")?.uploadGapMillis)
        assertNull(l.db.subscriptions().get("a", "new")?.uploadGapMillis)

        suspend fun creators(vararg f: UploadFrequency) = l.feed.items(FeedFilter(frequencies = f.toSet())).first().map { it.creatorId }.toSet()
        assertEquals(setOf("daily"), creators(UploadFrequency.DAILY))
        assertEquals(setOf("few", "weekly"), creators(UploadFrequency.FEW_PER_WEEK, UploadFrequency.WEEKLY))
        assertEquals(setOf("monthly", "new"), creators(UploadFrequency.RARELY))
        assertEquals(gaps.keys + "new", creators())
    }

    @Test fun allGapsFollowTheFeed() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "c", "c")))
        l.db.feed().upsertAll(uploads("c", 7 * DAY_MILLIS))
        l.feedWrites.storeAllUploadGaps()
        assertEquals(7 * DAY_MILLIS, l.db.subscriptions().get("a", "c")?.uploadGapMillis)
    }
}
