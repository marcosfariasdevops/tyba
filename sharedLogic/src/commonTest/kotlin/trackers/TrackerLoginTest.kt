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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class TrackerLoginTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val bodies = mutableListOf<String>()

    private fun graph() = testGraph(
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

    private val desktop = TrackerClient("id", TrackerRedirects.DESKTOP)

    @Test fun anAniListRedirectStoresTheAccount() = runBlocking {
        val lib = graph()
        val url = lib.trackerLogin.begin(TrackerService.ANILIST, desktop)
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
        val state = Url(lib.trackerLogin.begin(TrackerService.ANILIST, desktop)).parameters["state"]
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
        val params = Url(lib.trackerLogin.begin(TrackerService.MAL, desktop)).parameters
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
        lib.trackerLogin.begin(TrackerService.MAL, desktop)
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
        lib.trackerLogin.begin(TrackerService.MAL, desktop)
        assertIs<TrackerLoginResult.Failed>(lib.trackerLogin.complete("http://localhost:47615/callback?error=access_denied"))
        assertNull(lib.prefs.prefValue(trackerAccountPref(TrackerService.MAL)))
    }

    @Test fun aRefusalEndsOnlyTheSignInWhoseStateItCarries() = runBlocking {
        val lib = graph()
        val anilist = Url(lib.trackerLogin.begin(TrackerService.ANILIST, desktop)).parameters["state"]
        val mal = Url(lib.trackerLogin.begin(TrackerService.MAL, desktop)).parameters["state"]
        assertEquals(TrackerLoginResult.Failed(null, "refused"), lib.trackerLogin.complete("http://localhost:47615/callback?error=access_denied"))
        assertEquals(TrackerLoginResult.Failed(TrackerService.MAL, "refused"), lib.trackerLogin.complete("http://localhost:47615/callback?error=access_denied&state=$mal"))
        assertEquals(TrackerLoginResult.Failed(null, "no sign-in waits for this redirect"), lib.trackerLogin.complete("http://localhost:47615/callback?code=c&state=$mal"))
        assertEquals(TrackerLoginResult.SignedIn(TrackerService.ANILIST, "Ann"), lib.trackerLogin.complete("http://localhost:47615/callback#access_token=tok&expires_in=5&state=$anilist"))
    }

    @Test fun anAppLinkRedirectIsItsServices() = runBlocking {
        val lib = graph()
        val state = Url(lib.trackerLogin.begin(TrackerService.ANILIST, TrackerClient("id", TrackerRedirects.ANILIST_ANDROID))).parameters["state"]
        lib.trackerLogin.begin(TrackerService.MAL, TrackerClient("id", TrackerRedirects.MAL_ANDROID))
        assertEquals(TrackerLoginResult.SignedIn(TrackerService.ANILIST, "Ann"), lib.trackerLogin.complete("tyba://anilist-auth#access_token=tok&expires_in=5&state=$state"))
    }

    @Test fun disconnectForgetsTheAccount() = runBlocking {
        val lib = graph()
        val pref = trackerAccountPref(TrackerService.MAL)
        lib.prefs.set(pref, TrackerAccount("t", "r", 9, "Mia", "id"))
        lib.prefs.set(pref, null)
        assertNull(lib.prefs.prefValue(pref))
    }

    @Test fun aLoopbackSignInWaitsOnTheGraphsReceiverAtTheLoopbackPort() = runBlocking {
        val back = "http://localhost:${TrackerRedirects.LOOPBACK_PORT}/callback?code=c&state=s"
        val redirects = FakeLoopbackRedirects(back)
        val receiver = testGraph(loopbackRedirects = redirects).trackerLogin.openRedirect()
        assertEquals(listOf(TrackerRedirects.LOOPBACK_PORT), redirects.opened)
        assertEquals(back, receiver.await())
    }
}
