package io.gitlab.marcosfariasdev.tyba.sharedlogic.updates

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.NotifyFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.NotifyForPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UpdateEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.groupRounds
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.test.Test
import kotlin.test.assertEquals

private const val START = 1_800_000_000_000L
private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR
private const val FEED = "https://h/feed"

private class UpdatesFx {
    var now = START
    val entries = mutableListOf<Pair<String, Long>>()
    val posted = mutableListOf<String>()
    val lib = testLibrary(HttpClient(MockEngine { respond(rss()) }) { expectSuccess = true }, clock = { now })

    private fun rss(): String = "<rss><channel><title>T</title>" + entries.joinToString("") { (id, at) ->
        val date = DateTimeFormatter.RFC_1123_DATE_TIME.format(Instant.ofEpochMilli(at).atOffset(ZoneOffset.UTC))
        "<item><title>$id</title><link>https://x/$id</link><guid>$id</guid><pubDate>$date</pubDate></item>"
    } + "</channel></rss>"

    suspend fun setUp() {
        lib.db.subscriptions().insertIgnore(listOf(Subscription(RSS_SOURCE, FEED, "T", lastRefreshMillis = now - HOUR)))
        lib.device.onNewUploads = { items -> posted += items.map { it.itemId } }
    }

    suspend fun round() {
        lib.feed.refresh(RefreshMode.ALL)
    }
    suspend fun titles() = lib.db.updates().list().map { it.title }
}

class UpdatesTest {
    @Test fun anAnnouncedUploadIsRecordedWithItsRoundTime() = runBlocking {
        val f = UpdatesFx()
        f.setUp()
        f.lib.prefs.set(NewUploadsPref, true)
        f.entries += "a" to START - HOUR
        f.round()
        assertEquals(listOf("a"), f.posted.map { it.substringAfter('#') })
        val e = f.lib.db.updates().list().single()
        assertEquals(START, e.roundAtMillis)
        assertEquals(null, e.readAtMillis)
    }

    @Test fun uploadsAreRecordedWhileNotificationsAreOffOrNobodyPosts() = runBlocking {
        val f = UpdatesFx()
        f.setUp()
        f.entries += "a" to START - HOUR
        f.round()
        assertEquals(emptyList(), f.posted)
        assertEquals(listOf("a"), f.titles())
        f.lib.prefs.set(NewUploadsPref, true)
        f.lib.device.onNewUploads = null
        f.entries += "b" to START - HOUR
        f.round()
        assertEquals(setOf("a", "b"), f.titles().toSet())
    }

    @Test fun theBellRulesDecideWhatIsRecorded() = runBlocking {
        val f = UpdatesFx()
        f.setUp()
        suspend fun sub() = f.lib.db.subscriptions().list().single()
        f.lib.subscriptions.setNotify(sub(), NotifyMode.NEVER)
        f.entries += "never" to START - HOUR
        f.round()
        f.lib.prefs.set(NotifyForPref, NotifyFor.CHOSEN)
        f.lib.subscriptions.setNotify(sub(), NotifyMode.DEFAULT)
        f.entries += "chosen" to START - HOUR
        f.round()
        f.lib.subscriptions.setNotify(sub(), NotifyMode.ALWAYS)
        f.entries += "always" to START - HOUR
        f.round()
        assertEquals(listOf("always"), f.titles())
    }

    @Test fun roundsGroupNewestFirstAndReadMarksStick() = runBlocking {
        val f = UpdatesFx()
        f.setUp()
        f.entries += "a" to START - 2 * HOUR
        f.round()
        f.now += 2 * HOUR
        f.entries += "b" to f.now - 30 * 60_000
        f.entries += "c" to f.now - HOUR
        f.round()
        val rounds = f.lib.updates.rounds().first()
        assertEquals(listOf(START + 2 * HOUR, START), rounds.map { it.atMillis })
        assertEquals(listOf(listOf("b", "c"), listOf("a")), rounds.map { r -> r.entries.map { it.title } })
        f.lib.updates.markRead(RSS_SOURCE, f.lib.db.updates().list().first { it.title == "b" }.itemId)
        assertEquals(2, f.lib.updates.unread().first())
        f.now += HOUR
        f.round()
        assertEquals(2, f.lib.updates.unread().first())
        f.lib.updates.markAllRead()
        assertEquals(0, f.lib.updates.unread().first())
    }

    @Test fun roundsOlderThanNinetyDaysArePruned() = runBlocking {
        val f = UpdatesFx()
        f.setUp()
        f.entries += "old" to START - HOUR
        f.round()
        f.now += 91 * DAY
        f.entries.clear()
        f.entries += "new" to f.now - HOUR
        f.round()
        assertEquals(listOf("new"), f.titles())
    }

    @Test fun groupingIsPureAndNewestPublishedFirst() {
        fun e(id: String, round: Long, pub: Long) = UpdateEntry("s", id, "c", "C", ContentType.VIDEO, id, "u", roundAtMillis = round, publishedAtMillis = pub)
        val rounds = groupRounds(listOf(e("x", 1, 5), e("y", 2, 1), e("z", 2, 9)))
        assertEquals(listOf(2L, 1L), rounds.map { it.atMillis })
        assertEquals(listOf("z", "y"), rounds[0].entries.map { it.itemId })
    }
}
