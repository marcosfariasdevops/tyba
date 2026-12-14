package io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.segmentColorPref
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IntegrationsTest {
    private val id = "dQw4w9WgXcQ"
    private val item = PlayItem("youtube", id, ContentType.VIDEO, "Original", "https://www.youtube.com/watch?v=$id")
    private val config = DeArrowConfig("https://da.test", "https://thumb.test", titles = true, thumbnails = true)

    @Test fun videoIds() {
        assertEquals(id, youtubeVideoId("https://www.youtube.com/watch?v=$id&t=3"))
        assertEquals(id, youtubeVideoId("https://youtu.be/$id"))
        assertEquals(id, youtubeVideoId("https://m.youtube.com/shorts/$id"))
        assertEquals(id, youtubeVideoId("https://youtube.com/live/$id"))
        assertNull(youtubeVideoId("https://www.youtube.com/channel/UCuAXFkgsw1L7xaCfnd5JJOw"))
        assertNull(youtubeVideoId("https://evil.test/watch?v=$id"))
        assertNull(youtubeVideoId("https://www.youtube.com/watch?v=short"))
    }

    @Test fun hashPrefixIsFourHex() = assertEquals(4, hashPrefix(id).length)

    @Test fun servers() = runBlocking {
        val lib = testLibrary()
        assertEquals("https://sponsor.ajay.app", lib.streams.integrationServer(IntegrationServer.SPONSORBLOCK).first())
        assertFalse(lib.streams.setIntegrationServer(IntegrationServer.SPONSORBLOCK, "not a url"))
        assertTrue(lib.streams.setIntegrationServer(IntegrationServer.SPONSORBLOCK, " https://sb.test/ "))
        assertEquals("https://sb.test", lib.streams.integrationServer(IntegrationServer.SPONSORBLOCK).first())
        assertTrue(lib.streams.setIntegrationServer(IntegrationServer.SPONSORBLOCK, ""))
        assertEquals("https://sponsor.ajay.app", lib.streams.integrationServer(IntegrationServer.SPONSORBLOCK).first())
    }

    @Test fun sponsorBlockParse() {
        val body = """[{"videoID":"other","segments":[{"category":"sponsor","segment":[1,2]}]},
            {"videoID":"$id","segments":[{"category":"sponsor","segment":[10.5,20],"actionType":"skip","UUID":"x"},
            {"category":"music_offtopic","segment":[30,40]},{"category":"intro","segment":[50,60],"actionType":"mute"}]}]"""
        assertEquals(listOf(Segment(10.5, 20.0, SegmentCategory.SPONSOR)), parseSponsorBlock(body, id))
    }

    @Test fun sponsorBlockOnlyWhenOn() = runBlocking {
        var calls = 0
        val lib = testLibrary(
            HttpClient(
                MockEngine { req ->
                    calls++
                    assertEquals("/api/skipSegments/${hashPrefix(id)}", req.url.encodedPath)
                    assertFalse("recap" in req.url.parameters["categories"].orEmpty())
                    assertTrue("filler" in req.url.parameters["categories"].orEmpty())
                    respond("""[{"videoID":"$id","segments":[{"category":"filler","segment":[5,9]}]}]""")
                },
            ),
        )
        assertEquals(emptyList(), lib.streams.fetchSegments(item))
        assertEquals(0, calls)
        lib.set(IntegrationSwitch.SPONSORBLOCK.pref, true)
        assertEquals(listOf(Segment(5.0, 9.0, SegmentCategory.FILLER)), lib.streams.fetchSegments(item))
        assertEquals(emptyList(), lib.streams.fetchSegments(item.copy(url = "https://peertube.test/w/abc")))
        assertEquals(1, calls)
    }

    @Test fun sponsorBlockNotFoundIsEmpty() = runBlocking {
        val lib = testLibrary(HttpClient(MockEngine { respond("Not Found", HttpStatusCode.NotFound) }) { expectSuccess = true })
        lib.set(IntegrationSwitch.SPONSORBLOCK.pref, true)
        assertEquals(emptyList(), lib.streams.fetchSegments(item))
    }

    @Test fun brandingPicksTopUsableSubmission() {
        val body = """{"$id":{"titles":[{"title":"Bad","votes":-1,"locked":false,"original":false},
            {"title":"The >NASA Video","votes":2,"locked":false,"original":false}],
            "thumbnails":[{"timestamp":12.5,"votes":0,"locked":false,"original":false}],"randomTime":0.3}}"""
        assertEquals(Branding("The NASA Video", "https://thumb.test/api/v1/getThumbnail?videoID=$id&time=12.5&generateNow=true"), parseBranding(body, id, config))
        assertEquals(Branding(null, null), parseBranding(body, id, config.copy(titles = false, thumbnails = false)))
    }

    @Test fun randomFrameWhenNoSubmission() {
        val body = """{"$id":{"titles":[],"thumbnails":[],"randomTime":0.25,"videoDuration":200}}"""
        val url = "https://thumb.test/api/v1/getThumbnail?videoID=$id&time=50.0&generateNow=true"
        assertEquals(url, parseBranding(body, id, config.copy(randomFrame = true)).thumbnail)
        assertNull(parseBranding(body, id, config).thumbnail)
    }

    @Test fun randomFrameUsesItemDuration() {
        val body = """{"$id":{"titles":[],"thumbnails":[],"randomTime":0.5}}"""
        val on = config.copy(randomFrame = true)
        assertEquals("https://thumb.test/api/v1/getThumbnail?videoID=$id&time=20.0&generateNow=true", parseBranding(body, id, on, 40).thumbnail)
        assertNull(parseBranding(body, id, on).thumbnail)
    }

    @Test fun randomFrameKeepsVotedOriginal() {
        val body = """{"$id":{"titles":[],"thumbnails":[{"original":true,"votes":3}],"randomTime":0.5,"videoDuration":100}}"""
        assertNull(parseBranding(body, id, config.copy(randomFrame = true)).thumbnail)
    }

    @Test fun deArrowTimeFormat() {
        assertEquals("10.0", deArrowTime(10.0))
        assertEquals("12.5", deArrowTime(12.5))
        assertEquals("0.0", deArrowTime(0.0001))
        assertEquals("1234.568", deArrowTime(1234.5678))
    }

    @Test fun deArrowConfigCarriesRandomFrame() = runBlocking {
        val lib = testLibrary()
        lib.set(IntegrationSwitch.DEARROW.pref, true)
        lib.set(IntegrationSwitch.DEARROW_RANDOM_FRAME.pref, true)
        assertEquals(true, lib.streams.deArrowConfig().first()?.randomFrame)
    }

    @Test fun brandingKeepsOriginal() {
        val body = """{"$id":{"titles":[{"title":"Original","votes":5,"original":true}],"thumbnails":[{"original":true,"votes":3}]}}"""
        assertEquals(Branding(null, null), parseBranding(body, id, config))
        assertEquals(Branding(null, null), parseBranding("{}", id, config))
    }

    @Test fun brandingCachedPerVideo() = runBlocking {
        var calls = 0
        val lib = testLibrary(
            HttpClient(
                MockEngine {
                    calls++
                    respond("""{"$id":{"titles":[{"title":"Better","votes":1}],"thumbnails":[]}}""")
                },
            ),
        )
        assertEquals(Branding("Better", null), lib.branding.get(config, item))
        assertEquals(Branding("Better", null), lib.branding.get(config, item))
        assertNull(lib.branding.get(config, item.copy(url = "https://peertube.test/w/abc")))
        assertEquals(1, calls)
    }

    @Test fun deArrowConfigOffByDefault() = runBlocking {
        val lib = testLibrary()
        assertNull(lib.streams.deArrowConfig().first())
        lib.set(IntegrationSwitch.DEARROW.pref, true)
        assertEquals(DeArrowConfig("https://sponsor.ajay.app", "https://dearrow-thumb.ajay.app", true, true), lib.streams.deArrowConfig().first())
    }

    @Test fun segmentColorRoundTrip() = runBlocking {
        val lib = testLibrary()
        lib.set(segmentColorPref(SegmentCategory.SPONSOR), 0xFFFF0000)
        assertEquals(mapOf(SegmentCategory.SPONSOR to 0xFFFF0000), lib.streams.segmentColors().first())
        lib.set(segmentColorPref(SegmentCategory.SPONSOR), null)
        assertEquals(emptyMap(), lib.streams.segmentColors().first())
    }

    private val rydBody = """{"id":"$id","dateCreated":"2021","likes":18000000,"dislikes":500000,"rating":4.8,"viewCount":1600000000,"deleted":false}"""

    @Test fun votesParse() {
        assertEquals(Votes(18000000, 500000), parseVotes(rydBody))
        assertNull(parseVotes("""{"id":"x"}"""))
    }

    @Test fun votesOnlyWhenOnAndYouTube() = runBlocking {
        var calls = 0
        val lib = testLibrary(
            HttpClient(
                MockEngine { req ->
                    calls++
                    assertEquals("/votes", req.url.encodedPath)
                    assertEquals(id, req.url.parameters["videoId"])
                    respond(rydBody)
                },
            ),
        )
        assertNull(lib.streams.dislikeVotes(item))
        assertEquals(0, calls)
        lib.set(IntegrationSwitch.RYD.pref, true)
        assertEquals(Votes(18000000, 500000), lib.streams.dislikeVotes(item))
        assertNull(lib.streams.dislikeVotes(item.copy(url = "https://peertube.test/w/abc")))
        assertEquals(1, calls)
    }

    @Test fun votesServerSetting() = runBlocking {
        var host = ""
        val lib = testLibrary(
            HttpClient(
                MockEngine { req ->
                    host = req.url.host
                    respond(rydBody)
                },
            ),
        )
        assertEquals("https://returnyoutubedislikeapi.com", lib.streams.integrationServer(IntegrationServer.RYD).first())
        lib.set(IntegrationSwitch.RYD.pref, true)
        assertTrue(lib.streams.setIntegrationServer(IntegrationServer.RYD, "https://ryd.test/"))
        lib.streams.dislikeVotes(item)
        assertEquals("ryd.test", host)
    }

    @Test fun votesNotFoundIsNull() = runBlocking {
        val lib = testLibrary(HttpClient(MockEngine { respond("Not Found", HttpStatusCode.NotFound) }) { expectSuccess = true })
        lib.set(IntegrationSwitch.RYD.pref, true)
        assertNull(lib.streams.dislikeVotes(item))
    }
}
