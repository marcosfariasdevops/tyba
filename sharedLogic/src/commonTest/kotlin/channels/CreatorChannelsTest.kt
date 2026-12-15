package io.gitlab.marcosfariasdev.tyba.sharedlogic.channels

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.channelLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.channelTargets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.creatorChannels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import kotlin.test.Test
import kotlin.test.assertEquals

class CreatorChannelsTest {
    private val a = CreatorRef("a", "Alpha")
    private val b = CreatorRef("b", "Beta")

    @Test fun aPlayItemKeepsEveryChannelTheSourceGives() {
        val play = Item("v", ContentType.VIDEO, "T", "https://e/v", creator = a, creators = listOf(a, b)).toPlayItem("src")
        assertEquals(listOf(a, b), play.creatorChannels())
    }

    @Test fun aPlayItemWithoutCreatorsFallsBackToItsSingleCreator() {
        val play = PlayItem("src", "v", ContentType.VIDEO, "T", "https://e/v", creatorId = "a", creatorName = "Alpha")
        assertEquals(listOf(a), play.creatorChannels())
    }

    @Test fun anItemWithoutAnyChannelHasNoChannels() {
        assertEquals(emptyList(), PlayItem("src", "v", ContentType.VIDEO, "T", "https://e/v").creatorChannels())
    }

    @Test fun theLabelJoinsTwoAndCountsTheRest() {
        assertEquals("", emptyList<CreatorRef>().channelLabel())
        assertEquals("Alpha", listOf(a).channelLabel())
        assertEquals("Alpha & Beta", listOf(a, b).channelLabel())
        assertEquals("Alpha +2", listOf(a, b, CreatorRef("c", "Gamma")).channelLabel())
    }

    @Test fun aCopyAddsItsOwnSourceChannel() {
        val copy = FeedItem("yt", "v", "ytc", "YT Channel", ContentType.VIDEO, "T", "https://e/v")
        assertEquals(
            listOf("rss" to "a", "yt" to "ytc"),
            channelTargets("rss", listOf(a), listOf(copy)).map { it.source to it.creator.id },
        )
    }

    @Test fun theSameChannelOnBothSourcesAppearsOnce() {
        val copy = FeedItem("rss", "v", "a", "Alpha", ContentType.VIDEO, "T", "https://e/v")
        assertEquals(1, channelTargets("rss", listOf(a), listOf(copy)).size)
    }
}
