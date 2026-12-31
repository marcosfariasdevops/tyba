package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private const val COUNTED = "<MPD><SegmentTemplate timescale=\"1\" duration=\"4\" media=\"v\"/></MPD>"
private const val LISTED = "<MPD><SegmentTemplate media=\"v\"><SegmentTimeline><S d=\"4\" r=\"5\"/></SegmentTimeline></SegmentTemplate></MPD>"

private const val MASTER = "#EXTM3U\n#EXT-X-MEDIA:TYPE=AUDIO,URI=\"audio\"\n#EXT-X-STREAM-INF:BANDWIDTH=9\nhigh\n#EXT-X-STREAM-INF:BANDWIDTH=1\nlow\n"

/** A DASH manifest of 24 seconds with a representation for each of [ids], whose segments are [segments]. */
private fun mpd(segments: String, vararg ids: String) = "<?xml version=\"1.0\"?><MPD type=\"static\" mediaPresentationDuration=\"PT24S\"><Period><AdaptationSet>$segments" +
    ids.joinToString("") { "<Representation id=\"$it\" bandwidth=\"9\"/>" } + "</AdaptationSet></Period></MPD>"

private const val NAMED = "media=\"\$Number\$-r\$RepresentationID\$.m4s\""

class ArrivalsTest {
    private fun arrivals() = Arrivals { base, reference -> "$base/$reference" }

    /** What [manifest]'s download lost when these of its six segments are not there. */
    private fun lost(manifest: String, vararg missing: Int): Boolean = arrivals().run {
        read("https://h/m.mpd", manifest)
        startSaving()
        for (n in 1..6) if (n in missing) refused("https://h/v0-$n.m4s?s=k", 404) else came("https://h/v0-$n.m4s?s=k", null)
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
        arrivals.refused("https://h/seg-6.m4s?rep=v", 404)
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
        for (url in listOf("m/high", "m/1.ts")) arrivals.refused(url, 404)
        arrivals.startSaving()
        assertEquals(listOf(true, false, false), listOf("m/high", "m/1.ts", "m/audio").map(arrivals::isGivenUp))
        assertNull(arrivals.lost)
        arrivals.refused("m/audio", 404)
        assertNotNull(arrivals.lost)
    }

    /** A download of [manifest], from the start of the saving. */
    private fun saving(manifest: String, apart: Boolean = false) = arrivals().apply {
        startSaving(apart)
        read("https://h/m.mpd", manifest)
    }

    private fun Arrivals.track(id: String, segments: IntRange, last: Int, status: Int = 404) = segments.forEach { n -> "https://h/$n-r$id.m4s".let { if (n <= last) came(it, null) else refused(it, status) } }

    // why: FFmpeg counts from the length of the period as if the numbers began at 1
    @Test fun aTimelineThatRepeatsToTheEndIsCountedToo() {
        val repeated = "<MPD><SegmentTemplate media=\"v\"><SegmentTimeline><S t=\"0\" d=\"4\" r=\"-1\"/></SegmentTimeline></SegmentTemplate></MPD>"
        assertEquals(listOf(false, true), listOf(lost(repeated, 6), lost(repeated, 3)))
    }

    @Test fun aTrackIsKnownByItsTemplateWhereverItsNumberIs() {
        val manifest = mpd("<SegmentTemplate duration=\"4\" $NAMED/>", "0", "1", "2")
        val whole = saving(manifest)
        for (n in 1..7) for (id in listOf("0", "1", "2")) whole.track(id, n..n, last = 6)
        assertNull(whole.finish())
        val holed = saving(manifest)
        holed.streamsChosen()
        holed.track("0", 1..3, last = 2)
        assertNull(holed.lost)
        holed.track("0", 4..4, last = 4)
        assertEquals("a part of the media did not arrive: h left out a segment", assertNotNull(holed.lost).message)
    }

    // why: FFmpeg takes whole seconds for the length of a segment, so of 3.84 s ones it asks for more than a quarter too many
    @Test fun whatIsPastTheEndOfTheManifestIsNotMissed() {
        val manifest = mpd("<SegmentTemplate timescale=\"100\" startNumber=\"0\" $NAMED><SegmentTimeline><S d=\"384\" r=\"-1\"/></SegmentTimeline></SegmentTemplate>", "0")
        for ((last, isLost) in listOf(6 to false, 4 to false, 3 to true)) {
            val arrivals = saving(manifest)
            arrivals.streamsChosen()
            arrivals.track("0", 0..12, last, status = 500)
            assertEquals(isLost, arrivals.finish() != null, "$last")
        }
        val unreachable = saving(manifest)
        unreachable.track("0", 0..6, last = 6)
        unreachable.failed("https://h/7-r0.m4s", "could not be reached")
        assertNull(unreachable.finish())
    }

    @Test fun aTrackMayEndBeforeAnotherThatGoesOnToTheEnd() {
        val manifest = mpd("<SegmentTemplate duration=\"4\" $NAMED/>", "v", "a")
        fun lost(audio: Int, video: Int, apart: Boolean = true, status: Int = 404, chosen: Boolean = true): Boolean = saving(manifest, apart).run {
            for (id in listOf("a", "v")) track(id, 1..1, last = 1)
            if (chosen) streamsChosen()
            track("a", 2..7, audio, status)
            track("v", 2..7, video)
            finish() != null
        }
        assertEquals(false, lost(audio = 2, video = 6))
        assertEquals(false, lost(audio = 6, video = 2))
        // why: a short download may be over before anyone hears that FFmpeg chose
        assertEquals(false, lost(audio = 2, video = 6, chosen = false))
        assertEquals(true, lost(audio = 2, video = 3, chosen = false))
        // why: the server lacks the rest of the media, or FFmpeg cut the video off where the audio ended, or the address ran out
        assertEquals(listOf(true, true, true), listOf(lost(audio = 2, video = 3), lost(audio = 2, video = 6, apart = false), lost(audio = 2, video = 6, status = 403)))
    }

    // why: a track of one segment, such as subtitles, is read whole as FFmpeg opens it, and says nothing of the rest of the media
    @Test fun aTrackThatWasReadWholeAtOnceDoesNotTellHowLongTheMediaIs() {
        val manifest = "<MPD mediaPresentationDuration=\"PT24S\"><Period><AdaptationSet><SegmentTemplate duration=\"4\" $NAMED/><Representation id=\"v\"/><Representation id=\"b\"/></AdaptationSet>" +
            "<AdaptationSet><SegmentTemplate duration=\"24\" $NAMED/><Representation id=\"t\"/></AdaptationSet></Period></MPD>"
        fun lost(between: Arrivals.() -> Unit) = saving(manifest, apart = true).run {
            track("t", 1..2, last = 1)
            track("b", 1..1, last = 1)
            between()
            track("v", 1..7, last = 2)
            track("t", 1..1, last = 1)
            finish() != null
        }
        assertEquals(listOf(true, true), listOf(lost {}, lost { track("b", 2..7, last = 6) }))
    }

    @Test fun tracksThatDifferOnlyInTheirFolderKeepTheirOwnLength() {
        fun set(folder: String, length: Int) = "<AdaptationSet><BaseURL>$folder/</BaseURL><SegmentTemplate duration=\"$length\" media=\"\$Number\$.m4s\"/><Representation id=\"$folder\"/></AdaptationSet>"
        for (sets in listOf(set("a", 2) + set("v", 8), set("v", 8) + set("a", 2))) {
            val arrivals = saving("<MPD mediaPresentationDuration=\"PT24S\"><Period>$sets</Period></MPD>")
            arrivals.streamsChosen()
            for (n in 1..12) if (n in 7..8) arrivals.refused("https://h/a/$n.m4s", 404) else arrivals.came("https://h/a/$n.m4s", null)
            assertEquals("a part of the media did not arrive: h left out a segment", assertNotNull(arrivals.finish(), sets).message)
        }
    }

    @Test fun aDashTrackThatIsNotSavedMayLackItsFirstSegment() {
        for ((segments, unsaved) in listOf("<SegmentTemplate duration=\"4\" $NAMED/>" to true, "<SegmentTemplate $NAMED><SegmentTimeline><S d=\"4\" r=\"5\"/></SegmentTimeline></SegmentTemplate>" to true, "<SegmentTemplate $NAMED/>" to false)) {
            val arrivals = saving(mpd(segments, "v", "a"))
            arrivals.failed("https://h/1-ra.m4s", "answered 503")
            arrivals.track("a", 2..2, last = 2)
            arrivals.streamsChosen()
            arrivals.track("v", 1..6, last = 6)
            assertEquals(unsaved, arrivals.finish() == null, segments)
            arrivals.track("a", 3..3, last = 3)
            assertNotNull(arrivals.lost, segments)
        }
    }

    /** A download of [MASTER], whose playlists have [size] segments each, once FFmpeg has read them all. */
    private fun variants(size: Int = 9) = arrivals().apply {
        read("m", MASTER)
        startSaving()
        read("m", MASTER)
        for (name in listOf("high", "low", "audio")) read("m/$name", "#EXTM3U\n#EXT-X-MAP:URI=\"map\"\n" + (1..size).joinToString("") { "#EXTINF:4,\n$it.ts\n" } + "#EXT-X-ENDLIST\n")
    }

    @Test fun aVariantThatIsNotSavedMayLackItsFirstSegment() {
        val arrivals = variants()
        arrivals.refused("m/high/1.ts", 503)
        arrivals.failed("m/low/1.ts", "broke off")
        for (url in listOf("m/high/2.ts", "m/low/2.ts", "m/audio/1.ts")) arrivals.came(url, null)
        arrivals.streamsChosen()
        for (n in 2..9) arrivals.came("m/audio/$n.ts", null)
        assertNull(arrivals.finish())
        arrivals.came("m/low/3.ts", null)
        assertEquals("a part of the media did not arrive: m broke off", assertNotNull(arrivals.lost).message)
    }

    @Test fun aPlaylistThatWasReadToItsEndLacksWhatDidNotCome() {
        val arrivals = variants(size = 2)
        arrivals.refused("m/high/1.ts", 404)
        assertNull(arrivals.lost)
        arrivals.came("m/high/2.ts", null)
        assertNotNull(arrivals.lost)
    }

    @Test fun aLossOfWhatIsSavedCountsAtOnce() {
        for (url in listOf("m/high/5.ts", "m/high/map")) {
            val arrivals = variants()
            arrivals.streamsChosen()
            arrivals.refused(url, 404)
            assertNotNull(arrivals.lost, url)
        }
    }

    @Test fun aSegmentBelongsToItsPlaylistAlsoWhereItWasMoved() {
        val arrivals = variants()
        arrivals.came("m/high/1.ts", "https://cdn/x")
        arrivals.came("https://cdn/x", "https://cdn/y")
        arrivals.refused("https://cdn/y", 404)
        assertNull(arrivals.lost)
        arrivals.streamsChosen()
        arrivals.came("m/high/2.ts", null)
        assertEquals("a part of the media did not arrive: cdn answered 404", assertNotNull(arrivals.lost).message)
    }

    @Test fun aSegmentOfTwoPlaylistsOrOfOneThatGoesOnIsALossAtOnce() {
        val arrivals = Arrivals { _, reference -> reference }.apply {
            read("m", MASTER)
            startSaving()
            for (name in listOf("high", "low")) read(name, "#EXTM3U\n#EXTINF:4,\nsame.ts\n#EXTINF:4,\n$name.ts\n#EXT-X-ENDLIST\n")
            read("audio", "#EXTM3U\n#EXTINF:4,\nlive.ts\n#EXTINF:4,\nlive2.ts\n")
        }
        arrivals.refused("high.ts", 404)
        assertNull(arrivals.lost)
        arrivals.refused("same.ts", 404)
        assertNotNull(arrivals.lost)
        assertNotNull(
            Arrivals { _, reference -> reference }.run {
                read("m", MASTER)
                startSaving()
                read("audio", "#EXTM3U\n#EXTINF:4,\nlive.ts\n#EXTINF:4,\nlive2.ts\n")
                refused("live.ts", 404)
                lost
            },
        )
    }
}
