package io.gitlab.marcosfariasdev.tyba.sharedlogic.stream

import io.gitlab.marcosfariasdev.tyba.extensionapi.BookContent
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentSort
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaybackHint
import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookUnsupported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.OpenedBook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchivePlan
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.LocalMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.DeArrowConfig
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.SegmentProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.VoteProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.Votes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentSurfaces
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentThreads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ResolvedMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SegmentAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.TimedCommentsTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow

/** What to tell a source that is asked for streams, once [Detail] is known where it is asked first. */
public typealias PlaybackAsk = suspend (Detail?) -> PlaybackHint

/**
 * Streams and what plays beside them (docs/player.md): what an item plays (a finished download, an RSS enclosure or the extension's streams),
 * the comments, live chat and time-synced comments an item offers, skip segments from extensions, SponsorBlock and AniSkip,
 * the DeArrow and Return YouTube Dislike lookups with their servers, the finished downloads read back from disk and the archive rules.
 */
public interface StreamRepository {
    /**
     * The finished download when there is one (not [forDownload]; a downloaded audiobook plays its chapter's file), else the RSS enclosure (with its [podcastExtras]
     * only [forDownload]), else the file of a torrent, which the caller closes ([ResolvedMedia.arriving]), else the extension:
     * detail ([reuse] when given) and the streams of part [part] (else the resumed part, else the first) for a parts item.
     * [forDownload]: skips local media and parts and asks for the item's own streams, as the downloader always did.
     * [later]: where a detail that is slower than the streams goes on, when the item can play without it (docs/player.md, "Pipeline"); the answer then has
     * no detail and carries [ResolvedMedia.later]. Null: the answer waits for the detail.
     * [playback]: what the source is told before its streams are asked for; null for a download.
     */
    public suspend fun resolveMedia(item: PlayItem, part: Int? = null, reuse: Detail? = null, forDownload: Boolean = false, later: CoroutineScope? = null, playback: PlaybackAsk? = null): ResolvedMedia

    /** [item] with the address this device has for it, when it came without one: other people never send the link of a torrent (docs/torrents.md). */
    public suspend fun located(item: PlayItem): PlayItem

    /**
     * The chapters and timed transcript of podcast item [itemId] of [source], asked for together through the shared client (so the proxy and DoH
     * apply): what has come so far each time one does, and nothing when neither does. A body over 2 MB counts as not fetched. The best transcript
     * that fetches and is timed wins.
     */
    public fun podcastExtras(source: String, itemId: String): Flow<PodcastExtras>

    /** The lines of [captions], a track of streams played with [headers], to read as a transcript; empty when they cannot be read. */
    public suspend fun captionLines(captions: Subtitle, headers: Map<String, String>): List<TranscriptCue>

    /** True when [source] is installed and its bundle implements `comments` (API 1.18.0). */
    public suspend fun hasComments(source: String, sourceId: String?): Boolean

    /** The orders [source] offers for comments (API 1.21.0), the default first; empty when it offers none or is not installed. */
    public suspend fun commentSorts(source: String, sourceId: String?): List<CommentSort>

    /** The comments of [itemId] below the video in order [sort] (null: the source's default), paged by the source; replies load per thread. */
    public fun commentThreads(scope: CoroutineScope, source: String, sourceId: String?, itemId: String, sort: CommentSort? = null): CommentThreads

    /** The surfaces of an item of [source] (under [sourceId]); [live] items get chat, on-demand ones the rest. Re-emits when a switch flips. */
    public fun commentSurfaces(source: String, sourceId: String?, live: Boolean): Flow<CommentSurfaces>

    /** True when [source] is installed and [sourceId] (API 1.14.0) declares [Capability.TIMED_COMMENTS]. */
    public suspend fun hasTimedComments(source: String, sourceId: String?): Boolean

    /** A track for [playId] (item id, or part id in parts mode) that opens the runtime once per window. */
    public fun timedComments(source: String, playId: String, sourceId: String?): TimedCommentsTrack

    public fun segmentActions(): Flow<Map<SegmentCategory, SegmentAction>>

    /** The colours the user picked, as ARGB; a category without one uses the UI's default. */
    public fun segmentColors(): Flow<Map<SegmentCategory, Long>>

    /** Segments for [item] from every [SegmentProvider] (each when on) and every installed extension that declares SEGMENTS and lists item.source in segmentSources.
     *  A failing provider contributes nothing. Result sorted by start, exact duplicates removed. */
    public suspend fun fetchSegments(item: PlayItem): List<Segment>

    /** Saves [raw] when it is a valid server URL (blank resets to the default); returns false and saves nothing otherwise. */
    public suspend fun setIntegrationServer(s: IntegrationServer, raw: String): Boolean

    public fun deArrowConfig(): Flow<DeArrowConfig?>

    /** The votes of [item] from the [VoteProvider]; null when it gives none. */
    public suspend fun dislikeVotes(item: PlayItem): Votes?

    /** The finished download of an item, when its file is still on disk; sidecar subtitles whose file is gone are dropped. An audiobook's folder is not one file ([resolveMedia] plays its chapters). */
    public suspend fun localMedia(source: String, itemId: String): LocalMedia?

    /** Downloaded chapter pages in reading order as file URIs, stored sizes, no headers; null unless DONE and every file exists. */
    public suspend fun localPages(source: String, itemId: String): Pages?

    /** A finished book download opened from disk, or null unless the row is DONE, of type BOOK and its file or folder is there. */
    public suspend fun localBook(source: String, itemId: String): OpenedBook?

    /** The entry's book content from its source; [BookUnsupported] when the source has no `book`. */
    public suspend fun bookContent(source: String, itemId: String): BookContent

    /** What the archive rules make of an archive request for [item]; null = do not archive. */
    public suspend fun archivePlan(item: PlayItem, height: Int?, audioOnly: Boolean): ArchivePlan?
}
