package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DashSegmentsTest {
    /** The segments of the one representation of a manifest of [length], with [segments] in its set and [own] in itself. */
    private fun segments(segments: String, own: String = "", length: String = "PT1M0.5S", type: String = "static") = dashSegments("<?xml version=\"1.0\"?>\n<MPD type=\"$type\" mediaPresentationDuration=\"$length\"><Period><AdaptationSet>$segments<Representation id=\"v+1\" bandwidth=\"900\">$own</Representation></AdaptationSet></Period></MPD>").single()

    @Test fun theSizeIsWhatTheManifestSays() {
        fun size(attributes: String, timeline: String = "") = segments("<SegmentTemplate media=\"\$Number\$\" $attributes>$timeline</SegmentTemplate>").let { it.size to it.counted }
        fun listed(vararg entries: String) = "<SegmentTimeline>${entries.joinToString("") { "<S $it/>" }}</SegmentTimeline>"
        assertEquals(16 to true, size("duration=\"4\""))
        assertEquals(16 to true, size("duration=\"3840\" timescale=\"1000\""))
        assertEquals(null to false, size(""))
        assertEquals(null to true, size("duration=\"4\" timescale=\"0\""))
        assertEquals(5 to false, size("", listed("t=\"0\" d=\"4\" r=\"3\"", "d=\"2\"")))
        assertEquals(16 to true, size("", listed("d=\"2\"", "d=\"4\" r=\"-1\"")))
        assertEquals(16 to true, size("presentationTimeOffset=\"100\"", listed("t=\"100\" d=\"4\" r=\"-1\"")))
        assertEquals(null to true, size("", listed("d=\"4\" r=\"-1\"", "d=\"2\"")))
        assertEquals(null to false, size("", listed("d=\"0\"")))
        assertEquals(null, segments("<SegmentTemplate media=\"\$Number\$\" duration=\"4\"/>", type = "dynamic").size)
        assertEquals(null, segments("<SegmentTemplate media=\"\$Number\$\" duration=\"4\"/>", length = "a minute").size)
    }

    @Test fun aRepresentationAddsToTheTemplateOfItsSet() {
        val both = segments("<SegmentTemplate media=\"\$Time\$.m4s\" timescale=\"10\" duration=\"40\"/>", own = "<SegmentTemplate timescale=\"1\"><SegmentTimeline><S d=\"4\" r=\"1\"/></SegmentTimeline></SegmentTemplate>")
        assertEquals(2 to false, both.size to both.counted)
        assertEquals("https://h/a/#.m4s", both.track("https://h/a/4000.m4s"))
    }

    @Test fun aTrackIsItsAddressWithoutTheNumber() {
        fun track(media: String, url: String) = segments("<SegmentTemplate media=\"$media\"/>").track(url)
        assertEquals(track("\$Number%05d\$-\$RepresentationID\$.m4s", "https://h/a/00001-v+1.m4s"), track("\$Number%05d\$-\$RepresentationID\$.m4s", "https://h/a/00002-v+1.m4s"))
        for (url in listOf("https://h/a/00001-v+2.m4s", "https://h/a/x00001-v+1.m4s", "https://h/a/init-v+1.m4s")) assertNull(track("\$Number%05d\$-\$RepresentationID\$.m4s", url), url)
        assertEquals("https://h/a#.m4s?b=900&c=$", track("https://g/a\$Number\$.m4s?b=\$Bandwidth\$&amp;c=\$\$", "https://h/a12.m4s?b=900&c=$"))
        assertEquals("https://h/a#.m4s", track("../a\$Number\$.m4s", "https://h/a12.m4s"))
    }

    @Test fun whatIsNoTemplateHasNoSegments() {
        assertEquals(emptyList(), dashSegments("<rss/>"))
        assertEquals(emptyList(), dashSegments("<MPD><Period><AdaptationSet><Representation id=\"1\"><BaseURL>v.mp4</BaseURL></Representation></AdaptationSet></Period></MPD>"))
    }

    // why: FFmpeg reads only the first segment of such a timeline when its period has no duration of its own
    @Test fun anOpenRepeatGetsItsNumber() {
        fun manifest(repeat: String, more: String = "") = """<?xml version="1.0"?><MPD mediaPresentationDuration="PT1M1S"><Period start="PT1S">
            <AdaptationSet><SegmentTemplate media="v${'$'}Number${'$'}" timescale="10"/><Representation id="1"><SegmentTemplate><SegmentTimeline><S d="20"/>
            <S d="40" r=$repeat /></SegmentTimeline></SegmentTemplate></Representation></AdaptationSet>
            <AdaptationSet><SegmentTemplate media="a${'$'}Time${'$'}" timescale="1"><SegmentTimeline><S t="0" r='$more' d="7"/></SegmentTimeline></SegmentTemplate><Representation id="2"/><Representation id="3"/></AdaptationSet></Period></MPD>"""
        assertEquals(manifest("\"14\"", "8"), withCountedRepeats(manifest("\"-1\"", "-1")))
        assertEquals(manifest("'3'", "8"), withCountedRepeats(manifest("'3'", "-1")))
        for (left in listOf(manifest("\"3\"", "2"), manifest("\"-1\"", "-1").replace("PT1M1S", ""), manifest("\"-1\"", "-1").replace("</MPD>", "<!-- <S r=\"-1\"/> --></MPD>"), "#EXTM3U\n")) assertEquals(left, withCountedRepeats(left))
    }

    // why: the length of the whole says nothing of one period among several
    @Test fun eachPeriodHasItsOwnLength() {
        val period = { length: String -> "<Period $length><AdaptationSet><SegmentTemplate media=\"\$Number\$\" duration=\"4\"/><Representation id=\"1\"/></AdaptationSet></Period>" }
        assertEquals(listOf(null, 2), dashSegments("<MPD mediaPresentationDuration=\"PT1M\">${period("")}${period("duration=\"PT8S\"")}</MPD>").map { it.size })
    }
}
