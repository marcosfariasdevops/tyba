package io.gitlab.marcosfariasdev.tyba.sharedlogic.updates

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.toEntity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.toWire
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.rfc1123
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

private const val NOW = 1_800_000_000_000L
private const val HOUR = 3_600_000L
private const val FEED = "https://h/feed"

private class UploadsFx {
    val entries = mutableListOf<Pair<String, Long>>()
    val announced = mutableListOf<List<String>>()
    val works = mutableListOf<List<UploadWork>>()
    val lib = testGraph(HttpClient(MockEngine { respond(rss()) }) { expectSuccess = true }, clock = { NOW })

    private fun rss(): String = "<rss><channel><title>T</title>" + entries.joinToString("") { (id, at) ->
        val date = rfc1123(at)
        "<item><title>$id</title><link>https://x/$id</link><guid>$id</guid><pubDate>$date</pubDate></item>"
    } + "</channel></rss>"

    suspend fun setUp(refreshedBefore: Boolean = true, on: Boolean = true) {
        lib.db.subscriptions().insertIgnore(listOf(Subscription(RSS_SOURCE, FEED, "T", lastRefreshMillis = if (refreshedBefore) NOW - HOUR else null)))
        lib.prefs.set(NewUploadsPref, on)
        lib.device.onNewUploads = { groups ->
            works += groups
            announced += groups.flatMap { it.entries }.map { it.itemId.substringAfter('#') }
        }
    }

    suspend fun round(): List<List<String>> {
        announced.clear()
        works.clear()
        lib.feed.refresh(RefreshMode.ALL)
        return announced.toList()
    }
}

class NewUploadsTest {
    @Test fun onlyUnseenRecentUploadsAreAnnouncedOnce() = runBlocking {
        val f = UploadsFx()
        f.setUp()
        f.entries += "new" to NOW - HOUR
        f.entries += "old" to NOW - 10 * 24 * HOUR
        assertEquals(listOf(listOf("new")), f.round())
        assertEquals(emptyList(), f.round())
        f.entries += "newer" to NOW - 60_000
        assertEquals(listOf(listOf("newer")), f.round())
    }

    @Test fun aChannelsFirstRefreshStaysQuiet() = runBlocking {
        val f = UploadsFx()
        f.setUp(refreshedBefore = false)
        f.entries += "new" to NOW - HOUR
        assertEquals(emptyList(), f.round())
    }

    @Test fun offOrMutedAnnouncesNothing() = runBlocking {
        val f = UploadsFx()
        f.setUp(on = false)
        f.entries += "a" to NOW - HOUR
        assertEquals(emptyList(), f.round())
        f.lib.prefs.set(NewUploadsPref, true)
        f.lib.subscriptions.setNotify(f.lib.db.subscriptions().list().single(), NotifyMode.NEVER)
        f.entries += "b" to NOW - HOUR
        assertEquals(emptyList(), f.round())
        f.lib.subscriptions.setNotify(f.lib.db.subscriptions().list().single(), NotifyMode.DEFAULT)
        f.entries += "c" to NOW - HOUR
        assertEquals(listOf(listOf("c")), f.round())
    }

    @Test fun theGlobalChoiceAndTheChannelsBellDecide() = runBlocking {
        val f = UploadsFx()
        f.setUp()
        suspend fun sub() = f.lib.db.subscriptions().list().single()
        f.lib.prefs.set(NotifyForPref, NotifyFor.CHOSEN)
        f.entries += "a" to NOW - HOUR
        assertEquals(emptyList(), f.round())
        f.lib.subscriptions.setNotify(sub(), NotifyMode.ALWAYS)
        f.entries += "b" to NOW - HOUR
        assertEquals(listOf(listOf("b")), f.round())
        f.lib.subscriptions.setNotify(sub(), NotifyMode.DEFAULT)
        f.lib.prefs.set(NotifyForPref, NotifyFor.OFTEN)
        f.entries += "c" to NOW - HOUR
        assertEquals(emptyList(), f.round())
        f.lib.db.history().upsert(HistoryEntry(source = RSS_SOURCE, itemId = "w", type = ContentType.VIDEO, title = "w", url = "https://x/w", creatorId = FEED, lastWatchedAtMillis = NOW - HOUR))
        f.entries += "d" to NOW - HOUR
        assertEquals(listOf(listOf("d")), f.round())
    }

    @Test fun backgroundRefreshIsATrueDefaultSyncedSetting() {
        assertEquals("refresh.background", BackgroundRefreshPref.key)
        assertEquals(PrefScope.SYNCED, BackgroundRefreshPref.scope)
        assertEquals(true, BackgroundRefreshPref.default)
    }

    @Test fun backgroundRefreshDoesNotPostWhileNewUploadsIsOff() = runBlocking {
        val f = UploadsFx()
        f.setUp(on = false)
        f.lib.prefs.set(BackgroundRefreshPref, true)
        f.entries += "a" to NOW - HOUR
        assertEquals(emptyList(), f.round())
        f.lib.prefs.set(NewUploadsPref, true)
        f.entries += "b" to NOW - HOUR
        assertEquals(listOf(listOf("b")), f.round())
    }

    @Test fun anOldBackupsMuteBecomesNever() = runBlocking {
        val f = UploadsFx()
        f.setUp()
        f.lib.subscriptions.setNotify(f.lib.db.subscriptions().list().single(), NotifyMode.ALWAYS)
        val wire = f.lib.db.subscriptions().list().single().toWire()
        assertEquals(true, wire.notify)
        assertEquals(NotifyMode.ALWAYS, wire.toEntity().notify)
        assertEquals(NotifyMode.NEVER, wire.copy(notify = false, notifyMode = null).toEntity().notify)
        assertEquals(NotifyMode.DEFAULT, wire.copy(notify = true, notifyMode = null).toEntity().notify)
    }

    @Test fun aFailingPosterDoesNotFailTheRound() = runBlocking {
        val f = UploadsFx()
        f.setUp()
        f.lib.device.onNewUploads = { error("no notification service") }
        f.entries += "new" to NOW - HOUR
        f.lib.feed.refresh(RefreshMode.ALL)
        assertEquals(1, f.lib.db.feed().list().size)
    }
}
