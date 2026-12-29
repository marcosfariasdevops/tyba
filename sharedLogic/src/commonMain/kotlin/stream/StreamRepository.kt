package io.gitlab.marcosfariasdev.tyba.sharedlogic.stream

import io.gitlab.marcosfariasdev.tyba.extensionapi.BookContent
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentSort
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.extensionapi.Part
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaybackHint
import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Block
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookUnsupported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.OpenedBook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.formatOfCopy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.htmlBlocks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.openBookFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.webTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentSet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AutoloadList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TRANSCRIPTS_DIR
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.autoloadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha1Of
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExtensionDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.row
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tyba
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.CommentsBelowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchivePlan
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveRulesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.LocalAudiobook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.LocalMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.decodeDetail
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.decodeSubtitles
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.exists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.fileUri
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.isAudiobookDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.isBookDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.isChapterDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.isFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.openBookFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.plainChild
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.plan
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.readAudiobookIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.readChapterIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.capabilitiesOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.commentsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isBuiltInSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifestOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.DeArrowConfig
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.SegmentProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.VoteProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.Votes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.normalizeServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.archivable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.paged
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.resumes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.getCapped
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentSurfaces
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentThreads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MusicAudioOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ResolvedMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SegmentAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Surface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SurfaceOff
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.TimedCommentsTrack
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.fromSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.podcastStreams
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.segmentActionPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.segmentColorPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.seriesChoicesOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.subtitleCues
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentPlayback
import io.ktor.client.HttpClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.runningReduce
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.Path
import okio.Path.Companion.toPath
import kotlin.time.TimeSource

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

private const val EXTRAS_TIMEOUT_MILLIS = 8_000L

private const val EXTRAS_MAX_BYTES = 2L * 1024 * 1024

// why: the source is asked while the book opens, so a slow server delays the first chapter by at most this, then the local place stands
private const val PULL_TIMEOUT_MILLIS = 5_000L

// why: a detail that comes with the streams, or right after them, is there before the first frame, so the player neither fills in late nor learns of parts late
private const val DETAIL_GRACE_MILLIS = 250L

// why: opening an engine needs no server, so it tells how fast the device is now; a detail that only waits for a busy device is not a slow one, and may
// tell of parts, so it gets this many times as long as the opening took
private const val DETAIL_GRACE_OPENINGS = 4

// why: a detail that never comes must not hold the item for many times a slow opening
private const val DETAIL_GRACE_MAX_MILLIS = 2_000L

// why: a source that kept the item waiting this long failed for its server, which a second ask would wait for again
private const val ASK_AGAIN_WITHIN_MILLIS = 3_000L

/** What a source answered for an item's own streams beside its detail. After a failure [atOnce] it is asked again behind the detail, which its streams may build on. */
private class OwnStreams(private val answer: Result<Streams>, private val atOnce: Boolean, openMillis: Long) {
    /** What there is to play; null when the source gave nothing. */
    val streams: Streams? = answer.getOrNull()?.takeIf { it.streams.isNotEmpty() }

    /** How long the detail may still take once these are in and it was asked for. */
    val graceMillis: Long = (openMillis * DETAIL_GRACE_OPENINGS).coerceIn(DETAIL_GRACE_MILLIS, DETAIL_GRACE_MAX_MILLIS)

    /** [streams], or null when the source is to be asked again; throws the failure when it is not. */
    fun orAskAgain(): Streams? = streams ?: if (atOnce) null else answer.getOrThrow()
}

/**
 * The [ask] for an item's own streams that runs beside the one for its detail. One that ended answers null, "ask the source yourself": were the ask itself
 * there to wait for, whoever did would be cancelled with it, and a load that takes itself for cancelled says nothing and never ends.
 */
private class OwnAsk(scope: CoroutineScope, dispatcher: CoroutineDispatcher, ask: suspend () -> OwnStreams) {
    /** Done once the engine that is asked for the detail is open and has the call, or never will. */
    val detailAsked = CompletableDeferred<Unit>()

    /** What the source answered for the detail, null when it failed: from then on only that answer tells what plays. */
    val detail = CompletableDeferred<Detail?>()

    /** Whether [detail] tells of parts; set before it is done. */
    var hasParts = false

    private val answer = CompletableDeferred<OwnStreams?>()
    private val job = scope.launch(dispatcher) { answer.complete(ask()) }
    private var taken = false

    /** Selects what the source answered, without taking it. */
    val onAnswer get() = answer.onAwait

    init {
        job.invokeOnCompletion { answer.complete(null) }
    }

    /** What the source answered; null once it was taken or [end] was called. */
    suspend fun take(): OwnStreams? {
        if (taken) return null
        taken = true
        return answer.await()
    }

    fun end() {
        taken = true
        answer.complete(null)
        job.cancel()
    }
}

/** [StreamRepository] over the source calls, the downloads table, history's resume point, the segment and vote services, the settings and the HTTP client. */
public class RoomStreamRepository(
    private val feedDao: FeedDao,
    private val extensionDao: ExtensionDao,
    private val downloads: DownloadDao,
    private val prefs: PrefStore,
    private val sourceCalls: SourceCalls,
    private val history: HistoryRepository,
    private val channels: ChannelRepository,
    private val extensions: ExtensionRepository,
    private val segmentProviders: List<SegmentProvider>,
    private val votes: VoteProvider,
    private val http: HttpClient,
    private val torrents: TorrentPlayback,
    /** [IoDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher]. */
    private val ioDispatcher: CoroutineDispatcher,
    /** [CacheDir][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir]. */
    private val cacheDir: Path,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
) : StreamRepository {
    // why: a source whose history is off records no parts, so what this session saw stands in for them ([playsAlone])
    private val partSources = concurrentSet<String>()

    override suspend fun located(item: PlayItem): PlayItem = if (item.source == TORRENT_SOURCE && item.url.isEmpty()) item.copy(url = torrents.link(item.itemId).orEmpty()) else item

    override suspend fun resolveMedia(item: PlayItem, part: Int?, reuse: Detail?, forDownload: Boolean, later: CoroutineScope?, playback: PlaybackAsk?): ResolvedMedia {
        if (!forDownload) localAudiobookMedia(item, part)?.let { return it }
        val local = if (forDownload) null else localMedia(item.source, item.itemId)
        if (local != null) return ResolvedMedia(local.detail, Streams(listOf(Stream(local.path, StreamKind.PROGRESSIVE)), local.subtitles), null, local)
        if (item.source == RSS_SOURCE) return if (forDownload) podcastDownload(item) else ResolvedMedia(null, podcastStreams(item), null, null)
        if (item.source == TORRENT_SOURCE && !forDownload) return torrents.open(item.itemId, item.url)
        if (!forDownload) sourceCalls.play(item.source, item.itemId)?.let { return it }
        return if (forDownload || part != null || reuse != null || !takesTwoCalls(item)) detailFirst(item, part, reuse, forDownload, playback) else besideDetail(item, later?.takeIf { playsAlone(item) }, playback)
    }

    /** Asks the source for the detail, then for the streams of what the detail says to play; [own] saves the second ask for an item without parts. */
    private suspend fun detailFirst(item: PlayItem, part: Int?, reuse: Detail?, forDownload: Boolean, playback: PlaybackAsk?, own: OwnAsk? = null): ResolvedMedia {
        // why: only a source's output is gated; finished downloads and transcripts are the app's own files and come from the branches of resolveMedia
        return sourceCalls.callSource(item.source, item.sourceId) {
            // why: user-triggered; the detail only adds chapters and metadata, so what the source throws for it is a missing detail, not a failed play; a cancellation is not caught
            own?.detailAsked?.complete(Unit)
            val d = reuse ?: runCatchingContained { it.detail(item.itemId) }.getOrNull()
            val parts = d?.parts.orEmpty()
            if (parts.isNotEmpty()) partSources += item.source
            own?.hasParts = parts.isNotEmpty()
            own?.detail?.complete(d)
            if (forDownload || parts.isEmpty()) {
                // why: callSource runs this again through a peer after a block, where the streams asked for on the blocked way say nothing
                val given = own?.take()?.orAskAgain()
                val streams = given ?: it.streams(item.itemId, playback?.invoke(d)).fromSource(item.source)
                ResolvedMedia(d, sourceCalls.streamsWithWebViewHeaders(item.source, streams), null, null)
            } else {
                own?.end()
                // why: docs/library.md, an audiobook opened without a chapter picked resumes from the source's place when that is newer than this device's
                if (part == null) pullProgress(it, item, parts)
                val i = part ?: parts.map { p -> p.id }.let { ids -> history.resumePart(item, ids)?.let(ids::indexOf) } ?: 0
                val streams = it.streams(parts[i].id, playback?.invoke(d)).fromSource(item.source)
                ResolvedMedia(d, sourceCalls.streamsWithWebViewHeaders(item.source, streams), i, null)
            }
        }
    }

    /**
     * [detailFirst] with the item's own streams asked for at the same time, each call in a runtime of its own, as one runtime takes one call at a time. With
     * [later], streams that are there [OwnStreams.graceMillis] before the detail are the answer, and the rest goes on in that scope.
     */
    private suspend fun besideDetail(item: PlayItem, later: CoroutineScope?, playback: PlaybackAsk?, dispatcher: CoroutineDispatcher = Dispatchers.Default): ResolvedMedia = coroutineScope {
        val scope = later ?: this
        // why: opening a runtime checks its signature, so the second one opens off the caller's thread, the main one for the player
        val own = OwnAsk(scope, dispatcher) { ownStreams(item, playback) }
        val whole = scope.async { runCatchingExceptions { detailFirst(item, part = null, reuse = null, forDownload = false, playback, own) } }
        whole.invokeOnCompletion { own.detailAsked.complete(Unit) }
        var goesOn = false
        try {
            val alone = if (later == null) {
                null
            } else {
                select<OwnStreams?> {
                    own.detail.onAwait { null }
                    whole.onJoin { null }
                    own.onAnswer { answer -> answer?.takeIf { it.streams != null } }
                }
            }
            // why: on a real dispatcher, so the timeout is real time also under runTest's virtual clock, as in the runtime's own calls
            val streams = alone?.takeUnless {
                own.detailAsked.await()
                withContext(dispatcher) { withTimeoutOrNull(it.graceMillis) { own.detail.join() } } != null
            }?.streams ?: return@coroutineScope whole.await().getOrThrow()
            ResolvedMedia(null, sourceCalls.streamsWithWebViewHeaders(item.source, streams), null, null, later = own.detail).also {
                goesOn = true
                // why: a source that could not be asked has no detail, and only the detail is wanted now: whoever takes it asks for the streams of its parts
                whole.invokeOnCompletion { own.detail.complete(null) }
                own.detail.invokeOnCompletion { e -> if (e != null || own.hasParts) whole.cancel() }
            }
        } finally {
            if (!goesOn) {
                whole.cancel()
                own.end()
            }
        }
    }

    private suspend fun ownStreams(item: PlayItem, playback: PlaybackAsk?): OwnStreams {
        val start = TimeSource.Monotonic.markNow()
        // why: not callSource, so a block here moves the source to no peer: the call behind the detail does, and asks for both again there
        var openMillis = 0L
        val answer = runCatchingContained {
            val opened = sourceCalls.open(item.source, item.sourceId) ?: throw sourceCalls.absence(item.source)
            openMillis = start.elapsedNow().inWholeMilliseconds
            opened.use { it.streams(item.itemId, playback?.invoke(null)) }.fromSource(item.source)
        }
        return OwnStreams(answer, atOnce = start.elapsedNow().inWholeMilliseconds < ASK_AGAIN_WITHIN_MILLIS, openMillis)
    }

    /**
     * Whether the source may be asked for [item]'s streams beside its detail. Not one that is being paced, nor one with a WebView, whose loads wait for each
     * other and whose second call uses the session the first one got; and not an item known to have parts, whose own streams are never played.
     */
    private suspend fun takesTwoCalls(item: PlayItem): Boolean = !isBuiltInSource(item.source) &&
        (item.type == ContentType.VIDEO || item.type == ContentType.LIVE || item.type == ContentType.MUSIC) &&
        !channels.sourceBusy(item.source) &&
        Capability.WEBVIEW !in sourceCalls.capabilitiesOf(item.source) &&
        history.partProgress(item.source, item.itemId).isEmpty()

    /**
     * Whether [item] may start before its detail is known: nothing in it can then change what plays or how. An album or an episode may have parts, and so may
     * any item of a source that had some; a detail also tells which series an item belongs to, whose picks it starts with, and that a video is music.
     */
    private suspend fun playsAlone(item: PlayItem): Boolean = item.type != ContentType.MUSIC && item.entry == null &&
        item.source !in partSources && !history.playedParts(item.source) &&
        !prefs.prefValue(MusicAudioOnlyPref) &&
        prefs.prefRows.value?.none { (key, value) -> value.isNotEmpty() && key.startsWith(seriesChoicesOf(item.source)) } == true

    override fun podcastExtras(source: String, itemId: String): Flow<PodcastExtras> = flow {
        // why: read where the caller is, as the start's other queries are, so no other thread holds the database beside what the player does next
        val row = feedDao.get(source, itemId) ?: return@flow
        val chapters = flow { row.chaptersUrl?.let { fetchText(it) }?.let(::parseChaptersJson)?.takeIf { it.isNotEmpty() }?.let { emit(PodcastExtras(it)) } }
        val transcript = flow { transcriptOf(row)?.let { emit(PodcastExtras(transcript = it)) } }
        val both = merge(chapters, transcript).runningReduce { come, one -> PodcastExtras(come.chapters + one.chapters, come.transcript ?: one.transcript) }
        // why: off the caller's thread, which is the main one while the item plays: a transcript of hours is parsed and written here
        emitAll(both.flowOn(ioDispatcher))
    }

    private suspend fun transcriptOf(row: FeedItem): PodcastTranscript? {
        val vtt = rankTranscripts(decodeTranscripts(row.transcripts)).firstNotNullOfOrNull { t -> fetchText(t.url)?.let { transcriptToVtt(it, t.type) } } ?: return null
        // why: a cache that cannot be written to leaves the transcript out, as a failed fetch does, and not the chapters
        return runCatchingExceptions {
            val fs = systemFileSystem()
            val dir = cacheDir / TRANSCRIPTS_DIR
            fs.createDirectories(dir)
            val file = dir / "${sha1Of(row.itemId.encodeToByteArray()).toHexString()}.vtt"
            fs.write(file) { writeUtf8(vtt) }
            PodcastTranscript(Subtitle(file.toString(), "und", "Transcript", format = "vtt"), parseVttCues(vtt))
        }.getOrNull()
    }

    override suspend fun captionLines(captions: Subtitle, headers: Map<String, String>): List<TranscriptCue> = subtitleCues(captions, headers, http, ioDispatcher)

    // why: a podcast feed's chapters and transcript are optional, so what an outsider's server or file throws leaves them out
    private suspend fun fetchText(url: String): String? = runCatchingExceptions { http.getCapped(url, EXTRAS_MAX_BYTES)?.decodeToString() }.getOrNull()

    /**
     * Asks [rt] for its place in audiobook [item] and adopts it when newer ([HistoryRepository.adoptProgress]). A failure or a slow answer is
     * logged and leaves the local place: playback never waits on it.
     */
    internal suspend fun pullProgress(rt: ExtensionRuntime, item: PlayItem, parts: List<Part>, dispatcher: CoroutineDispatcher = Dispatchers.Default) {
        if (item.type != ContentType.AUDIOBOOK || parts.isEmpty()) return
        runCatchingExceptions {
            // why: on a real dispatcher, so the timeout is real time also under runTest's virtual clock, as in the runtime's own calls
            val remote = withContext(dispatcher) { withTimeoutOrNull(PULL_TIMEOUT_MILLIS) { if (rt.hasProgress()) rt.progress(item.itemId) else null } } ?: return
            history.adoptProgress(item, parts, remote)
        }.onFailure { e ->
            println("(tyba.audiobook) progress of ${item.itemId} failed: ${e.errorText()}")
        }
    }

    /** The enclosure, with the feed's chapters as a Detail and its timed transcript as a subtitle track, which the download keeps; one that is slow or fails is left out. */
    private suspend fun podcastDownload(item: PlayItem): ResolvedMedia {
        var extras = PodcastExtras()
        withTimeoutOrNull(EXTRAS_TIMEOUT_MILLIS) { podcastExtras(item.source, item.itemId).collect { extras = it } }
        val streams = podcastStreams(item)
        return ResolvedMedia(extras.detail(item), streams.copy(subtitles = streams.subtitles + listOfNotNull(extras.transcript?.track)), null, null)
    }

    // why: user-triggered (a player opening); a source that cannot answer has no comments, whatever it throws, but a cancelled caller gets no answer
    override suspend fun hasComments(source: String, sourceId: String?): Boolean = runCatchingContained { sourceCalls.callSourceOrNull(source, sourceId) { it.hasComments() } == true }.getOrDefault(false)

    override suspend fun commentSorts(source: String, sourceId: String?): List<CommentSort> = runCatchingContained { sourceCalls.callSourceOrNull(source, sourceId) { it.commentSorts() }.orEmpty() }.getOrDefault(emptyList())

    override fun commentThreads(scope: CoroutineScope, source: String, sourceId: String?, itemId: String, sort: CommentSort?): CommentThreads = CommentThreads(scope, prefs.pref(autoloadPref(AutoloadList.COMMENTS)), { channels.sourceBusy(source) }) { cursor -> sourceCalls.callSource(source, sourceId) { it.comments(itemId, cursor, sort) } ?: Page(emptyList()) }

    override fun commentSurfaces(source: String, sourceId: String?, live: Boolean): Flow<CommentSurfaces> = flow {
        val comments = hasComments(source, sourceId)
        val chat = extensions.hasChat(source, sourceId)
        val timed = hasTimedComments(source, sourceId)
        emitAll(
            combine(prefs.pref(CommentsBelowPref), prefs.pref(commentsPref(source))) { all, one ->
                CommentSurfaces(
                    below = Surface(
                        when {
                            !comments -> SurfaceOff.UNSUPPORTED
                            live -> SurfaceOff.LIVE
                            !all -> SurfaceOff.GLOBAL_SWITCH
                            !one -> SurfaceOff.SOURCE_SWITCH
                            else -> null
                        },
                    ),
                    chat = Surface(
                        when {
                            !chat -> SurfaceOff.UNSUPPORTED
                            !live -> SurfaceOff.LIVE
                            else -> null
                        },
                    ),
                    timed = Surface(
                        when {
                            !timed -> SurfaceOff.UNSUPPORTED
                            live -> SurfaceOff.LIVE
                            else -> null
                        },
                    ),
                    belowSwitch = all,
                    sourceSwitch = one,
                )
            },
        )
    }

    override suspend fun hasTimedComments(source: String, sourceId: String?): Boolean = Capability.TIMED_COMMENTS in sourceCalls.capabilitiesOf(source, sourceId)

    override fun timedComments(source: String, playId: String, sourceId: String?): TimedCommentsTrack = TimedCommentsTrack(
        fetch = { from ->
            sourceCalls.callSource(source, sourceId) { it.timedComments(playId, from) }
        },
        clock = clock,
    )

    override fun segmentActions(): Flow<Map<SegmentCategory, SegmentAction>> {
        val cats = SegmentCategory.entries
        return combine(cats.map { prefs.pref(segmentActionPref(it)) }) { values -> cats.zip(values).toMap() }
    }

    override fun segmentColors(): Flow<Map<SegmentCategory, Long>> {
        val cats = SegmentCategory.entries
        return combine(cats.map { prefs.pref(segmentColorPref(it)) }) { values -> cats.zip(values).mapNotNull { (c, v) -> v?.let { c to it } }.toMap() }
    }

    override suspend fun fetchSegments(item: PlayItem): List<Segment> = coroutineScope {
        val services = segmentProviders.map { async { it.segments(item) } }
        extensionSegments(item) + services.awaitAll().flatten()
    }.filter { it.endSeconds > it.startSeconds }.distinct().sortedBy { it.startSeconds }

    private suspend fun extensionSegments(item: PlayItem): List<Segment> {
        val matching = extensionDao.observeInstalled().first().filter {
            val m = it.manifestOrNull()
            m != null && Capability.SEGMENTS in m.capabilities && item.source in m.segmentSources
        }
        return coroutineScope {
            matching.map { ext ->
                async {
                    // why: user-triggered (a video playing); a source that cannot give segments adds none, whatever it throws
                    runCatchingExceptions {
                        withTimeoutOrNull(10_000) {
                            sourceCalls.callSourceOrNull(ext.id) { it.segments(item.source, item.itemId, item.url) }
                        } ?: emptyList()
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }
    }

    override suspend fun setIntegrationServer(s: IntegrationServer, raw: String): Boolean {
        if (raw.isBlank()) {
            prefs.set(s.pref, s.default)
            return true
        }
        val url = normalizeServer(raw) ?: return false
        prefs.set(s.pref, url)
        return true
    }

    override fun deArrowConfig(): Flow<DeArrowConfig?> = combine(
        prefs.pref(IntegrationSwitch.DEARROW.pref),
        prefs.pref(IntegrationSwitch.DEARROW_TITLES.pref),
        prefs.pref(IntegrationSwitch.DEARROW_THUMBNAILS.pref),
        prefs.pref(IntegrationServer.DEARROW.pref),
        prefs.pref(IntegrationServer.DEARROW_THUMBNAILS.pref),
    ) { on, titles, thumbs, server, thumbServer ->
        if (on && (titles || thumbs)) DeArrowConfig(server, thumbServer, titles, thumbs) else null
    }.combine(prefs.pref(IntegrationSwitch.DEARROW_RANDOM_FRAME.pref)) { c, random -> c?.copy(randomFrame = random) }

    override suspend fun dislikeVotes(item: PlayItem): Votes? = votes.votes(item)

    override suspend fun localMedia(source: String, itemId: String): LocalMedia? {
        val e = downloads.get(source, itemId) ?: return null
        // why: an audiobook of several chapters is a folder ([localAudiobook]); one that is a single file plays as a sound does
        if (e.type.readable) return null
        val path = e.path ?: return null
        if (e.status != DownloadStatus.DONE || !path.toPath().isFile()) return null
        return LocalMedia(path, e.audioOnly, decodeDetail(e.detailJson), decodeSubtitles(e.subtitlesJson).filter { it.url.toPath().exists() })
    }

    override suspend fun localPages(source: String, itemId: String): Pages? {
        val e = downloads.get(source, itemId) ?: return null
        val dir = e.path?.toPath() ?: return null
        if (!e.type.paged || e.status != DownloadStatus.DONE || !dir.isChapterDir()) return null
        val index = readChapterIndex(dir)?.takeIf { it.pages.isNotEmpty() } ?: return null
        val images = index.pages.map { page ->
            val file = dir / page.file
            if (!file.isFile()) return null
            PageImage(fileUri(file), page.width, page.height, page.descramble)
        }
        return Pages(images)
    }

    override suspend fun localBook(source: String, itemId: String): OpenedBook? {
        val e = downloads.get(source, itemId) ?: return null
        if (e.type != ContentType.BOOK || e.status != DownloadStatus.DONE) return null
        val path = e.path?.toPath() ?: return null
        return withContext(ioDispatcher) {
            when {
                path.isBookDir() -> openBookFolder(path, e.title, itemId)
                path.isFile() -> formatOfCopy(path)?.let { openBookFile(path, it) }
                else -> null
            }
        }
    }

    override suspend fun bookContent(source: String, itemId: String): BookContent {
        val content = sourceCalls.callSource(source) { rt -> if (!rt.hasBook()) throw BookUnsupported(source) else rt.book(itemId) }
        // why: session headers are resolved at read time for the URLs the book actually uses, never cached in the returned BookContent consumers
        val epubUrl = content.epub
        val urls = if (epubUrl != null) {
            listOf(epubUrl)
        } else {
            htmlBlocks(content.html.orEmpty()) { raw -> webTarget(content.baseUrl, raw) }.blocks
                .filterIsInstance<Block.Image>()
                .map { it.src }
                .filter { it.startsWith("http", ignoreCase = true) }
                .distinct()
        }
        val headers = sourceCalls.webViewHeaders(source, content.headers, urls)
        return if (headers === content.headers) content else content.copy(headers = headers)
    }

    /** The downloaded audiobook [itemId], or null unless its row is DONE, of type AUDIOBOOK and every chapter's file is there. */
    private suspend fun localAudiobook(source: String, itemId: String): LocalAudiobook? {
        val e = downloads.get(source, itemId) ?: return null
        if (e.type != ContentType.AUDIOBOOK || e.status != DownloadStatus.DONE) return null
        val dir = e.path?.toPath()?.takeIf { it.isAudiobookDir() } ?: return null
        val index = readAudiobookIndex(dir)?.takeIf { it.parts.isNotEmpty() } ?: return null
        val files = index.parts.map { dir.plainChild(it.file)?.takeIf { f -> f.isFile() } ?: return null }
        val parts = index.parts.map { Part(it.id, it.title, it.durationSeconds) }
        val detail = decodeDetail(e.detailJson) ?: Detail(Item(itemId, ContentType.AUDIOBOOK, e.title, e.url))
        return LocalAudiobook(detail.copy(parts = parts), files, e.audioOnly)
    }

    /**
     * Plays a downloaded audiobook from its folder (docs/library.md): chapter [part], else the resumed one, else the first, each from its local file. A book
     * opened without a chapter picked still asks its source for the place first, as online; an unreachable source leaves the local place.
     */
    private suspend fun localAudiobookMedia(item: PlayItem, part: Int?): ResolvedMedia? {
        val book = localAudiobook(item.source, item.itemId) ?: return null
        val parts = book.detail.parts
        if (part == null) {
            runCatchingExceptions {
                sourceCalls.callSourceOrNull(item.source, item.sourceId) { pullProgress(it, item, parts) }
            }.onFailure { e ->
                // why: offline the source is often unreachable; the book plays from disk at the local place
                println("(tyba.audiobook) progress of ${item.itemId} failed: ${e.errorText()}")
            }
        }
        val ids = parts.map { it.id }
        val i = part?.takeIf { it in parts.indices } ?: history.resumePart(item, ids)?.let(ids::indexOf) ?: 0
        val file = book.files[i]
        val local = LocalMedia(file.toString(), book.audioOnly, book.detail, emptyList())
        return ResolvedMedia(book.detail, Streams(listOf(Stream(file.toString(), StreamKind.PROGRESSIVE))), i, local)
    }

    override suspend fun archivePlan(item: PlayItem, height: Int?, audioOnly: Boolean): ArchivePlan? = if (!item.type.archivable || item.kind == ItemKind.SERIES) null else prefs.prefValue(ArchiveRulesPref).plan(item, height, audioOnly)
}
