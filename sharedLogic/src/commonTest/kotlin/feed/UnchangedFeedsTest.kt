package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import androidx.room.execSQL
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.DEFAULT_BACKUP_SECTIONS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWordsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRoute
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.SmartRules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncStore
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val URL = "https://pod.example/feed"
private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR
private const val START = 1_700_000_000_000L
private const val STAMP = "Mon, 13 Nov 2023 10:00:00 GMT"
private const val EDITED = "Edited here"

/** A round whose feed did not change (#1989, docs/network.md): what it saves, and everything it still has to do. */
class UnchangedFeedsTest {
    private var now = START
    private var body = rss("one", "two")
    private var etag: String? = "\"v1\""
    private var modified: String? = STAMP
    private var status = HttpStatusCode.OK

    /** Whether the server compares validators, as a good one does. */
    private var honoursValidators = true

    /** Whether the server gives a new tag with every answer, as one that follows a device by it can. */
    private var rotatesTag = false

    /** Where a request to [URL] is sent on to; null: it answers itself. */
    private var movedTo: String? = null

    /** Keeps the answer to a request waiting. */
    private var holds: suspend (String) -> Unit = {}
    private val asked = ArrayList<Pair<String, Headers>>()

    // why: a round asks its feeds at once, and an ArrayList loses one of two appends
    private val recording = newLock()

    private val lib = testGraph(
        HttpClient(
            MockEngine { req ->
                recording.withLock { asked += req.url.toString() to req.headers }
                holds(req.url.toString())
                if (rotatesTag) etag = "\"r${asked.size}\""
                val target = movedTo
                val sent = req.headers[HttpHeaders.IfNoneMatch]
                when {
                    target != null && req.url.toString() == URL -> respond("", HttpStatusCode.Found, headers { append(HttpHeaders.Location, target) })

                    honoursValidators && sent != null && sent == etag -> respond("", HttpStatusCode.NotModified)

                    else -> respond(
                        body,
                        status,
                        headers {
                            etag?.let { append(HttpHeaders.ETag, it) }
                            modified?.let { append(HttpHeaders.LastModified, it) }
                        },
                    )
                }
            },
        ),
        clock = { now },
    )

    private fun item(guid: String, date: String?) = "<item><title>Episode $guid</title><guid>$guid</guid><link>https://pod.example/$guid</link>${date?.let { "<pubDate>$it</pubDate>" }.orEmpty()}</item>"

    private fun rss(vararg guids: String, date: String? = "Sun, 12 Nov 2023 10:00:00 GMT") = "<rss><channel><title>Pod</title>${guids.joinToString("") { item(it, date) }}</channel></rss>"

    private suspend fun follow(l: TestGraph = lib) = l.db.subscriptions().upsert(Subscription(RSS_SOURCE, URL, "Pod"))

    /** A round [later] than the one before it. */
    private suspend fun round(later: Long = HOUR): RefreshResult {
        now += later
        return lib.feed.refresh(RefreshMode.ALL)
    }

    private suspend fun rows(): Map<String, FeedItem> = lib.db.feed().list().associateBy { it.itemId.substringAfter('#') }

    // why: a full pass over the feed writes the title back, so this tells a round that wrote the rows from one that left them alone
    private suspend fun editTitles() = lib.db.feed().upsertAll(lib.db.feed().list().map { it.copy(title = EDITED) })

    private suspend fun wroteRows(): Boolean = rows().values.none { it.title == EDITED }

    private fun lastAsked(): Headers = asked.last().second

    /** Follows, fetches in full and marks the rows. */
    private suspend fun settled() {
        follow()
        round()
        editTitles()
    }

    @Test fun anUnchangedFeedIsAskedForWithItsValidatorsAndLeftAsItIs() = runBlocking<Unit> {
        settled()
        assertNull(lastAsked()[HttpHeaders.IfNoneMatch])
        val before = rows()
        val r = round()
        assertEquals("\"v1\"", lastAsked()[HttpHeaders.IfNoneMatch])
        assertEquals(STAMP, lastAsked()[HttpHeaders.IfModifiedSince])
        assertEquals(RefreshResult(1, emptyMap(), 0), r)
        assertEquals(before, rows())
        assertEquals(now, lib.db.subscriptions().get(RSS_SOURCE, URL)?.lastRefreshMillis)
    }

    @Test fun anIdenticalBodyIsNotWrittenAgain() = runBlocking<Unit> {
        etag = null
        modified = null
        settled()
        round()
        assertTrue(asked.none { HttpHeaders.IfNoneMatch in it.second || HttpHeaders.IfModifiedSince in it.second })
        assertFalse(wroteRows())
    }

    @Test fun aServerThatIgnoresTheValidatorsIsCaughtByTheBody() = runBlocking<Unit> {
        honoursValidators = false
        settled()
        etag = "\"v2\""
        round()
        assertFalse(wroteRows())
        round()
        assertEquals("\"v2\"", lastAsked()[HttpHeaders.IfNoneMatch])
    }

    @Test fun aChangedFeedIsWrittenAndReachesTheInbox() = runBlocking<Unit> {
        settled()
        round()
        body = body.replace("<title>Pod</title>", "<title>Pod</title>" + item("three", "Wed, 15 Nov 2023 10:00:00 GMT"))
        etag = "\"v2\""
        round(2 * DAY)
        assertTrue(wroteRows())
        assertEquals(setOf("one", "two", "three"), rows().keys)
        assertEquals(1, lib.db.inbox().currentEventsByItemIds(RSS_SOURCE, listOf("$URL#three")).size)
        round()
        assertEquals("\"v2\"", lastAsked()[HttpHeaders.IfNoneMatch])
    }

    @Test fun anUnchangedRoundClearsTheErrorOfTheOneBefore() = runBlocking<Unit> {
        settled()
        status = HttpStatusCode.InternalServerError
        honoursValidators = false
        assertEquals(1, round().failed.size)
        assertNotNull(lib.db.subscriptions().get(RSS_SOURCE, URL)?.lastError)
        honoursValidators = true
        assertEquals(1, round().refreshed)
        assertNull(lib.db.subscriptions().get(RSS_SOURCE, URL)?.lastError)
        assertFalse(wroteRows())
    }

    @Test fun anUnchangedRoundCompletesAPendingBaseline() = runBlocking<Unit> {
        settled()
        lib.db.followStates().upsert(FollowState(RSS_SOURCE, URL))
        round()
        assertFalse(wroteRows())
        assertEquals(FollowState(RSS_SOURCE, URL, 0, baselineComplete = true, baselineAtMillis = now), lib.db.followStates().get(RSS_SOURCE, URL))
    }

    @Test fun anUnchangedRoundKeepsTheUploadCadence() = runBlocking<Unit> {
        body = "<rss><channel><title>Pod</title>${(1..4).joinToString("") { item("$it", "${10 + it} Oct 2023 10:00:00 GMT") }}</channel></rss>"
        settled()
        val before = assertNotNull(lib.db.subscriptions().get(RSS_SOURCE, URL))
        assertEquals(DAY, before.uploadGapMillis)
        round()
        assertFalse(wroteRows())
        assertEquals(before.copy(lastRefreshMillis = now), lib.db.subscriptions().get(RSS_SOURCE, URL))
    }

    @Test fun onceADayTheWholeFeedIsAskedForAndOnceAWeekItsRowsCountAsFetched() = runBlocking<Unit> {
        settled()
        val first = now
        round(23 * HOUR)
        assertNotNull(lastAsked()[HttpHeaders.IfNoneMatch])
        round(HOUR)
        assertNull(lastAsked()[HttpHeaders.IfNoneMatch])
        assertNull(lastAsked()[HttpHeaders.IfModifiedSince])
        assertTrue(rows().values.all { it.fetchedAtMillis == first })
        round(5 * DAY)
        assertTrue(rows().values.all { it.fetchedAtMillis == first })
        round(DAY)
        assertFalse(wroteRows())
        assertTrue(rows().values.all { it.fetchedAtMillis == now })
        round()
        assertNotNull(lastAsked()[HttpHeaders.IfNoneMatch])
        assertFalse(wroteRows())
    }

    @Test fun aNewEpisodeWritesOneRowAndTheNextRoundFindsTheFeedUnchanged() = runBlocking<Unit> {
        settled()
        // why: the episode left the feed as another came, as in a feed that lists only its newest ones
        body = rss("three", "one")
        etag = "\"v2\""
        round()
        val kept = rows()
        assertEquals(setOf("one", "two", "three"), kept.keys)
        assertEquals(kept.getValue("one").fetchedAtMillis, kept.getValue("three").fetchedAtMillis)
        editTitles()
        round()
        assertEquals("\"v2\"", lastAsked()[HttpHeaders.IfNoneMatch])
        assertFalse(wroteRows())
    }

    @Test fun anEpisodeThatLeftAFeedThatGoesOnIsPrunedAfterNinetyDays() = runBlocking<Unit> {
        settled()
        val left = now
        var n = 0
        while (now - left < 89 * DAY) {
            body = rss("one", "new${n++}")
            etag = "\"n$n\""
            round(3 * DAY)
            assertTrue("one" in rows())
            if (now - left < 90 * DAY) assertTrue("two" in rows())
        }
        round(9 * DAY)
        assertFalse("two" in rows())
        assertTrue("one" in rows())
    }

    @Test fun aServerThatChangesItsTagEveryTimeKeepsNoChainPastADay() = runBlocking<Unit> {
        rotatesTag = true
        settled()
        for (changes in listOf(false, true)) {
            repeat(2) {
                if (changes) body = rss("one", "two", "$now")
                round(10 * HOUR)
                assertNotNull(lastAsked()[HttpHeaders.IfNoneMatch])
            }
            round(10 * HOUR)
            assertNull(lastAsked()[HttpHeaders.IfNoneMatch])
        }
    }

    @Test fun aServerThatAnswers304WronglyIsFoundOutWithinADay() = runBlocking<Unit> {
        settled()
        // why: the feed changes and the server keeps its old tag
        body = rss("three", "one", "two")
        round()
        assertFalse("three" in rows())
        round(DAY)
        assertTrue("three" in rows())
    }

    @Test fun aClockSetBackAsksForTheWholeFeed() = runBlocking<Unit> {
        settled()
        round(-2 * HOUR)
        assertNull(lastAsked()[HttpHeaders.IfNoneMatch])
    }

    @Test fun rowsOfAFeedThatNeverChangesOutliveThePruneAndDroppedOnesDoNot() = runBlocking<Unit> {
        body = rss("one", "two", "three")
        settled()
        body = rss("one", "two")
        etag = "\"v2\""
        round()
        repeat(7) { round(15 * DAY) }
        assertEquals(setOf("one", "two"), rows().keys)
    }

    @Test fun undatedRowsAreFetchedNowInEveryRound() = runBlocking<Unit> {
        body = rss("one", "two", date = null)
        settled()
        repeat(2) {
            round()
            assertNotNull(lastAsked()[HttpHeaders.IfNoneMatch])
            assertTrue(rows().values.all { it.fetchedAtMillis == now })
        }
        assertFalse(wroteRows())
    }

    @Test fun aFutureDateKeepsTheFeedReadInFull() = runBlocking<Unit> {
        body = rss("one", date = "Wed, 15 Nov 2023 10:00:00 GMT")
        settled()
        val first = rows().getValue("one").publishedAtMillis
        assertEquals(now, first)
        round()
        assertNull(lastAsked()[HttpHeaders.IfNoneMatch])
        assertEquals(first, rows().getValue("one").publishedAtMillis)
        round(2 * DAY)
        assertEquals(1_700_042_400_000L, rows().getValue("one").publishedAtMillis)
    }

    @Test fun aMissingRowBringsTheWholeFeedBack() = runBlocking<Unit> {
        settled()
        lib.db.useWriterConnection { it.execSQL("DELETE FROM feed_items WHERE itemId LIKE '%#two'") }
        round()
        assertNull(lastAsked()[HttpHeaders.IfNoneMatch])
        assertEquals(setOf("one", "two"), rows().keys)
        assertTrue(wroteRows())
    }

    /** Two devices that hold the same rows; [writes] runs on the other one and its changes come back here. */
    private suspend fun peerWrites(writes: suspend (TestGraph) -> Unit) {
        val here = SyncStore(lib.db).also { it.start("a") }
        val peer = testGraph(clock = { now })
        val there = SyncStore(peer.db).also { it.start("b") }
        there.apply(here.after(0, "b", 1000))
        val seq = there.lastSeq()
        writes(peer)
        here.apply(there.after(seq, "a", 1000))
    }

    @Test fun aTitleAPeerWroteWithTheSameStampIsCorrected() = runBlocking<Unit> {
        follow()
        round()
        val before = rows()
        peerWrites { peer -> peer.db.feed().upsertAll(peer.db.feed().list().filter { it.itemId.endsWith("#two") }.map { it.copy(title = EDITED) }) }
        assertEquals(EDITED, rows().getValue("two").title)
        round()
        assertNull(lastAsked()[HttpHeaders.IfNoneMatch])
        assertEquals(before, rows())
        round()
        assertNotNull(lastAsked()[HttpHeaders.IfNoneMatch])
    }

    @Test fun aTitleAPeerWroteWhileTheFeedWasAskedForIsCorrectedByTheNextRound() = runBlocking<Unit> {
        follow()
        round()
        // why: a week later the unchanged round stamps the rows and writes down again what it remembers
        holds = { peerWrites { peer -> peer.db.feed().upsertAll(peer.db.feed().list().map { it.copy(title = EDITED) }) } }
        round(8 * DAY)
        holds = {}
        round()
        assertTrue(wroteRows())
    }

    @Test fun rowsAPeerOnlyStampedLeaveTheFeedUnchanged() = runBlocking<Unit> {
        settled()
        peerWrites { peer -> peer.db.feed().upsertAll(peer.db.feed().list().map { it.copy(fetchedAtMillis = now + HOUR / 2, firstSeenAtMillis = now + HOUR / 2) }) }
        val stamped = now + HOUR / 2
        assertTrue(rows().values.all { it.fetchedAtMillis == stamped })
        round()
        assertNotNull(lastAsked()[HttpHeaders.IfNoneMatch])
        assertFalse(wroteRows())
        assertTrue(rows().values.all { it.fetchedAtMillis == stamped })
        round(8 * DAY)
        assertFalse(wroteRows())
        assertTrue(rows().values.all { it.fetchedAtMillis == now })
    }

    @Test fun aPeerThatStampedOnlySomeRowsBringsTheWholeFeedBack() = runBlocking<Unit> {
        settled()
        peerWrites { peer -> peer.db.feed().upsertAll(peer.db.feed().list().filter { it.itemId.endsWith("#two") }.map { it.copy(fetchedAtMillis = now + 1) }) }
        round()
        assertNull(lastAsked()[HttpHeaders.IfNoneMatch])
        assertTrue(wroteRows())
        assertEquals(1, rows().values.distinctBy { it.fetchedAtMillis }.size)
    }

    @Test fun followingAgainFetchesTheWholeFeed() = runBlocking<Unit> {
        settled()
        lib.subscriptions.remove(RSS_SOURCE, URL)
        assertTrue(rows().isEmpty())
        follow()
        round()
        assertNull(lastAsked()[HttpHeaders.IfNoneMatch])
        assertEquals(setOf("one", "two"), rows().keys)
        assertEquals(true, lib.db.followStates().get(RSS_SOURCE, URL)?.baselineComplete)
    }

    @Test fun unfollowingForgetsWhatTheServerSaid() = runBlocking<Unit> {
        settled()
        assertNotNull(remembered())
        lib.subscriptions.remove(RSS_SOURCE, URL)
        assertNull(remembered())
    }

    @Test fun aRestoredFollowFetchesTheWholeFeed() = runBlocking<Unit> {
        settled()
        val backup = lib.backup.export(DEFAULT_BACKUP_SECTIONS)
        lib.subscriptions.remove(RSS_SOURCE, URL)
        lib.backup.restore(lib.backup.previewRestore(backup))
        now += HOUR
        lib.feed.refresh(RefreshMode.ALL)
        assertEquals(setOf("one", "two"), rows().keys)
    }

    @Test fun reloadingOneSubscriptionReadsItInFull() = runBlocking<Unit> {
        settled()
        now += HOUR
        assertNull(lib.feed.refreshSubscription(RSS_SOURCE, URL))
        assertNull(lastAsked()[HttpHeaders.IfNoneMatch])
        assertTrue(wroteRows())
        editTitles()
        round()
        assertNotNull(lastAsked()[HttpHeaders.IfNoneMatch])
        assertFalse(wroteRows())
    }

    private suspend fun remembered() = lib.db.textVariants().get(RSS_SOURCE, TextVariantKind.SERIES, URL, "")

    @Test fun anotherParserReadsTheFeedAgain() = runBlocking<Unit> {
        settled()
        val row = assertNotNull(remembered())
        val older = row.title.replace(Regex("\"parser\":\\d+"), "\"parser\":0")
        assertTrue(older != row.title)
        lib.db.textVariants().upsert(row.copy(title = older))
        round()
        assertNull(lastAsked()[HttpHeaders.IfNoneMatch])
        assertTrue(wroteRows())
    }

    @Test fun aRowThatDoesNotReadIsNoRow() = runBlocking<Unit> {
        settled()
        lib.db.textVariants().upsert(assertNotNull(remembered()).copy(title = "{"))
        assertEquals(1, round().refreshed)
        assertTrue(wroteRows())
    }

    @Test fun aSmartPlaylistStillGetsWhatAHiddenWordKeptOut() = runBlocking<Unit> {
        lib.prefs.set(HiddenWordsPref, listOf(HiddenWord("two")))
        val id = lib.playlistRepository.createSmartPlaylist("All", SmartRules())
        follow()
        round()
        assertEquals(listOf("$URL#one"), lib.db.playlists().entries(id).map { it.itemId })
        lib.prefs.set(HiddenWordsPref, emptyList())
        round()
        assertEquals(setOf("$URL#one", "$URL#two"), lib.db.playlists().entries(id).map { it.itemId }.toSet())
    }

    @Test fun aWordHiddenOnlyWhileARoundRanLeavesNothingOutOfASmartPlaylist() = runBlocking<Unit> {
        val id = lib.playlistRepository.createSmartPlaylist("All", SmartRules())
        follow()
        holds = { lib.prefs.set(HiddenWordsPref, listOf(HiddenWord("two"))) }
        round()
        holds = {}
        assertEquals(listOf("$URL#one"), lib.db.playlists().entries(id).map { it.itemId })
        lib.prefs.set(HiddenWordsPref, emptyList())
        round()
        assertEquals(setOf("$URL#one", "$URL#two"), lib.db.playlists().entries(id).map { it.itemId }.toSet())
    }

    @Test fun validatorsGoOnlyToTheAddressThatGaveThem() = runBlocking<Unit> {
        movedTo = "https://cdn-a.example/feed"
        settled()
        asked.clear()
        round()
        assertEquals(listOf(URL to null, "https://cdn-a.example/feed" to "\"v1\""), asked.map { it.first to it.second[HttpHeaders.IfNoneMatch] })
        movedTo = "https://cdn-b.example/feed"
        asked.clear()
        round()
        assertEquals(listOf(URL to null, "https://cdn-b.example/feed" to null), asked.map { it.first to it.second[HttpHeaders.IfNoneMatch] })
        assertFalse(wroteRows())
    }

    @Test fun aRedirectToAnotherFeedIsWritten() = runBlocking<Unit> {
        settled()
        movedTo = "https://moved.example/feed"
        body = rss("one", "two", "three")
        round()
        assertEquals(setOf("one", "two", "three"), rows().keys)
    }

    // why: the user hides their address, and a validator would tell the server that the requests of two addresses are one person's
    @Test fun behindAProxyOrATunnelNoValidatorIsSentOrKept() = runBlocking<Unit> {
        val hidden = listOf(NetworkSettings(proxy = ProxySetting(ProxyType.SOCKS, "127.0.0.1", 9050)), NetworkSettings(tunnel = TunnelRoute(1080, "u", "p")))
        for (route in hidden) {
            lib.network.apply(NetworkSettings())
            etag = "\"direct\""
            follow()
            lib.feed.refreshSubscription(RSS_SOURCE, URL)
            editTitles()
            lib.network.apply(route)
            etag = "\"hidden\""
            round()
            assertNull(lastAsked()[HttpHeaders.IfNoneMatch])
            assertNull(lastAsked()[HttpHeaders.IfModifiedSince])
            assertFalse(wroteRows())
            lib.feed.refreshSubscription(RSS_SOURCE, URL)
            lib.network.apply(NetworkSettings())
            round()
            assertNull(lastAsked()[HttpHeaders.IfNoneMatch])
            assertNull(lastAsked()[HttpHeaders.IfModifiedSince])
        }
    }

    @Test fun aTagGivenToAHiddenAddressIsNotKeptWhenTheRouteOpensMeanwhile() = runBlocking<Unit> {
        follow()
        lib.network.apply(NetworkSettings(proxy = ProxySetting(ProxyType.SOCKS, "127.0.0.1", 9050)))
        holds = { lib.network.apply(NetworkSettings()) }
        round()
        holds = {}
        round()
        assertNull(lastAsked()[HttpHeaders.IfNoneMatch])
        assertNull(lastAsked()[HttpHeaders.IfModifiedSince])
    }

    // why: the error is stored with the subscription, which syncs, and an address behind a redirect can carry a signature
    @Test fun anErrorNamesTheFeedAndNotWhereItRedirects() = runBlocking<Unit> {
        follow()
        movedTo = "https://cdn.example/feed?signature=secret"
        status = HttpStatusCode.Forbidden
        assertEquals("HTTP 403 from $URL", round().failed.values.single())
    }

    @Test fun weakAndCompressedTagsGoBackAsTheyCame() = runBlocking<Unit> {
        follow()
        for (tag in listOf("W/\"abc\"", "\"abc-gzip\"", "\"abc;gzip\"")) {
            etag = tag
            body = rss(tag.filter { it.isLetter() })
            round(DAY)
            round()
            assertEquals(tag, lastAsked()[HttpHeaders.IfNoneMatch])
        }
    }

    @Test fun aTagThatCannotGoIntoAHeaderIsLeftOut() = runBlocking<Unit> {
        follow()
        for (tag in listOf("\"é\"", "\"" + "x".repeat(600) + "\"")) {
            etag = tag
            body = rss("n${tag.length}")
            round(DAY)
            assertEquals(1, round().refreshed)
            assertNull(lastAsked()[HttpHeaders.IfNoneMatch])
            assertEquals(STAMP, lastAsked()[HttpHeaders.IfModifiedSince])
        }
    }

    @Test fun a304NobodyAskedForFailsTheFeed() = runBlocking<Unit> {
        follow()
        status = HttpStatusCode.NotModified
        val failed = round().failed.values.single()
        assertTrue("304" in failed, failed)
    }

    @Test fun aFailedRoundRemembersNothing() = runBlocking<Unit> {
        follow()
        body = "not a feed"
        assertEquals(1, round().failed.size)
        assertNull(remembered())
        assertTrue(rows().isEmpty())
    }

    @Test fun aStoppedRoundRemembersOnlyWhatItWrote() = runBlocking<Unit> {
        val slow = "https://slow.example/feed"
        follow()
        lib.db.subscriptions().upsert(Subscription(RSS_SOURCE, slow, "Slow"))
        val reached = CompletableDeferred<Unit>()
        holds = { url ->
            if (url == slow) {
                reached.complete(Unit)
                awaitCancellation()
            }
        }
        val round = launch { round() }
        reached.await()
        lib.feed.updates.first { it.progress?.done == 1 }
        round.cancelAndJoin()
        assertNotNull(remembered())
        assertNull(lib.db.textVariants().get(RSS_SOURCE, TextVariantKind.SERIES, slow, ""))
        holds = {}
        asked.clear()
        assertEquals(2, round().refreshed)
        assertEquals(mapOf(URL to "\"v1\"", slow to null), asked.associate { it.first to it.second[HttpHeaders.IfNoneMatch] })
    }
}
