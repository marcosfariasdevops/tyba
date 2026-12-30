package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/backup.md: the subscription files for other video apps hold the YouTube channels and count the rest. */
class SubscriptionExportsTest {
    private val one = Subscription(YOUTUBE_SOURCE, "UC1", "One, \"the first\"")
    private val feed = Subscription(RSS_SOURCE, "https://www.youtube.com/feeds/videos.xml?channel_id=UC2", "Two")
    private val blog = Subscription(RSS_SOURCE, "https://blog.test/rss", "Blog")
    private val other = Subscription("peertube", "UC9", "Elsewhere")
    private val series = Subscription(YOUTUBE_SOURCE, "PL1", "A playlist", kind = SubscriptionKind.SERIES)
    private val handle = Subscription(YOUTUBE_SOURCE, "@name", "A handle")

    @Test fun theCsvHasTheColumnsOfTakeout() {
        val export = youtubeCsv(listOf(one, feed))
        assertEquals(
            "Channel Id,Channel Url,Channel Title\n" +
                "UC1,https://www.youtube.com/channel/UC1,\"One, \"\"the first\"\"\"\n" +
                "UC2,https://www.youtube.com/channel/UC2,Two\n",
            export.text,
        )
        assertEquals(2 to 0, export.channels to export.leftOut)
    }

    @Test fun whatIsNoYouTubeChannelIsLeftOutAndCounted() {
        val subs = listOf(one, feed, blog, other, series, handle)
        for (export in listOf(youtubeCsv(subs), newPipeJson(subs))) assertEquals(2 to 4, export.channels to export.leftOut)
    }

    @Test fun aChannelFollowedTwiceIsWrittenOnce() {
        val export = youtubeCsv(listOf(one, Subscription(RSS_SOURCE, "https://www.youtube.com/feeds/videos.xml?channel_id=UC1", "One again")))
        assertEquals(1 to 0, export.channels to export.leftOut)
    }

    @Test fun bothFilesReadBackAsTheSameChannels() {
        val channels = listOf("UC1" to "One, \"the first\"", "UC2" to "Two")
        assertEquals(channels, parseTakeout(youtubeCsv(listOf(one, feed)).text).subs.map { it.creatorId to it.name })
        assertEquals(channels, parseNewPipeJson(newPipeJson(listOf(one, feed)).text).subs.map { it.creatorId to it.name })
    }

    @Test fun theNewPipeFileHasTheFieldsOfNewPipe() = assertEquals(
        """{"app_version":"","app_version_int":0,"subscriptions":[{"service_id":0,"url":"https://www.youtube.com/channel/UC2","name":"Two"}]}""",
        newPipeJson(listOf(feed)).text,
    )

    @Test fun anExportCanHoldOneGroup() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(one, feed, blog))
        val group = lib.groups.create("Mine", members = listOf(feed.key, blog.key))
        lib.groups.create("Other", members = listOf(one.key))
        val csv = lib.backup.exportYouTubeCsv(group)
        assertEquals(listOf("UC2"), parseTakeout(csv.text).subs.map { it.creatorId })
        assertEquals(1, csv.leftOut)
        assertEquals(listOf("UC2"), parseNewPipeJson(lib.backup.exportNewPipeJson(group).text).subs.map { it.creatorId })
        assertEquals(2, lib.backup.exportNewPipeJson().channels)
        val opml = parseOpml(lib.backup.exportOpml(group))
        assertEquals(setOf("Two", "Blog"), opml.feeds.map { it.title }.toSet())
        assertEquals(listOf("Mine"), opml.folders.map { it.first })
    }
}
