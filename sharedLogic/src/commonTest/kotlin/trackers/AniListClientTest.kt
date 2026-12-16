package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AniListClientTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val requests = mutableListOf<Pair<HttpRequestData, String>>()

    private fun client(handler: MockRequestHandleScope.(HttpRequestData) -> io.ktor.client.request.HttpResponseData): AniListClient {
        val http = HttpClient(
            MockEngine { req ->
                requests += req to req.body.toByteArray().decodeToString()
                handler(req)
            },
        ) { expectSuccess = true }
        return AniListClient(http, "https://gql.test/")
    }

    private fun variables(body: String): JsonObject = Json.parseToJsonElement(body).jsonObject.getValue("variables").jsonObject

    @Test fun saveSendsEntryAsVariables() = runBlocking {
        val api = client { respond("""{"data":{"SaveMediaListEntry":{"id":1}}}""", HttpStatusCode.OK, json) }
        api.save("tok", "21", TrackerEntry(TrackStatus.REPEATING, 85, 4, 2, "2024-03-05", null))
        val (req, body) = requests.single()
        assertEquals(HttpMethod.Post, req.method)
        assertEquals("https://gql.test/", req.url.toString())
        assertEquals("Bearer tok", req.headers[HttpHeaders.Authorization])
        val v = variables(body)
        assertEquals(21, v.getValue("mediaId").jsonPrimitive.int)
        assertEquals("REPEATING", v.getValue("status").jsonPrimitive.content)
        assertEquals(85, v.getValue("scoreRaw").jsonPrimitive.int)
        assertEquals(4, v.getValue("progress").jsonPrimitive.int)
        assertEquals(2, v.getValue("repeat").jsonPrimitive.int)
        val d = v.getValue("startedAt").jsonObject
        assertEquals(listOf(2024, 3, 5), listOf("year", "month", "day").map { d.getValue(it).jsonPrimitive.int })
        assertFalse("completedAt" in v)
    }

    @Test fun nullScoreSendsNoScoreRaw() = runBlocking {
        val api = client { respond("""{"data":{"SaveMediaListEntry":{"id":1}}}""", HttpStatusCode.OK, json) }
        api.save("tok", "21", TrackerEntry(TrackStatus.CURRENT, null, 1, 0, null, null))
        assertFalse("scoreRaw" in variables(requests.single().second))
    }

    private val entry = TrackerEntry(TrackStatus.CURRENT, null, 1, 0, null, null)

    @Test fun aGraphqlErrorAboutTheMediaIsNotAnAuthError() {
        val api = client { respond("""{"errors":[{"message":"Not Found.","status":404}],"data":null}""", HttpStatusCode.OK, json) }
        val e = assertFailsWith<TrackerApiException> { runBlocking { api.save("tok", "21", entry) } }
        assertEquals(404, e.status)
    }

    @Test fun aGraphqlAuthErrorSignsOut() {
        for (error in listOf("""{"message":"Invalid token","status":400}""", """{"message":"x","status":401}""")) {
            val api = client { respond("""{"errors":[$error],"data":null}""", HttpStatusCode.OK, json) }
            assertFailsWith<TrackerAuthException> { runBlocking { api.save("tok", "21", entry) } }
        }
    }

    @Test fun anHttpErrorThatIsNotAuthIsAnApiError() {
        val api = client { respond("{}", HttpStatusCode.TooManyRequests, json) }
        assertEquals(429, assertFailsWith<TrackerApiException> { runBlocking { api.save("tok", "21", entry) } }.status)
        val denied = client { respond("{}", HttpStatusCode.Unauthorized, json) }
        assertFailsWith<TrackerAuthException> { runBlocking { denied.save("tok", "21", entry) } }
    }

    @Test fun nonNumericIdIsRefused() {
        val api = client { respond("{}", HttpStatusCode.OK, json) }
        assertFailsWith<IllegalArgumentException> {
            runBlocking { api.save("tok", "abc", TrackerEntry(TrackStatus.CURRENT, null, 1, 0, null, null)) }
        }
    }

    @Test fun searchParsesResults() = runBlocking {
        val api = client {
            respond(
                """{"data":{"Page":{"media":[
                {"id":1,"title":{"romaji":"Shingeki","english":"Attack on Titan"},"coverImage":{"medium":"c1"},"format":"TV","startDate":{"year":2013},"episodes":25,"chapters":null},
                {"id":2,"title":{"romaji":"Only Romaji","english":null},"coverImage":null,"format":"MANGA","startDate":{"year":null},"episodes":null,"chapters":10}]}}}""",
                HttpStatusCode.OK,
                json,
            )
        }
        val r = api.search("titan", comic = false, token = null)
        assertEquals(2, r.size)
        assertEquals(TrackerMatch("1", "Attack on Titan", "Shingeki", 2013, "TV", "c1", 25), r[0])
        assertEquals(TrackerMatch("2", "Only Romaji", null, null, "MANGA", null, 10), r[1])
        val v = variables(requests.single().second)
        assertEquals("ANIME", v.getValue("type").jsonPrimitive.content)
    }

    @Test fun unauthorizedThrowsAuthException() {
        val api = client { respond("{}", HttpStatusCode.Unauthorized, json) }
        assertFailsWith<TrackerAuthException> { runBlocking { api.viewerName("bad") } }
    }

    @Test fun graphqlErrorsThrowAuthException() {
        val api = client { respond("""{"errors":[{"message":"Invalid token"}],"data":null}""", HttpStatusCode.OK, json) }
        assertFailsWith<TrackerAuthException> { runBlocking { api.viewerName("bad") } }
    }

    @Test fun viewerNameReadsName() = runBlocking {
        val api = client { respond("""{"data":{"Viewer":{"name":"neo"}}}""", HttpStatusCode.OK, json) }
        assertEquals("neo", api.viewerName("tok"))
    }

    @Test fun neverReadsTheList() = runBlocking {
        val api = client { respond("""{"data":{"Viewer":{"name":"n"},"Page":{"media":[]},"SaveMediaListEntry":{"id":1}}}""", HttpStatusCode.OK, json) }
        api.viewerName("t")
        api.search("abc", comic = true, token = "t")
        api.save("t", "1", TrackerEntry(TrackStatus.CURRENT, null, 1, 0, null, null))
        requests.forEach { (_, body) ->
            assertTrue("MediaListCollection" !in body)
            assertTrue("mediaListEntry" !in body)
        }
    }
}
