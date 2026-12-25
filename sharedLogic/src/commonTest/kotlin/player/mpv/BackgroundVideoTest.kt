package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import kotlin.test.Test
import kotlin.test.assertEquals

class BackgroundVideoTest {
    private val mpv = FakeMpv()

    /** Where the picture went, with whether mpv decoded one at that moment. */
    private val moves = mutableListOf<Pair<VideoPlace, String?>>()
    private val port = BackgroundVideo(mpv) { moves += it to mpv.props["vid"] }

    @Test fun thePictureComesBackAsItWas() {
        port.set("vid", "2")
        port.away()
        assertEquals("no", mpv.props["vid"])
        port.back()
        assertEquals("2", mpv.props["vid"])
    }

    @Test fun whatIsChosenWhileAwayWaits() {
        port.away()
        port.set("vid", "auto")
        port.set("pause", "yes")
        assertEquals("no", mpv.props["vid"])
        assertEquals("yes", mpv.props["pause"])
        port.set("vid", "no")
        port.back()
        assertEquals("no", mpv.props["vid"])
    }

    @Test fun comingBackWithoutHavingLeftChangesNothing() {
        mpv.props["vid"] = "7"
        port.back()
        assertEquals("7", mpv.props["vid"])
        port.away()
        port.away()
        port.back()
        assertEquals("auto", mpv.props["vid"])
    }

    // why: a renderer that goes while mpv draws with it makes mpv give the picture up
    @Test fun thePictureIsOffWhileItMoves() {
        port.set("vid", "2")
        port.floating(true)
        assertEquals("2", mpv.props["vid"])
        port.floating(false)
        assertEquals("2", mpv.props["vid"])
        assertEquals(listOf<Pair<VideoPlace, String?>>(VideoPlace.FLOATING to "no", VideoPlace.APP to "no"), moves)
    }

    @Test fun theWindowKeepsThePictureWhileTheAppIsAway() {
        port.floating(true)
        port.away()
        assertEquals("auto", mpv.props["vid"])
        port.set("vid", "3")
        assertEquals("3", mpv.props["vid"])
        port.back()
        assertEquals(listOf(VideoPlace.FLOATING), moves.map { it.first })
        port.floating(false)
        assertEquals("3", mpv.props["vid"])
        assertEquals(VideoPlace.APP, moves.last().first)
    }

    // why: iOS may open the window by itself just after the app left
    @Test fun aWindowThatOpensLateGetsThePictureAndLeavesNoneWhenItCloses() {
        port.away()
        port.floating(true)
        assertEquals("auto", mpv.props["vid"])
        port.floating(false)
        assertEquals("no", mpv.props["vid"])
        assertEquals(listOf(VideoPlace.NOWHERE, VideoPlace.FLOATING, VideoPlace.NOWHERE), moves.map { it.first })
    }

    @Test fun theWindowsPictureKeepsTheShapeOfTheVideoAndStaysSmall() {
        assertEquals(960 to 540, floatingSize(3840, 2160))
        assertEquals(540 to 960, floatingSize(1080, 1920))
        assertEquals(320 to 240, floatingSize(320, 240))
        assertEquals(960 to 1, floatingSize(9600, 2))
        assertEquals(960 to 540, floatingSize(null, null))
    }
}
