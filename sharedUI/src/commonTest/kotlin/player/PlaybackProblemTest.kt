package io.gitlab.marcosfariasdev.tyba.sharedui.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentDiskException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentNobodyException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentSpaceException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsOffException
import io.gitlab.marcosfariasdev.tyba.sharedui.core.host
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaybackProblemTest {
    @Test fun aBotCheckReadsAsBotCheck() {
        assertEquals(PlaybackProblem.BOT_CHECK, playbackProblem("Sign in to confirm you’re not a bot. This helps protect our community."))
        assertEquals(PlaybackProblem.BOT_CHECK, playbackProblem("HTTP 429 Too Many Requests"))
    }

    @Test fun aRegionLockWordedUnavailableReadsAsRegion() = assertEquals(PlaybackProblem.REGION, playbackProblem("Video unavailable. The uploader has not made this video available in your country"))

    @Test fun ageAndRemovedAndNetwork() {
        assertEquals(PlaybackProblem.AGE, playbackProblem("Sign in to confirm your age. This video may be inappropriate for some users."))
        assertEquals(PlaybackProblem.UNAVAILABLE, playbackProblem("This video is private"))
        assertEquals(PlaybackProblem.NETWORK, playbackProblem("java.net.UnknownHostException: Unable to resolve host"))
    }

    @Test fun aMembersOnlyItemThatFailsReadsAsMembersUnlessTheMessageSaysMore() {
        assertEquals(PlaybackProblem.MEMBERS, playbackProblem("Video unavailable", membersOnly = true))
        assertEquals(PlaybackProblem.MEMBERS, playbackProblem("boom", membersOnly = true))
        assertEquals(PlaybackProblem.BOT_CHECK, playbackProblem("not a bot", membersOnly = true))
    }

    @Test fun detailsDropTheScriptStackAndErrorPrefix() = assertEquals("Sign in to confirm\nyoutube: LOGIN_REQUIRED", errorDetails("Error: Sign in to confirm\nyoutube: LOGIN_REQUIRED\n    at streams (x.js:1:2)\n    at <eval> (call.js:1:17)"))

    @Test fun whatTheAppKnowsIsToldByItsCause() {
        assertEquals(PlaybackProblem.NOBODY, playbackProblem(TorrentNobodyException()))
        assertEquals(PlaybackProblem.SPACE, playbackProblem(TorrentSpaceException(2, 1)))
        assertEquals(PlaybackProblem.DISK, playbackProblem(TorrentDiskException()))
        assertEquals(PlaybackProblem.TORRENTS_OFF, playbackProblem(TorrentsOffException()))
        assertNull(playbackProblem(null))
    }

    @Test fun anythingElseIsOther() = assertEquals(PlaybackProblem.OTHER, playbackProblem("extractor returned no streams"))
}
