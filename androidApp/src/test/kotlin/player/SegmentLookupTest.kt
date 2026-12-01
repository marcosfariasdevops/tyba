package io.gitlab.marcosfariasdev.tyba.player

import androidx.media3.common.C
import androidx.media3.common.DrmInitData
import androidx.media3.common.Format
import androidx.media3.exoplayer.dash.manifest.AdaptationSet
import androidx.media3.exoplayer.dash.manifest.BaseUrl
import androidx.media3.exoplayer.dash.manifest.DashManifest
import androidx.media3.exoplayer.dash.manifest.Period
import androidx.media3.exoplayer.dash.manifest.RangedUri
import androidx.media3.exoplayer.dash.manifest.Representation
import androidx.media3.exoplayer.dash.manifest.SegmentBase
import androidx.media3.exoplayer.dash.manifest.UrlTemplate
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val UNSET = C.LENGTH_UNSET.toLong()

/** A playback cache that holds [cached] (key to its cached byte ranges) and knows the lengths in [lengths]. */
private class HeldCache(private val cached: Map<String, List<LongRange>>, private val lengths: Map<String, Long> = emptyMap()) : SegmentCache {
    override fun cachedLength(key: String, position: Long, length: Long): Long {
        val span = cached[key].orEmpty().firstOrNull { position in it } ?: return -length
        return minOf(length, span.last - position + 1)
    }

    override fun contentLength(key: String): Long = lengths[key] ?: UNSET
}

private fun hlsSegment(
    url: String,
    startUs: Long,
    init: HlsMediaPlaylist.Segment? = null,
    offset: Long = 0,
    length: Long = UNSET,
    keyUri: String? = null,
) = HlsMediaPlaylist.Segment(url, init, "", 4_000_000, 0, startUs, null, keyUri, null, offset, length, false, emptyList())

private fun hlsPlaylist(segments: List<HlsMediaPlaylist.Segment>, ended: Boolean = true) = HlsMediaPlaylist(
    HlsMediaPlaylist.PLAYLIST_TYPE_VOD, "https://cdn.test/v/720p/index.m3u8", emptyList(), C.TIME_UNSET, false, 0, false, 0, 0, 7,
    4_000_000, C.TIME_UNSET, true, ended, false, null as DrmInitData?, segments, emptyList(),
    HlsMediaPlaylist.ServerControl(C.TIME_UNSET, false, C.TIME_UNSET, C.TIME_UNSET, false), emptyMap(), emptyList(), null,
)

/** Four 4 s segments of a video rendition [id] at [bitrate], numbered from 1, with an init segment. */
private fun templated(id: String, bitrate: Int) = Representation.newInstance(
    0,
    Format.Builder().setId(id).setAverageBitrate(bitrate).setSampleMimeType("video/avc").build(),
    listOf(BaseUrl("https://cdn.test/d/")),
    SegmentBase.SegmentTemplate(
        RangedUri(null, 0, UNSET), 1000, 0, 1, C.INDEX_UNSET.toLong(), 4000, null, 0,
        UrlTemplate.compile("\$RepresentationID\$/init.mp4"), UrlTemplate.compile("\$RepresentationID\$/\$Number\$.m4s"), C.TIME_UNSET, C.TIME_UNSET,
    ),
)

/** Three 4 s segments as byte ranges of one file per rendition, each with its own init range: an explicit SegmentList. */
private fun listed(id: String) = Representation.newInstance(
    0,
    Format.Builder().setId(id).setAverageBitrate(1_000_000).setSampleMimeType("video/avc").build(),
    listOf(BaseUrl("https://cdn.test/d/$id.mp4")),
    SegmentBase.SegmentList(
        RangedUri(null, 0, 800), 1000, 0, 1, 4000, null, 0,
        listOf(RangedUri(null, 800, 1000), RangedUri(null, 1800, 1000), RangedUri(null, 2800, 1000)), C.TIME_UNSET, C.TIME_UNSET,
    ),
)

private fun video(vararg representations: Representation) = AdaptationSet(0, C.TRACK_TYPE_VIDEO, representations.toList(), emptyList(), emptyList(), emptyList())

private fun dash(vararg periods: Period, durationMs: Long = 16_000, dynamic: Boolean = false) = DashManifest(0, durationMs, 0, dynamic, 0, 0, 0, 0, null, null, null, periods.toList(), emptyList())

class SegmentLookupTest {
    private val hls = hlsPlaylist((0 until 4).map { hlsSegment("seg$it.ts", it * 4_000_000L) })

    @Test fun anHlsTimeFindsTheTransportStreamSegmentHoldingIt() {
        assertEquals(SegmentBytes(null, CachedRange("https://cdn.test/v/720p/seg2.ts", 0, UNSET)), hlsSegmentAt(hls, 9_500))
        assertEquals(CachedRange("https://cdn.test/v/720p/seg0.ts", 0, UNSET), hlsSegmentAt(hls, 0)?.media)
        assertEquals(CachedRange("https://cdn.test/v/720p/seg3.ts", 0, UNSET), hlsSegmentAt(hls, 15_999)?.media)
    }

    @Test fun anHlsTimePastTheLastSegmentHasNone() {
        assertNull(hlsSegmentAt(hls, 16_000))
    }

    @Test fun anFmp4HlsSegmentComesWithItsInitAndByteRange() {
        val init = HlsMediaPlaylist.Segment("main.mp4", 0, 720, null, null)
        val playlist = hlsPlaylist(listOf(hlsSegment("main.mp4", 0, init, 720, 50_000), hlsSegment("main.mp4", 4_000_000, init, 50_720, 48_000)))
        assertEquals(
            SegmentBytes(CachedRange("https://cdn.test/v/720p/main.mp4", 0, 720), CachedRange("https://cdn.test/v/720p/main.mp4", 50_720, 48_000)),
            hlsSegmentAt(playlist, 5_000),
        )
    }

    @Test fun anEncryptedOrLiveHlsSegmentHasNone() {
        assertNull(hlsSegmentAt(hlsPlaylist(listOf(hlsSegment("seg0.ts", 0, keyUri = "key.bin"))), 1_000))
        assertNull(hlsSegmentAt(hlsPlaylist(hls.segments, ended = false), 1_000))
    }

    @Test fun aDashTimeFindsTheTemplatedSegmentOfEachRenditionThePlayingOneFirst() {
        val manifest = dash(Period("p", 0, listOf(video(templated("low", 500_000), templated("high", 3_000_000), templated("mid", 1_000_000)))))
        assertEquals(
            listOf("high/3.m4s", "low/3.m4s", "mid/3.m4s").map { SegmentBytes(CachedRange("https://cdn.test/d/${it.substringBefore('/')}/init.mp4", 0, UNSET), CachedRange("https://cdn.test/d/$it", 0, UNSET)) },
            dashSegmentsAt(manifest, 9_000, playing = "high"),
        )
    }

    @Test fun aLaterDashPeriodCountsFromItsOwnStart() {
        val manifest = dash(Period("a", 0, listOf(video(listed("a")))), Period("b", 12_000, listOf(video(listed("b")))), durationMs = 24_000)
        assertEquals(CachedRange("https://cdn.test/d/b.mp4", 1_800, 1_000), dashSegmentsAt(manifest, 17_000, null).single().media)
        assertEquals(SegmentBytes(CachedRange("https://cdn.test/d/a.mp4", 0, 800), CachedRange("https://cdn.test/d/a.mp4", 2_800, 1_000)), dashSegmentsAt(manifest, 11_999, null).single())
    }

    @Test fun aDashRenditionThatIsOneFileIsReadWholeAndSoughtInItsOwnTimeline() {
        val single = Representation.newInstance(
            0,
            Format.Builder().setId("one").setSampleMimeType("video/avc").build(),
            listOf(BaseUrl("https://cdn.test/d/one.mp4")),
            SegmentBase.SingleSegmentBase(RangedUri(null, 0, 700), 1000, 2_000, 700, 300),
        )
        val manifest = dash(Period("p", 0, listOf(video(single))))
        val whole = SegmentBytes(null, CachedRange("https://cdn.test/d/one.mp4", 0, UNSET), seekUs = 7_000_000 + 2_000_000)
        assertEquals(listOf(whole), dashSegmentsAt(manifest, 7_000, null))
        assertEquals(whole, cachedSegmentAt(manifest, 7_000, null, HeldCache(mapOf("https://cdn.test/d/one.mp4" to listOf(0L..999L)))))
        assertNull(cachedSegmentAt(manifest, 7_000, null, HeldCache(emptyMap())))
    }

    @Test fun aLiveDashManifestOrATimePastTheEndHasNone() {
        assertEquals(emptyList(), dashSegmentsAt(dash(Period("p", 0, listOf(video(listed("a"))))), 16_000, null))
        assertEquals(emptyList(), dashSegmentsAt(dash(Period("p", 0, listOf(video(listed("a")))), dynamic = true), 1_000, null))
    }

    @Test fun theLookupTakesTheFirstRenditionTheCacheHoldsAndNoneWhenUncached() {
        val manifest = dash(Period("p", 0, listOf(video(templated("low", 500_000), templated("high", 3_000_000)))))
        val init = "https://cdn.test/d/low/init.mp4"
        val cache = HeldCache(mapOf(init to listOf(0L..899L), "https://cdn.test/d/low/2.m4s" to listOf(0L..99L)), mapOf(init to 900L))
        assertEquals(
            SegmentBytes(CachedRange(init, 0, 900), CachedRange("https://cdn.test/d/low/2.m4s", 0, UNSET)),
            cachedSegmentAt(manifest, 5_000, playing = "high", cache),
        )
        assertNull(cachedSegmentAt(manifest, 9_000, playing = "high", cache))
    }

    @Test fun aSegmentWhoseInitIsCachedOnlyInPartOrOfUnknownLengthIsNotTaken() {
        val manifest = dash(Period("p", 0, listOf(video(templated("low", 500_000)))))
        val init = "https://cdn.test/d/low/init.mp4"
        val media = "https://cdn.test/d/low/1.m4s" to listOf(0L..99L)
        assertNull(cachedSegmentAt(manifest, 0, null, HeldCache(mapOf(init to listOf(0L..499L), media), mapOf(init to 900L))))
        assertNull(cachedSegmentAt(manifest, 0, null, HeldCache(mapOf(init to listOf(0L..899L), media))))
    }

    @Test fun aManifestOfAnotherKindHasNoSegment() {
        assertNull(cachedSegmentAt("not a manifest", 0, null, HeldCache(emptyMap())))
    }
}
