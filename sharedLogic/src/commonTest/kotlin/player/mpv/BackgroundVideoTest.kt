package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import kotlin.test.Test
import kotlin.test.assertEquals

class BackgroundVideoTest {
    private val mpv = FakeMpv()
    private val port = BackgroundVideo(mpv)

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
}
