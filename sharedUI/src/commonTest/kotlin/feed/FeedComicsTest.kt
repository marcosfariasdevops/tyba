package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStylePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.ComicWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKindPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** The Comics feed (docs/ui.md): a cover card per followed work with new chapters, and the View button's list of chapters by day. */
@OptIn(ExperimentalTestApi::class)
class FeedComicsTest : UiTest() {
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

    @Test fun theComicsKindShowsOneCardPerWorkWithItsCountAndContinueLine() = runComposeUiTest(1300, 900) {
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

    @Test fun aSavedWorksCardSaysWhetherItIsBeingRead() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        runBlocking { lib.tracking.save(TrackedWork("rss", "w1", ContentType.COMIC, "Work one", status = TrackStatus.CURRENT, addedAtMillis = 1, updatedAtMillis = 1)) }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("cover-status", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        onNode(hasTestTag("cover-status") and hasContentDescription("Reading"), useUnmergedTree = true).assertExists()
    }

    @Test fun aWorkWithUnreadChaptersIsNeverTaggedFinishedByItsCounts() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        // why: saved while it had one chapter, which was read; the Feed has newer ones
        runBlocking { lib.db.tracked().upsert(TrackedWork("rss", "w1", ContentType.COMIC, "Work one", status = TrackStatus.CURRENT, progress = 1, total = 1, addedAtMillis = 1, updatedAtMillis = 1)) }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("cover-status", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        onNode(hasTestTag("cover-status") and hasContentDescription("Reading"), useUnmergedTree = true).assertExists()
        onAllNodesWithTag("card-progress", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test fun automaticShowsTheCardsWhenItResolvesToComics() = runComposeUiTest(1300, 900) {
        val lib = seeded(onlyComics = true)
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("Work one"))
        onNodeWithTag("comic-work-rss/w1").assertExists()
    }

    @Test fun automaticKeepsTheGridWhilePodcastsAreFollowedBesideTheComics() = runComposeUiTest(1300, 900) {
        val lib = seeded(onlyComics = true)
        val now = System.currentTimeMillis()
        runBlocking {
            // why: comics hold 80% of the subscriptions, so Automatic resolves to them, and the cards would leave the podcast out
            listOf("w3", "w4").forEach { w ->
                lib.db.subscriptions().upsert(Subscription("rss", w, "Work $w", kind = SubscriptionKind.SERIES))
                lib.db.feed().upsertAll(listOf(FeedItem("rss", "c$w", w, "Creator", ContentType.COMIC, "Chapter of $w", "c$w", publishedAtMillis = now, fetchedAtMillis = now)))
            }
            lib.db.subscriptions().upsert(Subscription("rss", "pod", "Pod"))
            lib.db.feed().upsertAll(listOf(FeedItem("rss", "p1", "pod", "Pod", ContentType.PODCAST, "A podcast episode", "p1", publishedAtMillis = now, fetchedAtMillis = now)))
        }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("A podcast episode", substring = true))
        onNodeWithTag("comic-work-rss/w1").assertDoesNotExist()

        onNodeWithTag("feed-media-COMICS").performClick()
        waitUntilAtLeastOneExists(hasTestTag("comic-work-rss/w1"))
    }

    @Test fun theContinueButtonIsOneLineAndSpeaksTheVolume() = runComposeUiTest(411, 891) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("Continue · Ch. 4"))
        onNodeWithContentDescription("Continue from volume 1, chapter 4").assertExists()
    }

    @Test fun continueOpensTheReaderOnTheFirstUnreadChapter() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        val played = mutableListOf<PlayItem>()
        setContent { TestHost(lib) { FeedScreen({ played += it }, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("Continue · Ch. 4"))
        onNodeWithText("Continue · Ch. 4").performClick()
        assertEquals(listOf("a1"), played.map { it.itemId })
    }

    @Test fun thePanelsLayoutSwitchesTheCardsToChaptersByDay() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("Work one"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-layout-list"))
        onNodeWithTag("feed-layout-list").performClick()
        onNodeWithTag("feed-filter-apply").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Chapter 5.0", substring = true))
        onNodeWithTag("comic-work-rss/w1").assertDoesNotExist()
        onNodeWithContentDescription("Chapter 4.0", substring = true).assertExists()
    }

    // why: four adult-rated comic works, and optionally a video channel; Automatic resolves to Comics (at least 80%), and SFW hides what is adult
    private fun sfwHidesTheComics(kind: FeedKind, withVideo: Boolean = true): TestGraph = testDatabase().let { db ->
        val lib = testGraph(db)
        val now = System.currentTimeMillis()
        runBlocking {
            (1..4).forEach { n -> db.subscriptions().upsert(Subscription("rss", "w$n", "Work $n", kind = SubscriptionKind.SERIES)) }
            if (withVideo) db.subscriptions().upsert(Subscription("rss", "vid", "Vid"))
            db.feed().upsertAll(
                (1..4).map { n ->
                    FeedItem(
                        "rss", "c$n", "w$n", "Creator $n", ContentType.COMIC, "Chapter $n", "c$n", publishedAtMillis = now, fetchedAtMillis = now,
                        entry = EntryRef("w$n", "Work $n", section = 1, number = 1.0), contentRating = ContentRating.EROTICA,
                    )
                } + listOfNotNull(
                    if (withVideo) FeedItem("rss", "v1", "vid", "Vid", ContentType.VIDEO, "A video upload", "v1", publishedAtMillis = now, fetchedAtMillis = now) else null,
                ),
            )
            lib.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
            lib.prefs.set(SfwStylePref, SfwStyle.HIDE)
            lib.prefs.set(SfwModePref, true)
            lib.prefs.set(FeedKindPref, kind)
        }
        lib
    }

    @Test fun whenSfwHidesEveryComicThePickedComicsKindSaysSoAndNotThatThereAreNoNewChapters() = runComposeUiTest(1300, 900) {
        setContent { TestHost(sfwHidesTheComics(FeedKind.COMICS)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("gate-empty"))
        onNodeWithText("Everything here is hidden while SFW mode is on.").assertExists()
        onNodeWithText("No new chapters.").assertDoesNotExist()
    }

    @Test fun whenSfwHidesEveryComicAutomaticResolvedToComicsSaysSoToo() = runComposeUiTest(1300, 900) {
        setContent { TestHost(sfwHidesTheComics(FeedKind.AUTOMATIC, withVideo = false)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("gate-empty"))
        onNodeWithText("Everything here is hidden while SFW mode is on.").assertExists()
        onNodeWithText("No new chapters.").assertDoesNotExist()
    }

    private fun comicItem(id: String, work: String) = FeedItem("rss", id, work, "Creator of $work", ContentType.COMIC, "Chapter $id", id, publishedAtMillis = 1, fetchedAtMillis = 1)

    @Test fun aCardOnScreenReloadsTheTitlesOfItsWorkLikeAChapterRowDoes() {
        val items = listOf(comicItem("a1", "w1"), comicItem("a2", "w1"), comicItem("b1", "w2"), comicItem("c1", "w3"))
        val works = listOf("w1", "w2", "w3").map { w -> items.first { it.creatorId == w }.let { ComicWork(SubKey("rss", w), "Work $w", null, 1, 1, next = it, newest = it) } }
        // why: the grid's keys of a card (work/…) and of a chapter row (source/itemId) are different strings
        val cards = setOf<Any?>(comicWorkKey(works[0]), comicWorkKey(works[2]))
        assertEquals(listOf(SubKey("rss", "w1"), SubKey("rss", "w3")), onScreenChannels(cards, items, works))
        val rows = setOf<Any?>("rss/a2", "rss/b1")
        assertEquals(listOf(SubKey("rss", "w1"), SubKey("rss", "w2")), onScreenChannels(rows, items, works))
        assertEquals(emptyList(), onScreenChannels(emptySet(), items, works))
    }

    private fun adultWork(): ComicWork {
        val next = FeedItem(
            "rss", "a1", "w1", "Creator", ContentType.COMIC, "Secret chapter title", "a1", publishedAtMillis = 1, fetchedAtMillis = 1,
            entry = EntryRef("w1", "Secret Work", section = 1, number = 4.0), contentRating = ContentRating.EROTICA,
        )
        return ComicWork(SubKey("rss", "w1"), "Secret Work", null, 2, 1, next, newest = next)
    }

    private fun androidx.compose.ui.test.ComposeUiTest.blurredCard(sfwMode: Boolean) {
        val gate = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = sfwMode, style = SfwStyle.BLUR)
        setContent { TestHost(seeded()) { CompositionLocalProvider(LocalContentGate provides gate) { ComicWorkCard(adultWork(), null, {}, {}) } } }
    }

    private fun openLabelHas(text: String) = SemanticsMatcher("click label has $text") { it.config.getOrNull(SemanticsActions.OnClick)?.label?.contains(text) == true }

    @Test fun aBlurredCardSpeaksNeitherTheWorkNameNorTheChapter() = runComposeUiTest(411, 891) {
        blurredCard(sfwMode = true)
        waitForIdle()
        onAllNodes(openLabelHas("Secret")).assertCountEquals(0)
        onAllNodes(openLabelHas("Open")).assertCountEquals(1)
        onAllNodes(hasContentDescription("Continue from volume 1, chapter 4")).assertCountEquals(0)
        onAllNodes(hasText("Secret", substring = true)).assertCountEquals(0)
    }

    @Test fun anUnblurredCardNamesTheWorkToAScreenReader() = runComposeUiTest(411, 891) {
        blurredCard(sfwMode = false)
        waitForIdle()
        onAllNodes(openLabelHas("Open Secret Work")).assertCountEquals(1)
        onNodeWithContentDescription("Continue from volume 1, chapter 4").assertExists()
    }

    private fun work(key: String, name: String, number: Double, read: Boolean = false): ComicWork {
        val chapter = FeedItem("rss", "c$key", key, "Creator", ContentType.COMIC, "Chapter $number", "c$key", publishedAtMillis = 1, fetchedAtMillis = 1, entry = EntryRef(key, name, section = 1, number = number))
        return ComicWork(SubKey("rss", key), name, null, if (read) 0 else 2, 1, chapter.takeUnless { read }, newest = chapter)
    }

    @Test fun aWorkReadToTheEndSaysSoAndLinesUpWithAnUnreadOne() = runComposeUiTest(800, 900) {
        setContent {
            TestHost(seeded()) {
                Row(Modifier.fillMaxWidth()) {
                    ComicWorkCard(work("w1", "Unread", 4.0), null, {}, {}, Modifier.weight(1f))
                    ComicWorkCard(work("w2", "Read", 4.0, read = true), null, {}, {}, Modifier.weight(1f))
                }
            }
        }
        waitForIdle()
        onNodeWithTag("comic-read-rss/w2").assertExists()
        onNodeWithTag("comic-unread-rss/w2", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithTag("comic-read-rss/w1").assertDoesNotExist()
        val unread = workBounds("comic-work-rss/w1")
        val read = workBounds("comic-work-rss/w2")
        assertEquals((unread.bottom - unread.top).value, (read.bottom - read.top).value, 1f)
    }

    // why: bounds helpers for the two cards in one row: only the long name wraps, yet both titles reserve two lines (#1164)
    private fun ComposeUiTest.workBounds(tag: String) = onNodeWithTag(tag).getBoundsInRoot()
    private fun ComposeUiTest.continueBounds() = onAllNodesWithContentDescription("Continue from volume 1, chapter 4").fetchSemanticsNodes().map { it.boundsInRoot }

    @Test fun twoWorkCardsInARowLineUpWhenOnlyOneTitleWraps() = runComposeUiTest(800, 900) {
        setContent {
            TestHost(seeded()) {
                Row(Modifier.fillMaxWidth()) {
                    ComicWorkCard(work("w1", "Short", 4.0), null, {}, {}, Modifier.weight(1f))
                    ComicWorkCard(work("w2", "A comic work whose name is deliberately long enough to wrap onto a second line of this card", 4.0), null, {}, {}, Modifier.weight(1f))
                }
            }
        }
        waitForIdle()
        val short = workBounds("comic-work-rss/w1")
        val long = workBounds("comic-work-rss/w2")
        assertEquals((short.bottom - short.top).value, (long.bottom - long.top).value, 1f)
        val buttons = continueBounds()
        assertEquals(2, buttons.size)
        assertEquals(buttons[0].bottom, buttons[1].bottom, 1f)
    }
}
