package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackerRecord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.LinkTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.ToLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackerPush
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.LocalKeys
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.coroutineContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration

// why: an Error that is not an Exception (a stack overflow, an assertion) out of one push, so a test throws one of its own
private class PushError : Error("push")

class TrackerPushTest {
    private class Call(val method: HttpMethod, val url: String, val body: String, val auth: String?)

    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val calls = mutableListOf<Call>()
    private var now = 1_000_000L
    private var malPatch = HttpStatusCode.OK
    private var aniListStatus: (String) -> HttpStatusCode = { HttpStatusCode.OK }
    private var duringAniList: suspend () -> Unit = {}
    private var failingWith: (String) -> Throwable? = { null }
    private var duringToken: suspend () -> Unit = {}
    private var duringMalSave: suspend () -> Unit = {}

    private val library: TestGraph = testGraph(
        http = HttpClient(
            MockEngine { req ->
                val call = Call(req.method, req.url.toString(), req.body.toByteArray().decodeToString(), req.headers[HttpHeaders.Authorization])
                calls += call
                when {
                    req.url.host == "graphql.anilist.co" -> {
                        failingWith(call.body)?.let { throw it }
                        duringAniList()
                        respond("""{"data":{"SaveMediaListEntry":{"id":1}}}""", aniListStatus(call.body), json)
                    }

                    req.url.encodedPath.endsWith("/token") -> {
                        duringToken()
                        respond("""{"access_token":"new","refresh_token":"newr","expires_in":3600}""", HttpStatusCode.OK, json)
                    }

                    req.url.encodedPath.endsWith("/my_list_status") -> {
                        duringMalSave()
                        respond("{}", malPatch, json)
                    }

                    else -> respond("", HttpStatusCode.NotFound)
                }
            },
        ) { expectSuccess = true },
        clock = { now },
    )

    private val anilist = TrackerService.ANILIST
    private val mal = TrackerService.MAL

    @AfterTest fun nothingIsReadBack() {
        for (c in calls) {
            val ok = (c.method == HttpMethod.Post && c.body.contains("SaveMediaListEntry")) ||
                (c.method == HttpMethod.Patch && c.url.endsWith("/my_list_status")) ||
                (c.method == HttpMethod.Post && c.url.endsWith("/token"))
            assertTrue(ok, c.method.value + " " + c.url)
        }
    }

    private suspend fun signIn(service: TrackerService, expiresAt: Long = now + 10 * 86_400_000L, refresh: String? = if (service == mal) "r" else null) = library.prefs.set(trackerAccountPref(service), TrackerAccount("tok", refresh, expiresAt, "Ann", "cid"))

    private suspend fun work(id: String, type: ContentType = ContentType.COMIC, progress: Int = 0, score: Int? = null): TrackedWork = TrackedWork("x", id, type, "T" + id, progress = progress, score = score, addedAtMillis = 1, updatedAtMillis = 1).also { library.db.tracked().upsert(it) }

    private suspend fun link(id: String, scheme: String, remote: String, confirmed: Boolean = true) = library.db.externalIds().put(ExternalId(LocalKeys.tracked("x", id), scheme, remote, ExternalIdOrigin.USER, confirmed, 1))

    private suspend fun push() = library.trackerPush.pushOnce(pace = Duration.ZERO)

    private fun saves() = calls.filter { it.body.contains("SaveMediaListEntry") }

    @Test fun firstConnectPushesEveryConfirmedLink() = runBlocking {
        signIn(anilist)
        work("a")
        work("b")
        work("c")
        work("d")
        link("a", "anilist", "1")
        link("b", "anilist", "2")
        link("c", "anilist", "3", confirmed = false)
        val report = push()
        assertEquals(2, saves().size)
        assertEquals(mapOf(anilist to 2), report.sent)
        assertTrue(report.failed.isEmpty())
    }

    @Test fun aWorkOfTwoSourcesIsPushedOnceFromItsHome() = runBlocking {
        signIn(anilist)
        work("a", progress = 2)
        work("b", progress = 9)
        link("a", "anilist", "1")
        link("b", "anilist", "1")
        library.db.workSources().upsertAll(listOf("a", "b").mapIndexed { i, id -> WorkSource("x", id, "x", "a", i, id, "", null, ContentType.COMIC, 1) })
        push()
        assertTrue(saves().single().body.contains("\"progress\":2"), calls.single().body)
    }

    @Test fun nothingChangedNothingSent() = runBlocking {
        signIn(anilist)
        work("a")
        link("a", "anilist", "1")
        push()
        calls.clear()
        push()
        assertTrue(calls.isEmpty())
    }

    @Test fun aChangeIsPushedOnce() = runBlocking {
        signIn(anilist)
        work("a")
        work("b")
        link("a", "anilist", "1")
        link("b", "anilist", "2")
        push()
        calls.clear()
        now += 1000
        library.db.tracked().upsert(work("a").copy(progress = 4, updatedAtMillis = now))
        push()
        assertEquals(1, calls.size)
        push()
        assertEquals(1, calls.size)
    }

    @Test fun aWorkLinkedFromAListIsNotPushed() = runBlocking {
        signIn(anilist)
        signIn(mal)
        work("a", progress = 1)
        val waiting = PendingWork("w", "AniList", ContentType.COMIC, "T", externalIds = "anilist:1\nmal:2", status = TrackStatus.COMPLETED, progress = 12, repeats = 2, addedAtMillis = 1, updatedAtMillis = 1)
        library.db.pendingWorks().upsertAll(listOf(waiting, waiting.copy(id = "new", externalIds = "anilist:3\nmal:4")))
        val target = LinkTarget("x", "a", ContentType.COMIC, "T", "")
        assertEquals(2, library.get<ToLinkRepository>().link(mapOf("w" to target, "new" to target.copy(seriesId = "n"))).count)
        push()
        assertEquals(emptyList(), calls.map { it.body }, "it would put the state here over the entry of the service")
    }

    private fun record(score: Double, read: Double) = TrackerRecord("x", "a", "anilist", "1", null, "T", "", 1, score, read, 0, null, null, 1)

    @Test fun theFirstPushReconcilesWithTheMihonRecord() = runBlocking {
        signIn(anilist)
        work("a", progress = 2)
        link("a", "anilist", "1")
        library.db.trackerRecords().upsertAll(listOf(record(8.0, 12.0)))
        push()
        assertTrue(calls.single().body.contains("\"scoreRaw\":80"), calls.single().body)
        assertTrue(calls.single().body.contains("\"progress\":12"), calls.single().body)
    }

    @Test fun laterPushesUseTybasRowAlone() = runBlocking {
        signIn(anilist)
        work("a", progress = 2)
        link("a", "anilist", "1")
        library.db.trackerRecords().upsertAll(listOf(record(8.0, 12.0)))
        push()
        calls.clear()
        library.db.tracked().upsert(work("a").copy(progress = 3, updatedAtMillis = 5))
        push()
        assertTrue(calls.single().body.contains("\"progress\":3"), calls.single().body)
    }

    @Test fun comicsGoToTheMangaList() = runBlocking {
        signIn(mal)
        work("c", ContentType.COMIC)
        work("v", ContentType.VIDEO)
        work("m", ContentType.MUSIC)
        work("p", ContentType.PODCAST)
        for ((id, remote) in listOf("c" to "11", "v" to "22", "m" to "33", "p" to "44")) link(id, "mal", remote)
        push()
        val paths = calls.map { it.url.substringAfter("/v2") }.sorted()
        assertEquals(listOf("/anime/22/my_list_status", "/manga/11/my_list_status"), paths)
        assertTrue(calls.all { it.method == HttpMethod.Patch })
    }

    @Test fun anExpiringMalTokenIsRefreshedFirst() = runBlocking {
        signIn(mal, expiresAt = now + 3_600_000L)
        work("c")
        link("c", "mal", "11")
        push()
        assertEquals(2, calls.size)
        assertTrue(calls[0].url.endsWith("/token"))
        assertEquals("Bearer new", calls[1].auth)
        val a = library.prefs.prefValue(trackerAccountPref(mal))!!
        assertEquals("new", a.token)
        assertEquals("newr", a.refreshToken)
        assertEquals(now + 3_600_000L, a.expiresAtMillis)
    }

    @Test fun anAuthFailureAsksToSignInAgain() = runBlocking {
        signIn(anilist)
        signIn(mal)
        work("a")
        work("b")
        link("a", "anilist", "1")
        link("a", "mal", "5")
        link("b", "mal", "6")
        malPatch = HttpStatusCode.Unauthorized
        val report = push()
        assertTrue(library.prefs.prefValue(trackerAccountPref(mal))!!.needsLogin)
        assertEquals(setOf(mal), report.failed)
        assertEquals(1, saves().size)
        // why: one PATCH, one refresh, one retried PATCH; the second work is not tried
        assertEquals(listOf("PATCH", "POST", "PATCH"), calls.filter { it.url.contains("myanimelist") }.map { it.method.value })
        calls.clear()
        push()
        assertTrue(calls.isEmpty())
    }

    @Test fun aTokenThatAnImportRenewedMeanwhileIsNotRenewedAgain() = runBlocking {
        signIn(mal)
        work("a")
        link("a", "mal", "5")
        malPatch = HttpStatusCode.Unauthorized
        val renewed = TrackerAccount("new", "newr", now + 10 * 86_400_000L, "Ann", "cid")
        duringMalSave = { library.prefs.set(trackerAccountPref(mal), renewed) }
        assertEquals(emptySet(), push().failed)
        assertEquals(renewed, library.prefs.prefValue(trackerAccountPref(mal)))
        assertEquals(listOf("PATCH"), calls.map { it.method.value })
    }

    private fun refusing(mediaId: String, status: HttpStatusCode): (String) -> HttpStatusCode = { body -> if (body.contains("\"mediaId\":$mediaId,")) status else HttpStatusCode.OK }

    @Test fun aRefusedWorkIsSkippedAndTheRestSync() = runBlocking {
        signIn(anilist)
        for (id in listOf("a", "b", "c")) {
            work(id)
            link(id, "anilist", (id[0] - 'a' + 1).toString())
        }
        aniListStatus = refusing("2", HttpStatusCode.NotFound)
        val report = push()
        assertEquals(3, saves().size)
        assertEquals(mapOf(anilist to 2), report.sent)
        assertTrue(report.failed.isEmpty())
        assertEquals(false, library.prefs.prefValue(trackerAccountPref(anilist))!!.needsLogin)
        assertEquals(setOf(LocalKeys.tracked("x", "a"), LocalKeys.tracked("x", "c")), library.prefs.prefValue(trackerPushedPref(anilist)).keys)
    }

    @Test fun anErrorFromOneWorkIsSkippedAndTheRestSync() = runBlocking {
        signIn(anilist)
        for (id in listOf("a", "b", "c")) {
            work(id)
            link(id, "anilist", (id[0] - 'a' + 1).toString())
        }
        failingWith = { body -> if (body.contains("\"mediaId\":2,")) PushError() else null }
        val report = push()
        assertEquals(3, saves().size)
        assertEquals(mapOf(anilist to 2), report.sent)
        assertTrue(report.failed.isEmpty())
        assertEquals(setOf(LocalKeys.tracked("x", "a"), LocalKeys.tracked("x", "c")), library.prefs.prefValue(trackerPushedPref(anilist)).keys)
    }

    @Test fun aVmFailureOutOfASendLeavesThePass() = runBlocking<Unit> {
        signIn(anilist)
        work("a")
        link("a", "anilist", "1")
        failingWith = { OutOfMemoryError("test") }
        assertFailsWith<OutOfMemoryError> { push() }
    }

    @Test fun tooManyRequestsStopsThePass() = runBlocking {
        signIn(anilist)
        for (id in listOf("a", "b")) {
            work(id)
            link(id, "anilist", (id[0] - 'a' + 1).toString())
        }
        aniListStatus = { HttpStatusCode.TooManyRequests }
        val report = push()
        assertEquals(1, saves().size)
        assertEquals(setOf(anilist), report.failed)
        assertEquals(false, library.prefs.prefValue(trackerAccountPref(anilist))!!.needsLogin)
    }

    @Test fun anErrorOutOfAPushDoesNotEndTheRunLoop() = runBlocking<Unit> {
        signIn(mal, expiresAt = now + 3_600_000L)
        work("c")
        link("c", "mal", "11")
        val reached = CompletableDeferred<Unit>()
        // why: the token refresh runs before any work is sent, outside trySend, so its Error reaches run()
        duringToken = {
            reached.complete(Unit)
            throw PushError()
        }
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        val loop = scope.launch { library.trackerPush.run() }
        withTimeout(30_000) { reached.await() }
        delay(1_500)
        assertTrue(loop.isActive, "the loop is the app's, started at launch: an Error ends a push, not it")
        assertEquals(1, calls.count { it.url.endsWith("/token") }, "the push waits its backoff and is not sent again at once")
        assertTrue(calls.none { it.method == HttpMethod.Patch })
        scope.cancel()
    }

    @Test fun aSignOutDuringASendIsNotWrittenBack() = runBlocking {
        signIn(anilist)
        work("a")
        link("a", "anilist", "1")
        aniListStatus = { HttpStatusCode.Unauthorized }
        duringAniList = { library.prefs.set(trackerAccountPref(anilist), null) }
        push()
        assertNull(library.prefs.prefValue(trackerAccountPref(anilist)))
    }

    // why: the pass for the account before runs on until the runner sees the change, five seconds later
    @Test fun aPassForTheAccountBeforeKeepsItsListToItself() = runBlocking {
        signIn(anilist)
        for (id in listOf("a", "b")) {
            work(id)
            link(id, "anilist", (id[0] - 'a' + 1).toString())
        }
        val bob = TrackerAccount("bobs", null, now + 10 * 86_400_000L, "Bob", "cid")
        duringAniList = {
            library.prefs.set(trackerAccountPref(anilist), bob)
            library.prefs.set(trackerPushedPref(anilist), emptyMap())
        }
        push()
        assertEquals(emptyMap(), library.prefs.prefValue(trackerPushedPref(anilist)))
        duringAniList = {}
        calls.clear()
        push()
        assertEquals(listOf<String?>("Bearer bobs", "Bearer bobs"), saves().map { it.auth })
    }

    @Test fun aNewSignInOfTheSamePersonKeepsWhatThePassSent() = runBlocking {
        signIn(anilist)
        work("a")
        link("a", "anilist", "1")
        duringAniList = { library.prefs.set(trackerAccountPref(anilist), TrackerAccount("again", null, now + 10 * 86_400_000L, "Ann", "cid")) }
        push()
        assertEquals(setOf(LocalKeys.tracked("x", "a")), library.prefs.prefValue(trackerPushedPref(anilist)).keys)
    }

    @Test fun signingOutForgetsWhatWasPushed() = runBlocking {
        signIn(anilist)
        work("a")
        link("a", "anilist", "1")
        push()
        assertEquals(1, saves().size)
        library.prefs.set(trackerAccountPref(anilist), null)
        push()
        assertEquals(emptyMap(), library.prefs.prefValue(trackerPushedPref(anilist)))
        signIn(anilist)
        push()
        assertEquals(2, saves().size)
    }
}
