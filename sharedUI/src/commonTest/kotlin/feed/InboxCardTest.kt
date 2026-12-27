package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxDiscovery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxGroupKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What decides how an Inbox card looks (docs/ui.md): how many stand side by side, which picture stands for the work and when a row names its number. */
class InboxCardTest {
    private val channel = InboxGroupKey.Publisher("rss", "alpha")
    private val series = InboxGroupKey.Series(WorkKey("rss", "work"))

    private fun event(id: String) = InboxEvent(
        source = "rss",
        itemId = id,
        creatorId = "alpha",
        creatorName = "Alpha",
        type = ContentType.COMIC,
        title = id,
        url = "u$id",
        thumbnail = "thumb-$id",
        entryKey = "rss:$id",
        subSource = "rss",
        subCreatorId = "alpha",
        generation = 0,
        firstSeenAtMillis = 1,
        discovery = InboxDiscovery.DATED,
    )

    @Test fun columnsFollowTheWidthAndTheTextSize() {
        assertEquals(1, inboxColumns(0.dp, 16.dp, 1f))
        assertEquals(1, inboxColumns(390.dp, 16.dp, 1f))
        assertEquals(2, inboxColumns(700.dp, 24.dp, 1f))
        assertEquals(3, inboxColumns(1176.dp, 24.dp, 1f))
        assertEquals(2, inboxColumns(1176.dp, 24.dp, 2f))
    }

    @Test fun aSeriesShowsItsPosterAndAChannelItsFirstEntry() {
        val entries = listOf(event("a"), event("b"))
        assertEquals(listOf("poster", "thumb-a"), inboxCovers(series, ContentType.COMIC, "poster", entries, blurred = false) { true })
        assertEquals(listOf("thumb-a", "avatar"), inboxCovers(channel, ContentType.COMIC, "avatar", entries, blurred = false) { true })
        assertEquals(listOf("avatar", "thumb-a"), inboxCovers(channel, ContentType.PODCAST, "avatar", entries, blurred = false) { true })
        assertEquals(emptyList(), inboxCovers(series, ContentType.COMIC, null, emptyList(), blurred = false) { true })
    }

    @Test fun aBlurredEntryLendsNoPictureToACardThatShows() {
        val entries = listOf(event("hidden"), event("shown"))
        assertEquals(listOf("thumb-shown"), inboxCovers(channel, ContentType.COMIC, null, entries, blurred = false) { it.itemId == "shown" })
        assertEquals(emptyList(), inboxCovers(channel, ContentType.COMIC, null, entries, blurred = false) { false })
        assertEquals(listOf("thumb-hidden"), inboxCovers(channel, ContentType.COMIC, null, entries, blurred = true) { false })
    }

    @Test fun aTitleNamesItsNumberOnlyAsAWholeNumber() {
        assertTrue(namesNumber("Episode 1: a ticket for two", "1"))
        assertTrue(namesNumber("Chapter 10.5", "10.5"))
        assertFalse(namesNumber("Episode 12", "1"))
        assertFalse(namesNumber("Part 1.5", "1"))
        assertFalse(namesNumber("Part 1.5", "5"))
        assertFalse(namesNumber("Ran out of road", "3"))
    }
}
