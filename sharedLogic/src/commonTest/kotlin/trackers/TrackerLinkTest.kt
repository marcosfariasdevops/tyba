package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LocalKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TrackerLinkTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val requests = mutableListOf<Pair<HttpRequestData, String>>()
    private val work = TrackedWork(
        source = "s",
        seriesId = "1",
        type = ContentType.COMIC,
        title = "Moon Saga",
        addedAtMillis = 0,
        updatedAtMillis = 0,
    )

    private fun http(body: String) = HttpClient(
        MockEngine { req ->
            requests += req to req.body.toByteArray().decodeToString()
            respond(body, HttpStatusCode.OK, json)
        },
    ) { expectSuccess = true }

    private fun account(token: String) = TrackerAccount(token, null, Long.MAX_VALUE, "me", "cid")

    @Test fun searchUsesTheSignedInAccount() = runTest {
        val lib = testLibrary(http = http("""{"data":{"Page":{"media":[{"id":7,"title":{"romaji":"Moon Saga","english":null},"format":"MANGA","chapters":12}]}}}"""))
        assertFailsWith<IllegalStateException> { lib.tracking.searchTracker(TrackerService.ANILIST, "Moon Saga", comic = true) }
        lib.set(trackerAccountPref(TrackerService.ANILIST), account("tok"))
        val found = lib.tracking.searchTracker(TrackerService.ANILIST, "Moon Saga", comic = true)
        assertEquals(listOf("7"), found.map { it.id })
        val (req, body) = requests.single()
        assertEquals("Bearer tok", req.headers[HttpHeaders.Authorization])
        assertEquals(true, "MANGA" in body)
    }

    @Test fun malSearchSendsTheBearerToken() = runTest {
        val lib = testLibrary(http = http("""{"data":[{"node":{"id":42,"title":"Moon Saga"}}]}"""))
        lib.set(trackerAccountPref(TrackerService.MAL), account("mtok"))
        assertEquals(listOf("42"), lib.tracking.searchTracker(TrackerService.MAL, "Moon Saga", comic = false).map { it.id })
        val req = requests.single().first
        assertEquals("Bearer mtok", req.headers[HttpHeaders.Authorization])
        assertEquals("/v2/anime", req.url.encodedPath)
    }

    @Test fun linkingStoresAConfirmedUserId() = runTest {
        val lib = testLibrary(now = 5)
        lib.tracking.link(work, TrackerService.MAL, "42")
        val key = LocalKeys.tracked("s", "1")
        assertEquals(mapOf(TrackerService.MAL to "42"), lib.tracking.links("s", "1").first())
        assertEquals(
            ExternalId(key, "mal", "42", ExternalIdOrigin.USER, confirmed = true, updatedAtMillis = 5),
            lib.db.externalIds().get(key, "mal"),
        )
        lib.tracking.unlink(work, TrackerService.MAL)
        assertEquals(emptyMap(), lib.tracking.links("s", "1").first())
    }
}
