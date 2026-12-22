package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReleaseKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKindPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.channels
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Destination
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** The Feed's Music kind (docs/ui.md): shelves instead of the grid, a shelf with nothing hidden, See all narrowing to one shelf's grid. */
@OptIn(ExperimentalTestApi::class)
class MusicFeedTest : UiTest() {
    private val now = System.currentTimeMillis()

    private fun seeded(kind: FeedKind = FeedKind.MUSIC, heard: Boolean = false): TestGraph {
        val db = testDatabase()
        val lib = testGraph(db)
        runBlocking {
            db.subscriptions().upsert(Subscription("rss", "band", "Band"))
            db.subscriptions().upsert(Subscription("rss", "vid", "Vid"))
            db.feed().upsertAll(
                listOf(
                    FeedItem("rss", "album", "band", "Band", ContentType.MUSIC, "Fresh album", "u1", publishedAtMillis = now - 2000, fetchedAtMillis = now, releaseKind = ReleaseKind.ALBUM),
                    FeedItem("rss", "track", "band", "Band", ContentType.MUSIC, "Loose track", "u2", publishedAtMillis = now - 1000, fetchedAtMillis = now, releaseKind = ReleaseKind.TRACK),
                    FeedItem("rss", "clip", "vid", "Vid", ContentType.VIDEO, "A video clip", "u3", publishedAtMillis = now, fetchedAtMillis = now),
                ),
            )
            if (heard) db.history().upsert(HistoryEntry("rss", "old", ContentType.MUSIC, "Half heard song", "u4", creatorId = "band", creatorName = "Band", lastWatchedAtMillis = now - 1000))
            lib.prefs.set(FeedKindPref, kind)
        }
        return lib
    }

    @Test fun theMusicKindShowsTheShelvesThatHoldSomethingAndHidesTheEmptyOnes() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("music-shelf/NEW_RELEASES"))
        onNodeWithTag("music-shelf/QUICK_PICKS").assertExists()
        onNodeWithTag("music-shelf/NEW_RELEASES").assertExists()
        onAllNodesWithTag("music-card").assertCountEquals(2)
        onNodeWithTag("music-shelves").performScrollToIndex(2)
        waitUntilAtLeastOneExists(hasTestTag("music-shelf/ARTISTS"))
        onNodeWithTag("music-shelf/CONTINUE_LISTENING").assertDoesNotExist()
        onNodeWithTag("music-shelf/MORE_FROM_ARTISTS").assertDoesNotExist()
        onNodeWithTag("music-see-all/ARTISTS").assertDoesNotExist()
        onNodeWithTag("music-artist/band").assertExists()
    }

    @Test fun aShelfAppearsOnceItHasItems() = runComposeUiTest(1300, 900) {
        val lib = seeded(heard = true)
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("music-shelf/QUICK_PICKS"))
        onNodeWithTag("music-shelves").performScrollToIndex(1)
        waitUntilAtLeastOneExists(hasTestTag("music-shelf/NEW_RELEASES"))
        onNodeWithTag("music-shelves").performScrollToIndex(2)
        waitUntilAtLeastOneExists(hasTestTag("music-shelf/CONTINUE_LISTENING"))
        onNodeWithTag("music-shelves").performScrollToIndex(3)
        waitUntilAtLeastOneExists(hasTestTag("music-shelf/MORE_FROM_ARTISTS"))
        onNodeWithTag("music-shelves").performScrollToIndex(4)
        waitUntilAtLeastOneExists(hasTestTag("music-shelf/ARTISTS"))
    }

    @Test fun aShelfWhoseEveryCardIsHiddenByTheContentGateIsNotShown() = runComposeUiTest(1300, 900) {
        val db = testDatabase()
        val lib = testGraph(db)
        runBlocking {
            db.subscriptions().upsert(Subscription("rss", "band", "Band"))
            db.subscriptions().upsert(Subscription("rss", "vid", "Vid"))
            db.feed().upsertAll(
                listOf(
                    FeedItem("rss", "adult", "band", "Band", ContentType.MUSIC, "Adult album", "u1", publishedAtMillis = now, fetchedAtMillis = now, contentRating = ContentRating.PORNOGRAPHIC, releaseKind = ReleaseKind.ALBUM),
                    FeedItem("rss", "clip", "vid", "Vid", ContentType.VIDEO, "A video clip", "u3", publishedAtMillis = now, fetchedAtMillis = now),
                ),
            )
            db.history().upsert(HistoryEntry("rss", "old", ContentType.MUSIC, "Half heard song", "u4", creatorId = "other", creatorName = "Other", lastWatchedAtMillis = now - 1000))
            lib.prefs.set(FeedKindPref, FeedKind.MUSIC)
        }
        val hiding = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.HIDE)
        setContent { TestHost(lib) { CompositionLocalProvider(LocalContentGate provides hiding) { FeedScreen({}, onOpenSubscriptions = {}) } } }
        waitUntilAtLeastOneExists(hasTestTag("music-shelf/CONTINUE_LISTENING"))
        onNodeWithTag("music-shelf/QUICK_PICKS").assertDoesNotExist()
        onNodeWithTag("music-shelf/NEW_RELEASES").assertDoesNotExist()
        onNodeWithTag("music-shelf/MORE_FROM_ARTISTS").assertDoesNotExist()
        onNodeWithTag("music-shelf/ARTISTS").assertDoesNotExist()
        onAllNodesWithTag("music-card").assertCountEquals(1)
    }

    @Test fun otherKindsKeepTheGrid() = runComposeUiTest(1300, 900) {
        val lib = seeded(FeedKind.AUTOMATIC)
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("A video clip", substring = true))
        onNodeWithTag("music-shelf/NEW_RELEASES").assertDoesNotExist()
    }

    @Test fun automaticKeepsTheGridWhilePodcastsAreFollowedBesideTheMusic() = runComposeUiTest(1300, 900) {
        val db = testDatabase()
        val lib = testGraph(db)
        runBlocking {
            // why: music holds 80% of the subscriptions, so Automatic resolves to it, and the podcast has no media chip of its own
            (1..4).forEach { n ->
                db.subscriptions().upsert(Subscription("rss", "band$n", "Band $n"))
                db.feed().upsertAll(listOf(FeedItem("rss", "t$n", "band$n", "Band $n", ContentType.MUSIC, "Track $n", "u$n", publishedAtMillis = now - n, fetchedAtMillis = now, releaseKind = ReleaseKind.TRACK)))
            }
            db.subscriptions().upsert(Subscription("rss", "pod", "Pod"))
            db.feed().upsertAll(listOf(FeedItem("rss", "p1", "pod", "Pod", ContentType.PODCAST, "A podcast episode", "p1", publishedAtMillis = now, fetchedAtMillis = now)))
        }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("A podcast episode", substring = true))
        onNodeWithTag("music-shelves").assertDoesNotExist()

        onNodeWithTag("feed-media-MUSIC").performClick()
        waitUntilAtLeastOneExists(hasTestTag("music-shelf/QUICK_PICKS"))
    }

    @Test fun tappingACardPlaysItLikeAnyFeedItem() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        val played = mutableListOf<PlayItem>()
        setContent { TestHost(lib) { FeedScreen({ played += it }, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Fresh album", substring = true))
        onNode(hasContentDescription("Fresh album", substring = true)).performClick()
        assertEquals(listOf("album"), played.map { it.itemId })
    }

    @Test fun aQuickPickIsOneNamedButtonThatPlaysItsTrack() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        val played = mutableListOf<PlayItem>()
        setContent { TestHost(lib) { FeedScreen({ played += it }, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Loose track, Band"))
        onNode(hasContentDescription("Loose track, Band")).performClick()
        assertEquals(listOf("track"), played.map { it.itemId })
    }

    @Test fun tappingAnArtistOpensTheirChannel() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        val stack = NavState()
        setContent { TestHost(lib, shell = testShell(stack = stack)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("music-shelf/QUICK_PICKS"))
        onNodeWithTag("music-shelves").performScrollToIndex(2)
        waitUntilAtLeastOneExists(hasTestTag("music-artist/band"))
        onNodeWithTag("music-artist/band").performClick()
        assertEquals(ChannelRoute("rss", "band", "Band"), stack.channels.lastOrNull())
    }

    @Test fun tappingFeedAgainScrollsTheShelvesBackToTheTop() = runComposeUiTest(1300, 260) {
        val lib = seeded(heard = true)
        val shell = testShell()
        setContent { TestHost(lib, shell = shell) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("music-shelf/QUICK_PICKS"))
        onNodeWithTag("music-shelves").performScrollToIndex(4)
        waitUntil { onAllNodesWithTag("music-shelf/QUICK_PICKS").fetchSemanticsNodes().isEmpty() }

        shell.nav.select(Destination.Feed)

        waitUntilAtLeastOneExists(hasTestTag("music-shelf/QUICK_PICKS"))
    }

    @Test fun seeAllNarrowsTheBodyToAGridOfThatShelf() = runComposeUiTest(1300, 900) {
        val lib = seeded(heard = true)
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("music-shelf/QUICK_PICKS"))
        onNodeWithTag("music-shelves").performScrollToIndex(2)
        waitUntilAtLeastOneExists(hasTestTag("music-see-all/CONTINUE_LISTENING"))
        onNodeWithTag("music-see-all/CONTINUE_LISTENING").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Half heard song", substring = true))
        onNodeWithTag("music-shelf/NEW_RELEASES").assertDoesNotExist()
        onNode(hasContentDescription("Fresh album", substring = true)).assertDoesNotExist()
    }

    @Test fun seeAllOnQuickPicksShowsTheTrackGrid() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("music-see-all/QUICK_PICKS"))
        onNodeWithTag("music-see-all/QUICK_PICKS").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Loose track", substring = true))
        onNodeWithTag("music-shelf/QUICK_PICKS").assertDoesNotExist()
        onNodeWithTag("music-shelf/NEW_RELEASES").assertDoesNotExist()
    }
}
