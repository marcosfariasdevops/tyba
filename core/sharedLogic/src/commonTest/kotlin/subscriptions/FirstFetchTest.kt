package io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshMode
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private const val SOURCE = "test.ext"
private const val CHANNEL = "ch1"

private const val BUNDLE = """globalThis.extension = {
  async uploads(id) {
    const res = await http.get("https://example.org/uploads/" + id);
    if (res.status !== 200) throw new Error("refused " + res.status);
    return { items: [{ id: "u1", type: "video", title: "Upload", url: "https://e/u1", publishedAtMillis: 1000 }] };
  },
  async creator(id) { return { id, name: "Chan", url: "https://e/c", tabs: ["videos"] }; },
  async series(id) {
    await http.get("https://example.org/series/" + id);
    return { id, title: "Series", url: "https://e/s", type: "comic", sections: [{ id: "s1", title: "Volume 1", number: 1 }] };
  },
  async section(id, section) { await http.get("https://example.org/section/" + id); return { items: [{ id: "e1", type: "video", title: "Entry", url: "https://e/e1" }], nextCursor: null }; },
};"""

/** A source that answers only once [gate] completes, counting what it was asked. */
private class Source(private val db: TybaDatabase = testDatabase(), private val keys: Keys = Keys()) {
    val gate = CompletableDeferred<Unit>()
    val asked = CompletableDeferred<Unit>()
    var requests = 0
    var status = 200

    suspend fun graph(): TestGraph {
        val l = testGraph(
            extensionHttp = HttpFetcher {
                requests++
                asked.complete(Unit)
                gate.await()
                HttpResponse(it.url, status, emptyMap(), "")
            },
            db = db,
        )
        l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
        val manifest = Manifest(SOURCE, "Test", "1.0.0", "2.0.0", listOf("example.org"), setOf(Capability.SEARCH, Capability.CREATOR, Capability.DETAIL), audience = Audience.GENERAL)
        val mb = lenientJson.encodeToString(manifest)
        l.db.extensions().upsertInstalled(
            InstalledExtension(SOURCE, "https://repo.test/index.json", "Test", "1.0.0", mb, BUNDLE, keys.sign(mb.encodeToByteArray(), BUNDLE.encodeToByteArray())),
        )
        return l
    }
}

private suspend fun TestGraph.follow() = subscriptions.subscribe(SOURCE, CreatorRef(CHANNEL, "Chan"), emptySet(), awaitFetch = false)

private suspend fun TestGraph.fetched() = subscriptions.of(SOURCE, CHANNEL).first { it?.lastRefreshMillis != null }

class FirstFetchTest {
    @Test fun aFollowReturnsOnceStoredAndTheFirstFetchGoesOnWithoutFillingTheInbox() = runTest {
        val source = Source()
        val l = source.graph()

        l.follow()

        assertNotNull(l.db.subscriptions().get(SOURCE, CHANNEL))
        assertNull(l.db.subscriptions().get(SOURCE, CHANNEL)?.lastRefreshMillis)
        source.asked.await()
        source.gate.complete(Unit)
        assertNull(l.fetched()?.lastError)
        assertNotNull(l.db.feed().get(SOURCE, "u1"))
        assertEquals(true, l.db.followStates().get(SOURCE, CHANNEL)?.baselineComplete)
        assertEquals(emptyList(), l.db.inbox().list())
    }

    @Test fun aFailedFirstFetchIsStoredOnTheFollow() = runTest {
        val source = Source()
        source.status = 503
        source.gate.complete(Unit)
        val l = source.graph()

        l.follow()

        assertNotNull(l.fetched()?.lastError)
    }

    @Test fun unfollowingWhileTheFirstFetchRunsLeavesNothingBehind() = runTest {
        val source = Source()
        val l = source.graph()
        l.follow()
        source.asked.await()

        l.subscriptions.remove(SOURCE, CHANNEL)
        source.gate.complete(Unit)

        assertNull(l.db.subscriptions().get(SOURCE, CHANNEL))
        assertEquals(emptyList(), l.db.feed().recent(SOURCE, CHANNEL, 1))
        assertNull(l.db.channelCache().get(SOURCE, CHANNEL, "creator"))
    }

    @Test fun followingAgainAfterAnUnfollowFetchesForTheNewFollow() = runTest {
        val source = Source()
        val l = source.graph()
        l.follow()
        source.asked.await()
        l.subscriptions.remove(SOURCE, CHANNEL)

        l.follow()
        source.gate.complete(Unit)

        assertNull(l.fetched()?.lastError)
        assertNotNull(l.db.feed().get(SOURCE, "u1"))
    }

    @Test fun followingAgainWhileTheFirstFetchRunsDoesNotFetchTwice() = runTest {
        val source = Source()
        val l = source.graph()
        l.follow()
        source.asked.await()

        l.follow()
        source.gate.complete(Unit)
        l.fetched()

        assertEquals(1, source.requests)
    }

    @Test fun aRefreshRoundLeavesAFollowToItsFirstFetch() = runTest {
        val source = Source()
        val l = source.graph()
        l.follow()
        source.asked.await()

        l.feed.refresh(RefreshMode.ALL)

        assertEquals(1, source.requests)
        source.gate.complete(Unit)
        l.fetched()
    }

    @Test fun aFirstFetchCutShortByTheAppClosingIsMadeByTheNextRound() = runTest {
        val db = testDatabase()
        val keys = Keys()
        val first = Source(db, keys)
        val closing = first.graph()
        closing.follow()
        first.asked.await()
        closing.stop()

        val second = Source(db, keys)
        second.gate.complete(Unit)
        val l = second.graph()
        l.feed.refresh(RefreshMode.SMART)

        assertNotNull(l.db.feed().get(SOURCE, "u1"))
        assertEquals(emptyList(), l.db.inbox().list())
    }

    @Test fun aSeriesFollowReturnsOnceStored() = runTest {
        val source = Source()
        val l = source.graph()

        l.seriesRepository.followSeries(SOURCE, Series(CHANNEL, "Series", "https://e/s", sections = listOf(Section("s1", "Volume 1", 1))), emptySet(), awaitFetch = false)

        assertNull(l.db.subscriptions().get(SOURCE, CHANNEL)?.lastRefreshMillis)
        source.asked.await()
        source.gate.complete(Unit)
        assertNull(l.fetched()?.lastError)
        assertNotNull(l.db.feed().get(SOURCE, "e1"))
    }

    @Test fun aFollowThatCannotBeWrittenFailsTheCall() = runTest {
        val l = Source().graph()

        assertFailsWith<IllegalArgumentException> {
            l.subscriptions.subscribe(SOURCE, CreatorRef(CHANNEL, "Chan"), emptySet(), listOf(" "), awaitFetch = false)
        }
        assertNull(l.db.subscriptions().get(SOURCE, CHANNEL))
    }
}
