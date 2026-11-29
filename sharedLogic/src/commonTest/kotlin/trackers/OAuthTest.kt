package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.ktor.http.Url
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OAuthTest {
    @Test fun aniListAuthorizeUrlCarriesClientAndTokenType() {
        val url = Url(aniListAuthorizeUrl("abc", "st"))
        assertEquals("anilist.co", url.host)
        assertEquals("/api/v2/oauth/authorize", url.encodedPath)
        assertEquals("abc", url.parameters["client_id"])
        assertEquals("token", url.parameters["response_type"])
        assertEquals("st", url.parameters["state"])
    }

    @Test fun malAuthorizeUrlCarriesPkcePlain() {
        val url = Url(malAuthorizeUrl("cid", TrackerRedirects.MAL_ANDROID, "ver", "st ate"))
        assertEquals("myanimelist.net", url.host)
        assertEquals("/v1/oauth2/authorize", url.encodedPath)
        assertEquals("code", url.parameters["response_type"])
        assertEquals("cid", url.parameters["client_id"])
        assertEquals("tyba://mal-auth", url.parameters["redirect_uri"])
        assertEquals("ver", url.parameters["code_challenge"])
        assertEquals("plain", url.parameters["code_challenge_method"])
        assertEquals("st ate", url.parameters["state"])
    }

    @Test fun verifierLengthAndAlphabet() {
        val v = pkceVerifier()
        assertTrue(v.length in 43..128)
        assertTrue(v.all { (it.isLetterOrDigit() && it.code < 128) || it in "-._~" })
        assertNotEquals(v, pkceVerifier())
    }

    @Test fun aniListTokenFromFragment() {
        val tail = "#access_token=abc&token_type=Bearer&expires_in=31536000"
        assertEquals("abc" to 31536000L, aniListTokenFrom(TrackerRedirects.DESKTOP + tail))
        assertEquals("abc" to 31536000L, aniListTokenFrom(TrackerRedirects.ANILIST_ANDROID + tail))
    }

    @Test fun aniListStateFromFragment() {
        assertEquals("s1", aniListStateFrom(TrackerRedirects.DESKTOP + "#access_token=abc&state=s1"))
        assertNull(aniListStateFrom(TrackerRedirects.DESKTOP + "#access_token=abc"))
    }

    @Test fun aniListTokenAbsent() {
        assertNull(aniListTokenFrom("http://localhost:47615/callback"))
        assertNull(aniListTokenFrom("http://localhost:47615/callback#error=access_denied"))
    }

    @Test fun malCodeNeedsMatchingState() {
        assertEquals("c0de", malCodeFrom("http://localhost:47615/callback?code=c0de&state=s1", "s1"))
        assertEquals("c0de", malCodeFrom("tyba://mal-auth?code=c0de&state=s1", "s1"))
        assertNull(malCodeFrom("http://localhost:47615/callback?code=c0de&state=other", "s1"))
        assertNull(malCodeFrom("http://localhost:47615/callback?code=c0de", "s1"))
    }

    @Test fun errorRedirectGivesNoCode() {
        assertNull(malCodeFrom("http://localhost:47615/callback?error=access_denied&state=s1", "s1"))
    }
}
