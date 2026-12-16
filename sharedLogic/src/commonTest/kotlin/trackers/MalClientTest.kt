package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.http.parseQueryString
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MalClientTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val requests = mutableListOf<Pair<HttpRequestData, String>>()

    private fun client(handler: MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): MalClient {
        val http = HttpClient(
            MockEngine { req ->
                requests += req to req.body.toByteArray().decodeToString()
                handler(req)
            },
        ) { expectSuccess = true }
        return MalClient(http, "cid", "https://api.test/v2", "https://auth.test/oauth2")
    }

    private val ok = "{}"
    private fun entry(status: TrackStatus = TrackStatus.CURRENT, score: Int? = 85) = TrackerEntry(status, score, 4, 2, "2024-01-02", "2024-02-03")

    @Test fun exchangePostsVerifierAndRedirect() = runBlocking {
        val api = client { respond("""{"access_token":"a","refresh_token":"r","expires_in":3600}""", HttpStatusCode.OK, json) }
        val t = api.exchange("code1", "ver", TrackerRedirects.DESKTOP, now = 1000)
        assertEquals(MalTokens("a", "r", 1000 + 3600 * 1000L), t)
        val (req, body) = requests.single()
        assertEquals(HttpMethod.Post, req.method)
        assertEquals("https://auth.test/oauth2/token", req.url.toString())
        val f = parseQueryString(body)
        assertEquals("cid", f["client_id"])
        assertEquals("authorization_code", f["grant_type"])
        assertEquals("code1", f["code"])
        assertEquals("ver", f["code_verifier"])
        assertEquals(TrackerRedirects.DESKTOP, f["redirect_uri"])
    }

    @Test fun refreshPostsRefreshToken() = runBlocking {
        val api = client { respond("""{"access_token":"a2","refresh_token":"r2","expires_in":10}""", HttpStatusCode.OK, json) }
        val t = api.refresh("r1", now = 5)
        assertEquals(MalTokens("a2", "r2", 5 + 10_000L), t)
        val f = parseQueryString(requests.single().second)
        assertEquals("refresh_token", f["grant_type"])
        assertEquals("r1", f["refresh_token"])
        assertEquals("cid", f["client_id"])
    }

    @Test fun userNameReadsMe() = runBlocking {
        val api = client { respond("""{"id":1,"name":"neo"}""", HttpStatusCode.OK, json) }
        assertEquals("neo", api.userName("tok"))
        val req = requests.single().first
        assertEquals("https://api.test/v2/users/@me", req.url.toString().substringBefore('?'))
        assertEquals("Bearer tok", req.headers[HttpHeaders.Authorization])
    }

    @Test fun saveAnimeUsesAnimePathAndFields() = runBlocking {
        val api = client { respond(ok, HttpStatusCode.OK, json) }
        api.save("tok", "21", comic = false, entry = entry())
        val (req, body) = requests.single()
        assertEquals(HttpMethod.Patch, req.method)
        assertEquals("/v2/anime/21/my_list_status", req.url.encodedPath)
        assertEquals("Bearer tok", req.headers[HttpHeaders.Authorization])
        val f = parseQueryString(body)
        assertEquals("watching", f["status"])
        assertEquals("9", f["score"])
        assertEquals("4", f["num_watched_episodes"])
        assertEquals("2", f["num_times_rewatched"])
        assertEquals("2024-01-02", f["start_date"])
        assertEquals("2024-02-03", f["finish_date"])
        assertNull(f["is_rewatching"].takeIf { it == "true" })
    }

    @Test fun saveComicUsesMangaPathAndFields() = runBlocking {
        val api = client { respond(ok, HttpStatusCode.OK, json) }
        api.save("tok", "7", comic = true, entry = entry(TrackStatus.PLANNED))
        val (req, body) = requests.single()
        assertEquals("/v2/manga/7/my_list_status", req.url.encodedPath)
        val f = parseQueryString(body)
        assertEquals("plan_to_read", f["status"])
        assertEquals("4", f["num_chapters_read"])
        assertEquals("2", f["num_times_reread"])
    }

    @Test fun repeatingSendsStatusAndFlag() = runBlocking {
        val api = client { respond(ok, HttpStatusCode.OK, json) }
        api.save("tok", "21", comic = false, entry = entry(TrackStatus.REPEATING))
        api.save("tok", "7", comic = true, entry = entry(TrackStatus.REPEATING))
        val (anime, manga) = requests.map { parseQueryString(it.second) }
        assertEquals("watching", anime["status"])
        assertEquals("true", anime["is_rewatching"])
        assertEquals("reading", manga["status"])
        assertEquals("true", manga["is_rereading"])
    }

    @Test fun nullScoreSendsNoScore() = runBlocking {
        val api = client { respond(ok, HttpStatusCode.OK, json) }
        api.save("tok", "21", comic = false, entry = entry(score = null).copy(startedOn = null, finishedOn = null))
        val f = parseQueryString(requests.single().second)
        assertNull(f["score"])
        assertNull(f["start_date"])
        assertNull(f["finish_date"])
    }

    @Test fun searchWithoutTokenSendsClientId() = runBlocking {
        val api = client {
            respond(
                """{"data":[{"node":{"id":5,"title":"Naruto","main_picture":{"medium":"p"},"alternative_titles":{"en":"Naruto EN","synonyms":[]},"start_date":"2002-10-03","num_episodes":220,"media_type":"tv"}}]}""",
                HttpStatusCode.OK,
                json,
            )
        }
        val r = api.search("naruto", comic = false, token = null)
        assertEquals(listOf(TrackerMatch("5", "Naruto", "Naruto EN", 2002, "tv", "p", 220)), r)
        val req = requests.single().first
        assertEquals("cid", req.headers["X-MAL-CLIENT-ID"])
        assertNull(req.headers[HttpHeaders.Authorization])
        assertEquals("/v2/anime", req.url.encodedPath)
        assertEquals("naruto", req.url.parameters["q"])
        assertEquals("10", req.url.parameters["limit"])
    }

    @Test fun searchMangaWithTokenUsesBearer() = runBlocking {
        val api = client { respond("""{"data":[]}""", HttpStatusCode.OK, json) }
        api.search("berserk", comic = true, token = "tok")
        val req = requests.single().first
        assertEquals("/v2/manga", req.url.encodedPath)
        assertEquals("Bearer tok", req.headers[HttpHeaders.Authorization])
    }

    @Test fun shortQueryMakesNoRequest() = runBlocking {
        val api = client { respond(ok, HttpStatusCode.OK, json) }
        assertTrue(api.search("ab", comic = false, token = null).isEmpty())
        assertTrue(requests.isEmpty())
    }

    @Test fun unauthorizedThrowsAuthException() {
        val api = client { respond(ok, HttpStatusCode.Unauthorized, json) }
        assertFailsWith<TrackerAuthException> { runBlocking { api.userName("bad") } }
        assertFailsWith<TrackerAuthException> { runBlocking { api.save("bad", "1", false, entry()) } }
    }
}
