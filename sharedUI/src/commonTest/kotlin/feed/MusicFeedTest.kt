package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FEED_PAGE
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
        onNodeWithTag("music-shelf/NEW_TRACKS").assertExists()
        onAllNodesWithTag("music-card").assertCountEquals(2)
        onNodeWithTag("music-shelves").performScrollToIndex(2)
        waitUntilAtLeastOneExists(hasTestTag("music-shelf/ARTISTS"))
        onNodeWithTag("music-see-all/ARTISTS").assertDoesNotExist()
        onNodeWithTag("music-artist/band").assertExists()
    }

    @Test fun whatWasPlayedBeforeIsNoShelfOfTheFeed() = runComposeUiTest(1300, 900) {
        val lib = seeded(heard = true)
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("music-shelf/NEW_RELEASES"))
        onNodeWithTag("music-shelves").performScrollToIndex(2)
        waitUntilAtLeastOneExists(hasTestTag("music-shelf/ARTISTS"))
        onNode(hasContentDescription("Half heard song", substring = true)).assertDoesNotExist()
    }

    @Test fun theShelvesReadOnPastTheFirstPage() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        runBlocking {
            lib.db.feed().upsertAll(
                (1..FEED_PAGE).map { n -> FeedItem("rss", "t$n", "band", "Band", ContentType.MUSIC, "Track $n", "t$n", publishedAtMillis = now + n, fetchedAtMillis = now, releaseKind = ReleaseKind.TRACK) },
            )
        }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        // why: the album is older than a whole page of tracks, so its shelf comes only with the second page
        waitUntilAtLeastOneExists(hasTestTag("music-shelf/NEW_RELEASES"))
        onNode(hasContentDescription("Fresh album", substring = true)).assertExists()
    }

    @Test fun theShelvesDoNotReadTheWholeWindowByThemselves() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        runBlocking {
            lib.db.feed().upsertAll(
                (1..2 * FEED_PAGE).map { n -> FeedItem("rss", "t$n", "band", "Band", ContentType.MUSIC, "Track $n", "t$n", publishedAtMillis = now - n * 10L, fetchedAtMillis = now, releaseKind = ReleaseKind.TRACK) } +
                    FeedItem("rss", "album", "band", "Band", ContentType.MUSIC, "Fresh album", "u1", publishedAtMillis = now - 3_600_000L, fetchedAtMillis = now, releaseKind = ReleaseKind.ALBUM),
            )
        }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("music-shelf/NEW_TRACKS"))
        waitUntilAtLeastOneExists(hasText("Load more"))
        waitForIdle()
        // why: the album is on the third page, and the end of the shelves pulls one more page than the first by itself
        onNodeWithTag("music-shelf/NEW_RELEASES").assertDoesNotExist()

        onNode(hasText("Load more")).performClick()

        waitUntilAtLeastOneExists(hasTestTag("music-shelf/NEW_RELEASES"))
    }

    @Test fun aShelfWhoseEveryCardIsHiddenByTheContentGateIsNotShown() = runComposeUiTest(1300, 900) {
        val db = testDatabase()
        val lib = testGraph(db)
        runBlocking {
            db.subscriptions().upsert(Subscription("rss", "band", "Band"))
            db.subscriptions().upsert(Subscription("rss", "other", "Other"))
            db.subscriptions().upsert(Subscription("rss", "vid", "Vid"))
            db.feed().upsertAll(
                listOf(
                    FeedItem("rss", "adult", "band", "Band", ContentType.MUSIC, "Adult album", "u1", publishedAtMillis = now, fetchedAtMillis = now, contentRating = ContentRating.PORNOGRAPHIC, releaseKind = ReleaseKind.ALBUM),
                    FeedItem("rss", "calm", "other", "Other", ContentType.MUSIC, "Calm song", "u4", publishedAtMillis = now, fetchedAtMillis = now),
                    FeedItem("rss", "clip", "vid", "Vid", ContentType.VIDEO, "A video clip", "u3", publishedAtMillis = now, fetchedAtMillis = now),
                ),
            )
            lib.prefs.set(FeedKindPref, FeedKind.MUSIC)
        }
        val hiding = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.HIDE)
        setContent { TestHost(lib) { CompositionLocalProvider(LocalContentGate provides hiding) { FeedScreen({}, onOpenSubscriptions = {}) } } }
        waitUntilAtLeastOneExists(hasTestTag("music-shelf/NEW_TRACKS"))
        onNodeWithTag("music-shelf/NEW_RELEASES").assertDoesNotExist()
        onNode(hasContentDescription("Calm song", substring = true)).assertExists()
        onNode(hasContentDescription("Adult album", substring = true)).assertDoesNotExist()
        // why: an artist goes with the last of their cards the gate hides
        onNodeWithTag("music-shelves").performScrollToIndex(1)
        waitUntilAtLeastOneExists(hasTestTag("music-artist/other"))
        onNodeWithTag("music-artist/band").assertDoesNotExist()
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
            // why: music holds 80% of the subscriptions, so Automatic resolves to it, and the shelves would leave the podcast out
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
        waitUntilAtLeastOneExists(hasTestTag("music-shelf/NEW_TRACKS"))
    }

    @Test fun tappingACardPlaysItLikeAnyFeedItem() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        val played = mutableListOf<PlayItem>()
        setContent { TestHost(lib) { FeedScreen({ played += it }, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Fresh album", substring = true))
        onNode(hasContentDescription("Fresh album", substring = true)).performClick()
        assertEquals(listOf("album"), played.map { it.itemId })
    }

    @Test fun aNewTrackIsOneNamedButtonThatPlaysIt() = runComposeUiTest(1300, 900) {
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
        waitUntilAtLeastOneExists(hasTestTag("music-shelf/NEW_TRACKS"))
        onNodeWithTag("music-shelves").performScrollToIndex(2)
        waitUntilAtLeastOneExists(hasTestTag("music-artist/band"))
        onNodeWithTag("music-artist/band").performClick()
        assertEquals(ChannelRoute("rss", "band", "Band"), stack.channels.lastOrNull())
    }

    @Test fun tappingFeedAgainScrollsTheShelvesBackToTheTop() = runComposeUiTest(1300, 260) {
        val lib = seeded()
        val shell = testShell()
        setContent { TestHost(lib, shell = shell) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("music-shelf/NEW_RELEASES"))
        onNodeWithTag("music-shelves").performScrollToIndex(2)
        waitUntil { onAllNodesWithTag("music-shelf/NEW_RELEASES").fetchSemanticsNodes().isEmpty() }

        shell.nav.select(Destination.Feed)

        waitUntilAtLeastOneExists(hasTestTag("music-shelf/NEW_RELEASES"))
    }

    @Test fun seeAllNarrowsTheBodyToAGridOfThatShelf() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("music-see-all/NEW_RELEASES"))
        onNodeWithTag("music-see-all/NEW_RELEASES").performClick()
        waitUntil { onAllNodesWithTag("music-shelves").fetchSemanticsNodes().isEmpty() }
        waitUntilAtLeastOneExists(hasContentDescription("Fresh album", substring = true))
        onNode(hasContentDescription("Loose track", substring = true)).assertDoesNotExist()
    }

    @Test fun seeAllOnNewTracksShowsTheTrackGrid() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("music-see-all/NEW_TRACKS"))
        onNodeWithTag("music-see-all/NEW_TRACKS").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Loose track", substring = true))
        onNodeWithTag("music-shelf/NEW_TRACKS").assertDoesNotExist()
        onNodeWithTag("music-shelf/NEW_RELEASES").assertDoesNotExist()
    }
}
