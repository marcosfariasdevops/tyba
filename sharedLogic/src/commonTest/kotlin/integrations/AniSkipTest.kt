package io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MediaLinkMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.fetchSegments
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.linkTracker
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class AniSkipTest {
    private val body = """{"found":true,"results":[
        {"interval":{"startTime":10.5,"endTime":100},"skipType":"op","skipId":"a","episodeLength":1400},
        {"interval":{"startTime":1300,"endTime":1400},"skipType":"mixed-ed","skipId":"b","episodeLength":1400},
        {"interval":{"startTime":0,"endTime":10},"skipType":"recap","skipId":"c","episodeLength":1400},
        {"interval":{"startTime":5,"endTime":6},"skipType":"preview","skipId":"d","episodeLength":1400}]}"""
    private val expected = listOf(
        Segment(0.0, 10.0, SegmentCategory.RECAP),
        Segment(10.5, 100.0, SegmentCategory.INTRO),
        Segment(1300.0, 1400.0, SegmentCategory.OUTRO),
    )
    private val work = TrackedWork("src", "series", ContentType.VIDEO, "Show", addedAtMillis = 0, updatedAtMillis = 0)
    private fun item(number: Double? = 3.0, type: ContentType = ContentType.VIDEO, entry: Boolean = true) = PlayItem(
        "src",
        "ep3",
        type,
        "Episode",
        "https://example.org/ep3",
        durationSeconds = 1400,
        entry = if (entry) EntryRef("series", "Show", number = number) else null,
    )

    private class Calls(val requests: MutableList<HttpRequestData> = mutableListOf()) {
        val aniskip get() = requests.filter { it.url.host == "api.aniskip.com" }
        val anilist get() = requests.filter { it.url.host == "graphql.anilist.co" }
    }

    private fun library(calls: Calls, status: HttpStatusCode = HttpStatusCode.OK) = testLibrary(
        HttpClient(
            MockEngine { req ->
                calls.requests += req
                if (req.url.host == "graphql.anilist.co") {
                    respond("""{"data":{"Media":{"idMal":21}}}""")
                } else {
                    respond(if (status == HttpStatusCode.OK) body else "Not Found", status)
                }
            },
        ) { expectSuccess = true },
    )

    @Test fun parseMapsTypes() {
        assertEquals(listOf(Segment(10.5, 100.0, SegmentCategory.INTRO), Segment(1300.0, 1400.0, SegmentCategory.OUTRO), Segment(0.0, 10.0, SegmentCategory.RECAP)), parseAniSkip(body))
        assertEquals(emptyList(), parseAniSkip("""{"found":false,"results":[]}"""))
        assertEquals(emptyList(), parseAniSkip("""{"found":true,"results":[{"interval":{"startTime":5,"endTime":5},"skipType":"op"}]}"""))
    }

    @Test fun offSendsNothing() = runBlocking {
        val calls = Calls()
        val lib = library(calls)
        lib.linkTracker(work, TrackerService.MAL, "21")
        assertEquals(emptyList(), lib.fetchSegments(item()))
        assertEquals(0, calls.requests.size)
    }

    @Test fun malLinkSendsTheEpisode() = runBlocking {
        val calls = Calls()
        val lib = library(calls)
        lib.set(IntegrationSwitch.ANISKIP.pref, true)
        lib.linkTracker(work, TrackerService.MAL, "21")
        assertEquals(expected, lib.fetchSegments(item()))
        val req = calls.aniskip.single()
        assertEquals("/v2/skip-times/21/3", req.url.encodedPath)
        assertEquals(listOf("op", "ed", "mixed-op", "mixed-ed", "recap"), req.url.parameters.getAll("types"))
        assertEquals("1400", req.url.parameters["episodeLength"])
        assertEquals(0, calls.anilist.size)
    }

    @Test fun anilistLinkAsksForTheMalId() = runBlocking {
        val calls = Calls()
        val lib = library(calls)
        lib.set(IntegrationSwitch.ANISKIP.pref, true)
        lib.linkTracker(work, TrackerService.ANILIST, "5114")
        assertEquals(expected, lib.fetchSegments(item()))
        assertEquals(1, calls.anilist.size)
        assertEquals(true, calls.anilist.single().body.toByteArray().decodeToString().contains("idMal"))
        assertEquals("/v2/skip-times/21/3", calls.aniskip.single().url.encodedPath)
    }

    @Test fun aMediaLinkReferenceNeedsNoAnilist() = runBlocking {
        val calls = Calls()
        val lib = library(calls)
        lib.set(IntegrationSwitch.ANISKIP.pref, true)
        val id = lib.db.mediaLinks().insert(MediaLink(name = "Show"))
        lib.db.mediaLinks().addMembers(
            listOf(
                MediaLinkMember(id, "src", SubscriptionKind.SERIES, "series", "Show", position = 0),
                MediaLinkMember(id, MemberKey.REFERENCE_SOURCE, SubscriptionKind.SERIES, "mal:21", "Show", position = 1),
            ),
        )
        assertEquals(expected, lib.fetchSegments(item()))
        assertEquals(0, calls.anilist.size)
        assertEquals("/v2/skip-times/21/3", calls.aniskip.single().url.encodedPath)
    }

    @Test fun aMediaLinkMyAnimeListUrlWorks() = runBlocking {
        val calls = Calls()
        val lib = library(calls)
        lib.set(IntegrationSwitch.ANISKIP.pref, true)
        val id = lib.db.mediaLinks().insert(MediaLink(name = "Show"))
        lib.db.mediaLinks().addMembers(
            listOf(
                MediaLinkMember(id, "src", SubscriptionKind.SERIES, "series", "Show", position = 0),
                MediaLinkMember(id, "mal", SubscriptionKind.SERIES, "x", "Show", url = "https://myanimelist.net/anime/21/One_Piece", position = 1),
            ),
        )
        assertEquals(expected, lib.fetchSegments(item()))
        assertEquals("/v2/skip-times/21/3", calls.aniskip.single().url.encodedPath)
    }

    @Test fun noIdNoRequest() = runBlocking {
        val calls = Calls()
        val lib = library(calls)
        lib.set(IntegrationSwitch.ANISKIP.pref, true)
        assertEquals(emptyList(), lib.fetchSegments(item()))
        assertEquals(0, calls.requests.size)
    }

    @Test fun itemsThatAreNotWholeEpisodesNoRequest() = runBlocking {
        val calls = Calls()
        val lib = library(calls)
        lib.set(IntegrationSwitch.ANISKIP.pref, true)
        lib.linkTracker(work, TrackerService.MAL, "21")
        for (i in listOf(item(number = 3.5), item(number = 0.0), item(number = null), item(entry = false), item(type = ContentType.MUSIC))) {
            assertEquals(emptyList(), lib.fetchSegments(i))
        }
        assertEquals(0, calls.requests.size)
    }

    @Test fun notFoundIsEmpty() = runBlocking {
        val calls = Calls()
        val lib = library(calls, HttpStatusCode.NotFound)
        lib.set(IntegrationSwitch.ANISKIP.pref, true)
        lib.linkTracker(work, TrackerService.MAL, "21")
        assertEquals(emptyList(), lib.fetchSegments(item()))
        assertEquals(1, calls.aniskip.size)
    }
}
