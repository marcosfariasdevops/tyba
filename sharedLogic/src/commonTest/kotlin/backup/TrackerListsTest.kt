package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerAccount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerPush
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.LocalKeys
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration

private const val NO_LISTS = """{"data":{"MediaListCollection":{"hasNextChunk":false,"lists":[]}}}"""

// why: the first and the last entry are the same one, on a list of its status and on one of the user's own
private const val ANILIST_ANIME = """{"data":{"MediaListCollection":{"hasNextChunk":false,"lists":[
  {"entries":[
    {"mediaId":21,"status":"COMPLETED","score":85,"progress":12,"repeat":2,"notes":"Again some day","startedAt":{"year":2024,"month":3,"day":1},"completedAt":{"year":2024,"month":4,"day":null},
     "media":{"idMal":7,"title":{"romaji":"Minato","english":"Harbor & Pier"},"episodes":12,"chapters":null}},
    {"mediaId":22,"status":"REPEATING","score":0,"progress":3,"repeat":0,"notes":null,"startedAt":{"year":null,"month":null,"day":null},"completedAt":null,
     "media":{"idMal":null,"title":{"romaji":"Static Nine","english":null},"episodes":null,"chapters":null}}]},
  {"entries":[
    {"mediaId":21,"status":"COMPLETED","score":85,"progress":12,"repeat":2,"notes":"Again some day","startedAt":null,"completedAt":null,
     "media":{"idMal":7,"title":{"romaji":"Minato","english":"Harbor & Pier"},"episodes":12,"chapters":null}}]}]}}}"""

private const val ANILIST_MANGA = """{"data":{"MediaListCollection":{"hasNextChunk":false,"lists":[{"entries":[
    {"mediaId":21,"status":"PAUSED","score":70,"progress":11,"repeat":0,"notes":"","startedAt":null,"completedAt":null,
     "media":{"idMal":null,"title":{"romaji":"Paper Moon","english":null},"episodes":null,"chapters":30}}]}]}}}"""

private const val MAL_ANIME = """{"data":[
  {"node":{"id":7,"title":"Harbor & Pier","num_episodes":12},
   "list_status":{"status":"completed","score":8,"num_episodes_watched":12,"is_rewatching":false,"num_times_rewatched":2,"start_date":"2024-03-01","finish_date":"2024-04","comments":"Again some day"}},
  {"node":{"id":8,"title":"Static Nine","num_episodes":0},
   "list_status":{"status":"on_hold","score":0,"num_episodes_watched":3,"is_rewatching":false}}],
  "paging":{"next":"https://elsewhere.test/v2/users/@me/animelist?offset=2"}}"""

private const val MAL_ANIME_REST = """{"data":[{"node":{"id":9,"title":"Lantern Street"},"list_status":{"status":"completed","is_rewatching":true}}],"paging":{}}"""

private const val MAL_MANGA = """{"data":[{"node":{"id":7,"title":"Paper Moon","num_chapters":30},"list_status":{"status":"plan_to_read","score":0,"num_chapters_read":11,"is_rereading":false,"num_times_reread":1}}],"paging":{}}"""

/** docs/backup.md, "Lists of a tracking service": what an account's lists hold here, read once when the user asks. */
class TrackerListsTest {
    private class Call(val method: HttpMethod, val url: Url, val body: String, val auth: String?)

    private val calls = mutableListOf<Call>()
    private var now = 1_000_000L
    private var answer: suspend MockRequestHandleScope.(Call) -> HttpResponseData = { json("{}") }

    private val graph: TestGraph = testGraph(
        http = HttpClient(MockEngine { req -> answer(Call(req.method, req.url, req.body.toByteArray().decodeToString(), req.headers[HttpHeaders.Authorization]).also { calls += it }) }) { expectSuccess = true },
        clock = { now },
    )
    private val lists: TrackerLists get() = graph.get<TrackerLists>()

    private fun MockRequestHandleScope.json(text: String, status: HttpStatusCode = HttpStatusCode.OK) = respond(text, status, headersOf(HttpHeaders.ContentType, "application/json"))

    private fun MockRequestHandleScope.aniList(call: Call): HttpResponseData = when {
        "Viewer" in call.body -> json("""{"data":{"Viewer":{"id":5,"name":"marina"}}}""")
        "\"ANIME\"" in call.body -> json(ANILIST_ANIME)
        else -> json(ANILIST_MANGA)
    }

    private fun MockRequestHandleScope.mal(call: Call): HttpResponseData = when {
        call.url.encodedPath.endsWith("/mangalist") -> json(MAL_MANGA)
        call.url.parameters["offset"] == "0" -> json(MAL_ANIME)
        else -> json(MAL_ANIME_REST)
    }

    private suspend fun signIn(service: TrackerService, refresh: String? = null, expiresAt: Long = Long.MAX_VALUE) = graph.prefs.set(trackerAccountPref(service), TrackerAccount("tok", refresh, expiresAt, "marina", "cid"))

    private suspend fun account(service: TrackerService): TrackerAccount? = graph.prefs.prefValue(trackerAccountPref(service))

    private suspend fun preview(service: TrackerService): ForeignPreview = assertIs<ReadLists.Ready>(lists.read(service)).preview

    // why: reading the lists must never change them (ADR 0005)
    @AfterTest fun nothingIsWritten() {
        for (c in calls) assertTrue(c.method == HttpMethod.Get || (c.method == HttpMethod.Post && "mutation" !in c.body), c.method.value + " " + c.url + " " + c.body)
    }

    @Test fun aniListsListsHoldWhatTheUserSaidOfEachWork() = runTest {
        signIn(TrackerService.ANILIST)
        answer = { aniList(it) }
        val preview = preview(TrackerService.ANILIST)
        assertEquals(ForeignApp.ANILIST, preview.app)
        assertEquals("marina", preview.account)
        assertEquals(mapOf(ForeignKind.SERIES to 2, ForeignKind.COMICS to 1), preview.counts, "an entry on two lists counts once")
        val (done, again) = preview.library.works(ForeignKind.SERIES)
        assertEquals(listOf("21", "https://anilist.co/anime/21"), listOf(done.ref, done.link))
        assertEquals(
            listOf<Any?>(ContentType.VIDEO, "Harbor & Pier", TrackStatus.COMPLETED, 85, 12, 12, 2, "2024-03-01", null, "Again some day", mapOf("anilist" to "21", "mal" to "7")),
            done.work.run { listOf(type, title, status, score, progress, total, repeats, startedOn, finishedOn, notes, ids) },
        )
        assertEquals(listOf<Any?>("Static Nine", TrackStatus.REPEATING, null, 3, null, mapOf("anilist" to "22")), again.work.run { listOf(title, status, score, progress, total, ids) })
        val comic = preview.library.works(ForeignKind.COMICS).single()
        assertEquals(listOf<Any?>("https://anilist.co/manga/21", ContentType.COMIC, TrackStatus.PAUSED, 11, 30), listOf(comic.link) + comic.work.run { listOf(type, status, progress, total) })
        assertTrue(calls.all { it.auth == "Bearer tok" })
        val asked = calls.map { Json.parseToJsonElement(it.body).jsonObject }.filter { "MediaListCollection" in it.getValue("query").jsonPrimitive.content }
        assertEquals(listOf("ANIME" to "5", "MANGA" to "5"), asked.map { it.getValue("variables").jsonObject }.map { it.getValue("type").jsonPrimitive.content to it.getValue("user").jsonPrimitive.content })
        assertTrue(asked.all { q -> listOf("perChunk: 500", "POINT_100").all { it in q.getValue("query").jsonPrimitive.content } }, "a score is asked on the scale it is read by")
    }

    @Test fun aLongAniListIsReadInParts() = runTest {
        signIn(TrackerService.ANILIST)
        fun part(id: Int, more: Boolean) = """{"data":{"MediaListCollection":{"hasNextChunk":$more,"lists":[{"entries":[{"mediaId":$id,"status":"PLANNING","media":{"title":{"romaji":"T$id"}}}]}]}}}"""
        answer = {
            when {
                "Viewer" in it.body -> aniList(it)
                "\"MANGA\"" in it.body -> json(NO_LISTS)
                "\"chunk\":1" in it.body -> json(part(1, more = true))
                "\"chunk\":2" in it.body -> json(part(2, more = true))
                else -> json(part(3, more = false))
            }
        }
        val read = mutableListOf<Pair<ForeignKind, Int>>()
        val preview = assertIs<ReadLists.Ready>(lists.read(TrackerService.ANILIST) { kind, works -> read += kind to works }).preview
        assertEquals(listOf("1", "2", "3"), preview.library.works(ForeignKind.SERIES).map { it.ref })
        assertEquals(listOf(ForeignKind.SERIES to 1, ForeignKind.SERIES to 2, ForeignKind.SERIES to 3, ForeignKind.COMICS to 0), read)
    }

    @Test fun myAnimeListsListsHoldWhatTheUserSaidOfEachWork() = runTest {
        signIn(TrackerService.MAL)
        answer = { mal(it) }
        val preview = preview(TrackerService.MAL)
        assertEquals(ForeignApp.MYANIMELIST, preview.app)
        val (done, paused, again) = preview.library.works(ForeignKind.SERIES)
        assertEquals(listOf("7", "https://myanimelist.net/anime/7"), listOf(done.ref, done.link))
        assertEquals(
            listOf<Any?>(ContentType.VIDEO, "Harbor & Pier", TrackStatus.COMPLETED, 80, 12, 12, 2, "2024-03-01", null, "Again some day", mapOf("mal" to "7")),
            done.work.run { listOf(type, title, status, score, progress, total, repeats, startedOn, finishedOn, notes, ids) },
        )
        assertEquals(listOf<Any?>(TrackStatus.PAUSED, null, 3, null), paused.work.run { listOf(status, score, progress, total) })
        assertEquals(TrackStatus.REPEATING, again.work.status)
        assertEquals(listOf<Any?>(ContentType.COMIC, "Paper Moon", TrackStatus.PLANNED, 11, 30, 1), preview.library.works(ForeignKind.COMICS).single().work.run { listOf(type, title, status, progress, total, repeats) })
        assertEquals(setOf("api.myanimelist.net"), calls.map { it.url.host }.toSet(), "the token goes to no address that an answer names")
        assertEquals(listOf("0", "2", "0"), calls.map { it.url.parameters["offset"] })
        assertTrue(calls.all { it.url.parameters["limit"] == "1000" && it.url.parameters["nsfw"] == "true" })
        val asked = calls.map { it.url.parameters["fields"].orEmpty() }
        assertTrue(listOf("num_episodes", "num_times_rewatched", "comments").all { it in asked.first() }, asked.first())
        assertTrue(listOf("num_chapters", "num_times_reread", "comments").all { it in asked.last() }, asked.last())
        assertTrue(calls.all { it.url.parameters["nsfw"] == "true" }, "MyAnimeList leaves adult works out unless asked")
    }

    @Test fun anAccountAndAFileOfOneServiceNameTheSameWork() = runTest {
        signIn(TrackerService.MAL)
        answer = { mal(it) }
        val imports = graph.get<ForeignImports>()
        assertEquals(4, imports.apply(preview(TrackerService.MAL)).toLink)
        val file = """<myanimelist><anime><series_animedb_id>7</series_animedb_id><series_title>Harbor &amp; Pier</series_title><my_status>Completed</my_status></anime></myanimelist>"""
        val again = imports.apply(assertIs<OpenedImport.Ready>(imports.open("list.xml", file.encodeToByteArray())).preview)
        assertEquals(KindCount(merged = 1), again.counts[ForeignKind.SERIES])
    }

    @Test fun aSavedWorkOfTheOtherServiceIsFound() = runTest {
        signIn(TrackerService.ANILIST)
        answer = { aniList(it) }
        graph.db.tracked().upsert(TrackedWork("x", "a", ContentType.VIDEO, "Harbor", addedAtMillis = 1, updatedAtMillis = 1))
        graph.db.externalIds().put(ExternalId(LocalKeys.tracked("x", "a"), "mal", "7", ExternalIdOrigin.USER, true, 1))
        val report = graph.get<ForeignImports>().apply(preview(TrackerService.ANILIST))
        assertEquals(KindCount(merged = 1, toLink = 1), report.counts[ForeignKind.SERIES])
        // why: the entry there says more than the work here, which would replace it; [nothingIsWritten] looks at what the push sent
        assertEquals(false, graph.db.externalIds().get(LocalKeys.tracked("x", "a"), "anilist")?.confirmed)
        assertEquals(emptyMap<TrackerService, Int>(), graph.get<TrackerPush>().pushOnce(Duration.ZERO).sent.filterValues { it > 0 })
    }

    @Test fun aTitleThatMyAnimeListGivesTwiceCountsOnce() = runTest {
        signIn(TrackerService.MAL)
        answer = { call -> if (call.url.parameters["offset"] == "2") json(MAL_ANIME_REST.replace("\"id\":9", "\"id\":8")) else mal(call) }
        assertEquals(listOf("7", "8"), preview(TrackerService.MAL).library.works(ForeignKind.SERIES).map { it.ref })
    }

    @Test fun nobodySignedInAsksForNothing() = runTest {
        assertEquals(ReadLists.SignedOut, lists.read(TrackerService.ANILIST))
        graph.prefs.set(trackerAccountPref(TrackerService.MAL), TrackerAccount("tok", "r", Long.MAX_VALUE, "marina", "cid", needsLogin = true))
        assertEquals(ReadLists.SignedOut, lists.read(TrackerService.MAL))
        assertTrue(calls.isEmpty())
    }

    @Test fun aRefusedTokenThatCannotBeRenewedSignsOut() = runTest {
        signIn(TrackerService.ANILIST)
        answer = { json("""{"errors":[{"message":"Invalid token","status":400}],"data":null}""", HttpStatusCode.BadRequest) }
        assertEquals(ReadLists.SignedOut, lists.read(TrackerService.ANILIST))
        assertEquals(true, account(TrackerService.ANILIST)?.needsLogin)
    }

    @Test fun aRefusedTokenIsRenewedOnce() = runTest {
        signIn(TrackerService.MAL, refresh = "r")
        answer = { call ->
            when {
                call.url.encodedPath.endsWith("/token") -> json("""{"access_token":"new","refresh_token":"newr","expires_in":3600}""")
                call.auth == "Bearer new" -> mal(call)
                else -> json("{}", HttpStatusCode.Unauthorized)
            }
        }
        assertEquals(mapOf(ForeignKind.SERIES to 3, ForeignKind.COMICS to 1), preview(TrackerService.MAL).counts)
        assertEquals(TrackerAccount("new", "newr", now + 3_600_000, "marina", "cid"), account(TrackerService.MAL))
    }

    @Test fun aRenewedTokenThatIsRefusedTooSignsOut() = runTest {
        signIn(TrackerService.MAL, refresh = "r")
        answer = { call -> if (call.url.encodedPath.endsWith("/token")) json("""{"access_token":"new","refresh_token":"newr","expires_in":3600}""") else json("{}", HttpStatusCode.Unauthorized) }
        assertEquals(ReadLists.SignedOut, lists.read(TrackerService.MAL))
        assertEquals(true, account(TrackerService.MAL)?.needsLogin)
    }

    @Test fun aTokenThatThePushRenewedMeanwhileIsTaken() = runTest {
        signIn(TrackerService.MAL, refresh = "r")
        answer = { call ->
            if (call.auth == "Bearer new") {
                mal(call)
            } else {
                graph.prefs.set(trackerAccountPref(TrackerService.MAL), TrackerAccount("new", "newr", Long.MAX_VALUE, "marina", "cid"))
                json("{}", HttpStatusCode.Unauthorized)
            }
        }
        assertEquals(4, preview(TrackerService.MAL).counts.values.sum())
        assertTrue(calls.none { it.url.encodedPath.endsWith("/token") })
    }

    @Test fun aServiceThatFailsIsToldAndKeepsTheAccount() = runTest {
        signIn(TrackerService.MAL)
        answer = { json("{}", HttpStatusCode.ServiceUnavailable) }
        assertIs<ReadLists.Failed>(lists.read(TrackerService.MAL))
        assertEquals(false, account(TrackerService.MAL)?.needsLogin)
    }

    @Test fun onlyAServiceWithAKnownFileOffersOne() {
        assertEquals(listOf(TrackerService.MAL), TrackerService.entries.filter { it.hasListFile })
    }
}
