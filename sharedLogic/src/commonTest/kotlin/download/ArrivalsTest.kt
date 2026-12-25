package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private const val COUNTED = "<MPD><SegmentTemplate timescale=\"1\" duration=\"4\" media=\"v\"/></MPD>"
private const val LISTED = "<MPD><SegmentTemplate media=\"v\"><SegmentTimeline><S d=\"4\" r=\"5\"/></SegmentTimeline></SegmentTemplate></MPD>"

class ArrivalsTest {
    private fun arrivals() = Arrivals { base, reference -> "$base/$reference" }

    /** What [manifest]'s download lost when these of its six segments are not there. */
    private fun lost(manifest: String, vararg missing: Int): Boolean = arrivals().run {
        read("https://h/m.mpd", manifest)
        startSaving()
        for (n in 1..6) if (n in missing) failed("https://h/v0-$n.m4s?s=k", "answered 404", missing = true) else came("https://h/v0-$n.m4s?s=k", null)
        lost != null
    }

    @Test fun theSegmentsPastTheEndOfACountedTemplateAreNoLoss() {
        assertEquals(listOf(false, false, false, true, true), listOf(lost(COUNTED), lost(COUNTED, 6), lost(COUNTED, 5, 6), lost(COUNTED, 4, 5, 6), lost(COUNTED, 3)))
        assertEquals(true, lost(LISTED, 6))
    }

    @Test fun tracksThatOnlyTheQueryTellsApartEndEachOnItsOwn() {
        val arrivals = arrivals()
        arrivals.read("https://h/m.mpd", COUNTED)
        arrivals.startSaving()
        arrivals.failed("https://h/seg-6.m4s?rep=v", "answered 404", missing = true)
        arrivals.came("https://h/seg-6.m4s?rep=a", null)
        assertNull(arrivals.lost)
        arrivals.came("https://h/seg-7.m4s?rep=v", null)
        assertNotNull(arrivals.lost)
    }

    @Test fun aSegmentThatDidNotArriveIsALossWhateverTheManifest() {
        val arrivals = arrivals()
        arrivals.read("https://h/m.mpd", COUNTED)
        arrivals.startSaving()
        arrivals.failed("https://user:key@h/1.ts?token=secret", "broke off")
        arrivals.failed("https://g/2.ts", "broke off")
        assertEquals("a part of the media did not arrive: h broke off", assertNotNull(arrivals.lost).message)
    }

    @Test fun onlyAVariantIsGivenUpAndOnlyWhenItWasMissingBefore() {
        val arrivals = arrivals()
        arrivals.read("m", "#EXTM3U\n#EXT-X-MEDIA:TYPE=AUDIO,URI=\"audio\"\n#EXT-X-STREAM-INF:BANDWIDTH=9\nhigh\n")
        for (url in listOf("m/high", "m/1.ts")) arrivals.failed(url, "answered 404", missing = true)
        arrivals.startSaving()
        assertEquals(listOf(true, false, false), listOf("m/high", "m/1.ts", "m/audio").map(arrivals::isGivenUp))
        assertNull(arrivals.lost)
        arrivals.failed("m/audio", "answered 404", missing = true)
        assertNotNull(arrivals.lost)
    }
}
