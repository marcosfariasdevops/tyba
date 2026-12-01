package io.gitlab.marcosfariasdev.tyba.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.UriUtil
import androidx.media3.exoplayer.dash.DashSegmentIndex
import androidx.media3.exoplayer.dash.manifest.DashManifest
import androidx.media3.exoplayer.dash.manifest.RangedUri
import androidx.media3.exoplayer.dash.manifest.Representation
import androidx.media3.exoplayer.hls.HlsManifest
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist

/** Bytes of the resource cached under [key], from [position]: [length] of them, or up to its end when [length] is [C.LENGTH_UNSET]. */
internal data class CachedRange(val key: String, val position: Long, val length: Long)

/**
 * What holds the keyframe at or before a time in an HLS or DASH source: the rendition's initialization (fMP4, WebM; null for MPEG-TS)
 * followed by the [media] bytes. A segment decodes from its first keyframe; a rendition that is one file ([seekUs] set) is read whole and
 * the decoder seeks to [seekUs], the time in the file's own timeline.
 */
internal data class SegmentBytes(val init: CachedRange?, val media: CachedRange, val seekUs: Long? = null)

/** What the lookup asks of the playback cache. */
internal interface SegmentCache {
    /** Bytes cached under [key] from [position] on, at most [length]; zero or less when [position] is not cached. */
    fun cachedLength(key: String, position: Long, length: Long): Long

    /** The length of the resource cached under [key], or [C.LENGTH_UNSET] when the cache does not know it. */
    fun contentLength(key: String): Long
}

/**
 * The segment holding [millis] (the player's position) in the latest [manifest] of an HLS or DASH source, from the first video rendition
 * whose initialization the [cache] holds whole and whose segment it holds from its start; [playing] (the id of the format playing) is tried
 * first. An HLS manifest is searched in the media playlists [hlsPlaylists] gives for it. Null for a live manifest, an encrypted segment or a
 * time no rendition has cached.
 */
@OptIn(UnstableApi::class)
internal fun cachedSegmentAt(
    manifest: Any?,
    millis: Long,
    playing: String?,
    cache: SegmentCache,
    hlsPlaylists: (HlsManifest) -> List<HlsMediaPlaylist> = { listOf(it.mediaPlaylist) },
): SegmentBytes? {
    val candidates = when (manifest) {
        is HlsManifest -> hlsPlaylists(manifest).mapNotNull { hlsSegmentAt(it, millis) }
        is DashManifest -> dashSegmentsAt(manifest, millis, playing)
        else -> emptyList()
    }
    return candidates.firstNotNullOfOrNull { cached(it, cache) }
}

/** [segment] with its initialization's length resolved, when the cache holds that whole and the start of the media; null otherwise. */
@OptIn(UnstableApi::class)
private fun cached(segment: SegmentBytes, cache: SegmentCache): SegmentBytes? {
    // why: a rendition that is one file shows whether the time is cached only once the decoder has read its index, so only its start is checked
    if (segment.seekUs != null) return segment.takeIf { cache.cachedLength(it.media.key, it.media.position, 1) > 0 }
    val init = segment.init?.let { range ->
        val length = if (range.length == C.LENGTH_UNSET.toLong()) cache.contentLength(range.key) - range.position else range.length
        if (length <= 0 || cache.cachedLength(range.key, range.position, length) < length) return null
        range.copy(length = length)
    }
    if (cache.cachedLength(segment.media.key, segment.media.position, 1) <= 0) return null
    return segment.copy(init = init)
}

/** The segment of an ended (not live) HLS media [playlist] that holds [millis]; null past its end or for an encrypted segment. */
@OptIn(UnstableApi::class)
internal fun hlsSegmentAt(playlist: HlsMediaPlaylist, millis: Long): SegmentBytes? {
    if (!playlist.hasEndTag) return null
    val us = millis * 1000
    val segment = playlist.segments.lastOrNull { it.relativeStartTimeUs <= us }?.takeIf { us < it.relativeStartTimeUs + it.durationUs } ?: return null
    val init = segment.initializationSegment
    // why: the cache holds what the network sent, so an AES-128 or SAMPLE-AES segment is still encrypted there
    if (listOfNotNull(segment, init).any { it.fullSegmentEncryptionKeyUri != null || it.drmInitData != null }) return null
    fun bytes(s: HlsMediaPlaylist.SegmentBase) = CachedRange(UriUtil.resolve(playlist.baseUri, s.url), s.byteRangeOffset, s.byteRangeLength)
    return SegmentBytes(init?.let(::bytes), bytes(segment))
}

/** The segment holding [millis] in each video representation of a static DASH [manifest], the [playing] one first, then by bitrate. */
@OptIn(UnstableApi::class)
internal fun dashSegmentsAt(manifest: DashManifest, millis: Long, playing: String?): List<SegmentBytes> {
    if (manifest.dynamic || manifest.periodCount == 0) return emptyList()
    val firstStartMs = manifest.getPeriod(0).startMs
    val index = (0 until manifest.periodCount).lastOrNull { manifest.getPeriod(it).startMs - firstStartMs <= millis } ?: return emptyList()
    val period = manifest.getPeriod(index)
    val periodUs = (millis - (period.startMs - firstStartMs)) * 1000
    val periodDurationUs = manifest.getPeriodDurationUs(index)
    if (periodDurationUs != C.TIME_UNSET && periodUs >= periodDurationUs) return emptyList()
    return period.adaptationSets.filter { it.type == C.TRACK_TYPE_VIDEO }
        .flatMap { it.representations }
        .sortedWith(compareBy({ it.format.id != playing }, { it.format.bitrate }))
        .mapNotNull { dashSegmentAt(it, periodUs, periodDurationUs) }
}

@OptIn(UnstableApi::class)
private fun dashSegmentAt(representation: Representation, periodUs: Long, periodDurationUs: Long): SegmentBytes? {
    val base = representation.baseUrls.firstOrNull()?.url ?: return null

    // why: DashUtil.resolveCacheKey, the key playback's chunks are cached under
    fun bytes(uri: RangedUri) = CachedRange(representation.cacheKey ?: uri.resolveUriString(base), uri.start, uri.length)
    if (representation is Representation.SingleSegmentRepresentation) {
        return SegmentBytes(null, bytes(RangedUri(null, 0, C.LENGTH_UNSET.toLong())), periodUs + representation.presentationTimeOffsetUs)
    }
    val segments: DashSegmentIndex = representation.index ?: return null
    val count = segments.getSegmentCount(periodDurationUs)
    if (count == DashSegmentIndex.INDEX_UNBOUNDED.toLong() || count <= 0) return null
    val num = segments.getSegmentNum(periodUs, periodDurationUs)
    if (num < segments.firstSegmentNum || num >= segments.firstSegmentNum + count) return null
    return SegmentBytes(representation.initializationUri?.let(::bytes), bytes(segments.getSegmentUrl(num)))
}
