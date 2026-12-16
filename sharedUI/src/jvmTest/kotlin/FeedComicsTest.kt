package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKindPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.FeedScreen
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** The Comics feed (docs/ui.md): a cover card per followed work with new chapters, and the View button's list of chapters by day. */
@OptIn(ExperimentalTestApi::class)
class FeedComicsTest {
    private fun seeded(onlyComics: Boolean = false) = testDatabase().let { db ->
        val lib = testGraph(db)
        val now = System.currentTimeMillis()
        fun chapter(id: String, work: String, number: Double) = FeedItem(
            "rss", id, work, "Creator of $work", ContentType.COMIC, "Chapter $number", id, publishedAtMillis = now - (10 - number).toLong(), fetchedAtMillis = now,
            entry = EntryRef(work, "Work $work", section = 1, number = number),
        )
        runBlocking {
            db.subscriptions().upsert(Subscription("rss", "w1", "Work one", kind = SubscriptionKind.SERIES))
            db.subscriptions().upsert(Subscription("rss", "w2", "Work two", kind = SubscriptionKind.SERIES))
            if (!onlyComics) db.subscriptions().upsert(Subscription("rss", "vid", "Vid"))
            db.feed().upsertAll(
                listOf(chapter("a1", "w1", 4.0), chapter("a2", "w1", 5.0), chapter("b1", "w2", 1.0)) +
                    listOfNotNull(if (onlyComics) null else FeedItem("rss", "v1", "vid", "Vid", ContentType.VIDEO, "A video upload", "v1", publishedAtMillis = now, fetchedAtMillis = now)),
            )
            if (!onlyComics) lib.prefs.set(FeedKindPref, FeedKind.COMICS)
        }
        lib
    }

    @Test fun theComicsKindShowsOneCardPerWorkWithItsCountAndContinueLine() = runDesktopComposeUiTest(1300, 900) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("Work one"))
        onNodeWithTag("comic-work-rss/w1").assertExists()
        onNodeWithTag("comic-work-rss/w2").assertExists()
        // why: the count sits inside the card's open target, which merges its parts into one node for a screen reader
        onNodeWithTag("comic-unread-rss/w1", useUnmergedTree = true).assertExists()
        onNodeWithText("Continue · Ch. 4").assertExists()
        onNodeWithText("Continue · Ch. 1").assertExists()
        onNodeWithText("A video upload").assertDoesNotExist()
    }

    @Test fun automaticShowsTheCardsWhenItResolvesToComics() = runDesktopComposeUiTest(1300, 900) {
        val lib = seeded(onlyComics = true)
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("Work one"))
        onNodeWithTag("comic-work-rss/w1").assertExists()
    }

    @Test fun theContinueButtonIsOneLineAndSpeaksTheVolume() = runDesktopComposeUiTest(411, 891) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("Continue · Ch. 4"))
        onNodeWithContentDescription("Continue from volume 1, chapter 4").assertExists()
    }

    @Test fun continueOpensTheReaderOnTheFirstUnreadChapter() = runDesktopComposeUiTest(1300, 900) {
        val lib = seeded()
        val played = mutableListOf<PlayItem>()
        setContent { TestHost(lib) { FeedScreen({ played += it }, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("Continue · Ch. 4"))
        onNodeWithText("Continue · Ch. 4").performClick()
        assertEquals(listOf("a1"), played.map { it.itemId })
    }

    @Test fun theViewButtonSwitchesTheCardsToChaptersByDay() = runDesktopComposeUiTest(1300, 900) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("Work one"))
        onNodeWithContentDescription("View").performClick()
        onNodeWithText("List").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Chapter 5.0", substring = true))
        onNodeWithTag("comic-work-rss/w1").assertDoesNotExist()
        onNodeWithContentDescription("Chapter 4.0", substring = true).assertExists()
    }
}
