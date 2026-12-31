package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import io.ktor.http.parseQueryString
import kotlinx.coroutines.runBlocking
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class TrackerLoginTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val bodies = mutableListOf<String>()

    private fun graph(redirects: LoopbackRedirects = FakeLoopbackRedirects { null }) = testGraph(
        loopbackRedirects = redirects,
        http = HttpClient(
            MockEngine { req ->
                bodies += req.body.toByteArray().decodeToString()
                when {
                    req.url.host == "graphql.anilist.co" -> respond("""{"data":{"Viewer":{"name":"Ann"}}}""", HttpStatusCode.OK, json)
                    req.url.encodedPath.endsWith("/token") -> respond("""{"access_token":"a","refresh_token":"r","expires_in":3600}""", HttpStatusCode.OK, json)
                    req.url.encodedPath.endsWith("/users/@me") -> respond("""{"name":"Mia"}""", HttpStatusCode.OK, json)
                    else -> respond("", HttpStatusCode.NotFound)
                }
            },
        ) { expectSuccess = true },
    )

    @Test fun anAniListRedirectStoresTheAccount() = runBlocking {
        val lib = graph()
        val url = lib.trackerLogin.begin(TrackerService.ANILIST, "id")
        assertEquals("https://anilist.co/api/v2/oauth/authorize", url.substringBefore('?'))
        val state = Url(url).parameters["state"]
        val r = lib.trackerLogin.complete("http://localhost:47615/callback#access_token=tok&token_type=Bearer&expires_in=31536000&state=$state")
        assertEquals(TrackerLoginResult.SignedIn(TrackerService.ANILIST, "Ann"), r)
        val a = lib.prefs.prefValue(trackerAccountPref(TrackerService.ANILIST))!!
        assertEquals("tok", a.token)
        assertEquals("Ann", a.userName)
        assertEquals("id", a.clientId)
        assertEquals(1_000_000L + 31_536_000_000L, a.expiresAtMillis)
    }

    @Test fun anAniListRedirectWithAWrongOrMissingStateIsRefused() = runBlocking<Unit> {
        val lib = graph()
        val state = Url(lib.trackerLogin.begin(TrackerService.ANILIST, "id")).parameters["state"]
        for (tail in listOf("&state=other", "")) {
            val r = lib.trackerLogin.complete("http://localhost:47615/callback#access_token=tok&expires_in=5$tail")
            assertEquals(TrackerLoginResult.Failed(TrackerService.ANILIST, "wrong state"), r)
        }
        assertNull(lib.prefs.prefValue(trackerAccountPref(TrackerService.ANILIST)))
        // why: a refused redirect leaves the sign-in waiting for the real one
        val ok = lib.trackerLogin.complete("http://localhost:47615/callback#access_token=tok&expires_in=5&state=$state")
        assertIs<TrackerLoginResult.SignedIn>(ok)
    }

    @Test fun aMalRedirectExchangesTheCode() = runBlocking {
        val lib = graph()
        val params = Url(lib.trackerLogin.begin(TrackerService.MAL, "id")).parameters
        val r = lib.trackerLogin.complete("http://localhost:47615/callback?code=c&state=${params["state"]}")
        assertEquals(TrackerLoginResult.SignedIn(TrackerService.MAL, "Mia"), r)
        assertEquals(params["code_challenge"], parseQueryString(bodies.first())["code_verifier"])
        val a = lib.prefs.prefValue(trackerAccountPref(TrackerService.MAL))!!
        assertEquals("a", a.token)
        assertEquals("r", a.refreshToken)
        assertEquals(1_000_000L + 3_600_000L, a.expiresAtMillis)
        assertEquals("Mia", a.userName)
    }

    @Test fun aWrongStateIsRefused() = runBlocking {
        val lib = graph()
        lib.trackerLogin.begin(TrackerService.MAL, "id")
        assertIs<TrackerLoginResult.Failed>(lib.trackerLogin.complete("http://localhost:47615/callback?code=c&state=other"))
        assertNull(lib.prefs.prefValue(trackerAccountPref(TrackerService.MAL)))
    }

    @Test fun aRedirectWithoutBeginIsRefused() = runBlocking {
        val lib = graph()
        assertIs<TrackerLoginResult.Failed>(lib.trackerLogin.complete("http://localhost:47615/callback#access_token=tok&expires_in=5"))
        assertIs<TrackerLoginResult.Failed>(lib.trackerLogin.complete("http://localhost:47615/callback?code=c&state=s"))
        assertNull(lib.prefs.prefValue(trackerAccountPref(TrackerService.ANILIST)))
    }

    @Test fun anErrorRedirectIsRefused() = runBlocking {
        val lib = graph()
        lib.trackerLogin.begin(TrackerService.MAL, "id")
        assertIs<TrackerLoginResult.Failed>(lib.trackerLogin.complete("http://localhost:47615/callback?error=access_denied"))
        assertNull(lib.prefs.prefValue(trackerAccountPref(TrackerService.MAL)))
    }

    @Test fun aRefusalEndsOnlyTheSignInWhoseStateItCarries() = runBlocking {
        val lib = graph()
        val anilist = Url(lib.trackerLogin.begin(TrackerService.ANILIST, "id")).parameters["state"]
        val mal = Url(lib.trackerLogin.begin(TrackerService.MAL, "id")).parameters["state"]
        assertEquals(TrackerLoginResult.Failed(null, "refused"), lib.trackerLogin.complete("http://localhost:47615/callback?error=access_denied"))
        assertEquals(TrackerLoginResult.Failed(TrackerService.MAL, "refused"), lib.trackerLogin.complete("http://localhost:47615/callback?error=access_denied&state=$mal"))
        assertEquals(TrackerLoginResult.Failed(null, "no sign-in waits for this redirect"), lib.trackerLogin.complete("http://localhost:47615/callback?code=c&state=$mal"))
        assertEquals(TrackerLoginResult.SignedIn(TrackerService.ANILIST, "Ann"), lib.trackerLogin.complete("http://localhost:47615/callback#access_token=tok&expires_in=5&state=$anilist"))
    }

    @Test fun disconnectForgetsTheAccount() = runBlocking {
        val lib = graph()
        val pref = trackerAccountPref(TrackerService.MAL)
        lib.prefs.set(pref, TrackerAccount("t", "r", 9, "Mia", "id"))
        lib.prefs.set(pref, null)
        assertNull(lib.prefs.prefValue(pref))
    }

    @Test fun aSignInOpensItsPageOnceItsReceiverListensAndStoresTheAccount() = runBlocking {
        val opened = mutableListOf<String>()
        val redirects = FakeLoopbackRedirects { "http://localhost:47615/callback?code=c&state=${Url(opened.single()).parameters["state"]}" }
        val lib = graph(redirects)
        val result = lib.trackerLogin.signIn(TrackerService.MAL, "mine") {
            assertEquals(listOf(47615), redirects.opened)
            opened.add(it)
        }
        assertEquals(TrackerLoginResult.SignedIn(TrackerService.MAL, "Mia"), result)
        assertEquals("mine", Url(opened.single()).parameters["client_id"])
        assertEquals("mine", lib.prefs.prefValue(trackerAccountPref(TrackerService.MAL))?.clientId)
    }

    @Test fun aSignInWithAWindowOfItsOwnNeedsNoBrowser() = runBlocking {
        val redirects = FakeLoopbackRedirects(window = true) { null }
        val result = graph(redirects).trackerLogin.signIn(TrackerService.ANILIST, "1") { fail("opened $it") }
        assertEquals(TrackerLoginResult.Failed(TrackerService.ANILIST, "no answer"), result)
        assertEquals("anilist.co", Url(redirects.shown.single()).host)
    }

    @Test fun aSignInThatEndedTakesNoLateAnswer() = runBlocking {
        val opened = mutableListOf<String>()
        val lib = graph(FakeLoopbackRedirects { null })
        lib.trackerLogin.signIn(TrackerService.MAL, "id") { opened.add(it) }
        val late = lib.trackerLogin.complete("http://localhost:47615/callback?code=c&state=${Url(opened.single()).parameters["state"]}")
        assertEquals(TrackerLoginResult.Failed(null, "no sign-in waits for this redirect"), late)
    }

    @Test fun aTakenPortFailsWithoutOpeningAPage() = runBlocking {
        val lib = graph({ throw IOException("taken") })
        assertEquals(TrackerLoginResult.Failed(TrackerService.MAL, "the port is taken"), lib.trackerLogin.signIn(TrackerService.MAL, "id") { fail("opened $it") })
    }

    @Test fun aBrowserThatDoesNotOpenEndsTheSignIn() = runBlocking {
        val lib = graph(FakeLoopbackRedirects { fail("waited") })
        assertEquals(TrackerLoginResult.Failed(TrackerService.MAL, "no browser opened"), lib.trackerLogin.signIn(TrackerService.MAL, "id") { false })
    }

    // why: what was sent belongs to the account it was sent to, so another one has none of it yet
    @Test fun anotherAccountIsSentEverythingAgain() = runBlocking {
        val lib = graph()
        val pushed = trackerPushedPref(TrackerService.ANILIST)
        val sent = mapOf("work" to "entry")
        for ((name, kept) in listOf("Ann" to sent, "Bob" to emptyMap())) {
            lib.prefs.set(trackerAccountPref(TrackerService.ANILIST), TrackerAccount("old", null, 9, name, "id", needsLogin = true))
            lib.prefs.set(pushed, sent)
            val state = Url(lib.trackerLogin.begin(TrackerService.ANILIST, "id")).parameters["state"]
            assertIs<TrackerLoginResult.SignedIn>(lib.trackerLogin.complete("http://localhost:47615/callback#access_token=tok&expires_in=5&state=$state"))
            assertEquals(kept, lib.prefs.prefValue(pushed), name)
        }
    }

    // why: disconnecting leaves the list to the next push, and the next sign-in can come before it
    @Test fun aListLeftByADisconnectedAccountIsNotTheNextOnes() = runBlocking {
        val lib = graph()
        val pushed = trackerPushedPref(TrackerService.ANILIST)
        lib.prefs.set(pushed, mapOf("work" to "entry"))
        val state = Url(lib.trackerLogin.begin(TrackerService.ANILIST, "id")).parameters["state"]
        assertIs<TrackerLoginResult.SignedIn>(lib.trackerLogin.complete("http://localhost:47615/callback#access_token=tok&expires_in=5&state=$state"))
        assertEquals(emptyMap(), lib.prefs.prefValue(pushed))
    }

    @Test fun eachServiceKnowsItsClientIds() {
        assertTrue(TrackerService.ANILIST.isClientId("31482"))
        assertTrue(TrackerService.MAL.isClientId("0123456789abcdef".repeat(2)))
        for (wrong in listOf("", " 31482", "0123456789abcdef", "secret")) for (service in TrackerService.entries) assertFalse(service.isClientId(wrong), "$service $wrong")
    }
}
