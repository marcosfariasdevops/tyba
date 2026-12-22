package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.ThumbnailVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKindPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_add_to_queue
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_mark_read
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A Feed card can draw its work's cover (docs/ui.md); what its menu stores and what a tap opens stay the entry's own. */
@OptIn(ExperimentalTestApi::class)
class FeedCardArtTest : UiTest() {
    private val now = System.currentTimeMillis()

    private val sizes = listOf(SizedImage("https://x/still-small.jpg", 320, 180), SizedImage("https://x/still-large.jpg", 1280, 720))

    private val variants = listOf(ThumbnailVariant("b", listOf(SizedImage("https://x/variant.jpg", 1280, 720))))

    private fun entry(type: ContentType) = FeedItem(
        "rss", "e1", "work", "Work", type, "First entry", "https://x/e1", thumbnail = "https://x/still.jpg", publishedAtMillis = now, fetchedAtMillis = now,
        entry = EntryRef("work", "Work", number = 1.0), thumbnails = sizes, thumbnailVariants = variants,
    )

    private fun library(type: ContentType, configure: suspend (TestGraph) -> Unit = {}): TestGraph = testGraph(testDatabase()).also { lib ->
        runBlocking {
            lib.db.subscriptions().upsert(Subscription("rss", "work", "Work", avatar = "https://x/poster.jpg", kind = SubscriptionKind.SERIES))
            lib.db.feed().upsertAll(listOf(entry(type)))
            configure(lib)
        }
    }

    private fun ComposeUiTest.open(lib: TestGraph, onPlay: (PlayItem) -> Unit = {}) {
        setContent { TestHost(lib) { FeedScreen(onPlay, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(card)
    }

    private val card = hasContentDescription("First entry", substring = true)

    /** Picks the action called [label] in the card's menu, whether the menu names it in text or for a screen reader alone. */
    private fun ComposeUiTest.pick(label: StringResource) {
        onNode(card).performMouseInput { rightClick() }
        val action = runBlocking { getString(label) }.let { hasContentDescription(it) or hasText(it) }
        waitUntilAtLeastOneExists(action)
        onNode(action).performClick()
    }

    @Test fun aQueuedSeriesEntryKeepsItsOwnThumbnail() = runComposeUiTest(1300, 900) {
        val lib = library(ContentType.VIDEO)
        open(lib)

        pick(CoreRes.string.feed_add_to_queue)

        waitUntil { runBlocking { lib.queueRepository.queue().first() }.isNotEmpty() }
        val queued = runBlocking { lib.queueRepository.queue().first() }.single()
        assertEquals("https://x/still.jpg", queued.thumbnail)
        assertEquals(sizes, queued.thumbnails)
    }

    @Test fun aChapterMarkedReadInTheComicsListKeepsItsOwnThumbnail() = runComposeUiTest(1300, 900) {
        val lib = library(ContentType.COMIC) {
            it.prefs.set(FeedKindPref, FeedKind.COMICS)
            it.prefs.set(LayoutScreen.FEED_COMICS.pref, FeedDensity.LIST)
        }
        open(lib)

        pick(CoreRes.string.item_mark_read)

        waitUntil { runBlocking { lib.db.history().list() }.isNotEmpty() }
        val read = runBlocking { lib.db.history().list() }.single()
        assertEquals("https://x/still.jpg", read.thumbnail)
        assertEquals(sizes, read.thumbnails)
    }

    @Test fun anOpenedSeriesEntryKeepsItsThumbnailAndItsVariants() = runComposeUiTest(1300, 900) {
        val played = mutableListOf<PlayItem>()
        open(library(ContentType.VIDEO)) { played += it }

        onNode(card).performClick()

        val item = played.single()
        assertEquals("https://x/still.jpg", item.thumbnail)
        assertEquals(sizes, item.thumbnails)
        assertEquals(variants, item.thumbnailVariants)
    }

    @Test fun aPortraitCardNamesItsFamilyOnceAndOnlyInAListOfSeveral() {
        val episode = entry(ContentType.VIDEO)
        assertEquals(FeedKind.SERIES, badgeFamily(episode, series = true, presented = FeedKind.DYNAMIC))
        assertEquals(FeedKind.COMICS, badgeFamily(entry(ContentType.COMIC), series = false, presented = FeedKind.DYNAMIC))
        // why: the thumbnail of a whole series has the series badge of its own, which names no comic
        assertNull(badgeFamily(episode.copy(kind = ItemKind.SERIES), series = true, presented = FeedKind.DYNAMIC))
        assertEquals(FeedKind.COMICS, badgeFamily(entry(ContentType.COMIC).copy(kind = ItemKind.SERIES), series = false, presented = FeedKind.DYNAMIC))
        assertNull(badgeFamily(episode, series = true, presented = FeedKind.SERIES))
        assertNull(badgeFamily(episode, series = false, presented = FeedKind.DYNAMIC))
        assertNull(badgeFamily(entry(ContentType.MUSIC), series = false, presented = FeedKind.DYNAMIC))
    }
}
