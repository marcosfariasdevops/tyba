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
import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Block
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookUnsupported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.OpenedBook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.htmlBlocks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.openEpubFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.webTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AutoloadList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TRANSCRIPTS_DIR
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha1Of
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExtensionDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLinkDao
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.isBookFile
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifestOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.ANISKIP_TYPES
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.DeArrowConfig
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.MAL_URL
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.SponsorBlockCategories
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.Votes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.hashPrefix
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.normalizeServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.parseAniSkip
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.parseSponsorBlock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.parseVotes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.youtubeVideoId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.archivable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.downloadsChapters
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.paged
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.resumes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.getCapped
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentSurfaces
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentThreads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ResolvedMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SegmentAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Surface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SurfaceOff
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.TimedCommentsTrack
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.fromExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.podcastStreams
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.segmentActionPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.segmentColorPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.subtitleCues
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.AniListClient
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ExternalRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.Path
import okio.Path.Companion.toPath

/**
 * Streams and what plays beside them (docs/player.md): what an item plays (a finished download, an RSS enclosure or the extension's streams),
 * the comments, live chat and time-synced comments an item offers, skip segments from extensions, SponsorBlock and AniSkip,
 * the DeArrow and Return YouTube Dislike lookups with their servers, the finished downloads read back from disk and the archive rules.
 */
public interface StreamRepository {
    /**
     * The finished download when there is one (not [forDownload]; a downloaded audiobook plays its chapter's file), else the RSS enclosure, else the extension:
     * detail ([reuse] when given) and the streams of part [part] (else the resumed part, else the first) for a parts item.
     * [forDownload]: skips local media and parts and asks for the item's own streams, as the downloader always did.
     */
    public suspend fun resolveMedia(item: PlayItem, part: Int? = null, reuse: Detail? = null, forDownload: Boolean = false): ResolvedMedia

    /**
     * The chapters and timed transcript of podcast item [itemId] of [source], fetched through the shared client (so the proxy and DoH apply) when
     * the item plays; a body over 2 MB counts as not fetched. The best transcript that fetches and is timed wins.
     */
    public suspend fun podcastExtras(source: String, itemId: String): PodcastExtras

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

    /** Segments for [item] from SponsorBlock and AniSkip (each when on) and every installed extension that declares SEGMENTS and lists item.source in segmentSources.
     *  A failing provider contributes nothing. Result sorted by start, exact duplicates removed. */
    public suspend fun fetchSegments(item: PlayItem): List<Segment>

    /** AniSkip opening, ending and recap segments for [item] when the integration is on and the episode's work has a MyAnimeList id; empty otherwise and on any failure. Sends the MAL id and episode number. */
    public suspend fun aniSkipSegments(item: PlayItem): List<Segment>

    public fun integrationServer(s: IntegrationServer): Flow<String>

    /** Saves [raw] when it is a valid server URL (blank resets to the default); returns false and saves nothing otherwise. */
    public suspend fun setIntegrationServer(s: IntegrationServer, raw: String): Boolean

    /** SponsorBlock segments for [item] when the integration is on and the item is a YouTube video; empty on any failure. */
    public suspend fun sponsorBlockSegments(item: PlayItem): List<Segment>

    public fun deArrowConfig(): Flow<DeArrowConfig?>

    /** RYD votes for [item] when the integration is on and the item is a YouTube video; null otherwise and on any failure. Sends the full video id (ADR 0005). */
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

/** [StreamRepository] over the source calls, the downloads table, history's resume point, the tracker links, the settings and the HTTP client. */
public class RoomStreamRepository(
    private val feedDao: FeedDao,
    private val extensionDao: ExtensionDao,
    private val mediaLinkDao: MediaLinkDao,
    private val downloads: DownloadDao,
    private val prefs: PrefStore,
    private val sourceCalls: SourceCalls,
    private val history: HistoryRepository,
    private val tracking: TrackingRepository,
    private val channels: ChannelRepository,
    private val extensions: ExtensionRepository,
    private val http: HttpClient,
    /** [IoDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher]. */
    private val ioDispatcher: CoroutineDispatcher,
    /** [CacheDir][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir]. */
    private val cacheDir: Path,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
) : StreamRepository {

    override suspend fun resolveMedia(item: PlayItem, part: Int?, reuse: Detail?, forDownload: Boolean): ResolvedMedia {
        if (!forDownload) localAudiobookMedia(item, part)?.let { return it }
        val local = if (forDownload) null else localMedia(item.source, item.itemId)
        if (local != null) return ResolvedMedia(local.detail, Streams(listOf(Stream(local.path, StreamKind.PROGRESSIVE)), local.subtitles), null, local)
        if (item.source == RSS_SOURCE) return podcastMedia(item)
        // why: only extension output is gated; finished downloads and transcripts are the app's own files and come from the branches above
        return sourceCalls.callSource(item.source, item.sourceId) {
            // why: user-triggered; the detail only adds chapters and metadata, so what the source throws for it is a missing detail, not a failed play; a cancellation is not caught
            val d = reuse ?: runCatchingContained { it.detail(item.itemId) }.getOrNull()
            val parts = d?.parts.orEmpty()
            if (forDownload || parts.isEmpty()) {
                val streams = it.streams(item.itemId).fromExtension()
                ResolvedMedia(d, sourceCalls.streamsWithWebViewHeaders(item.source, streams), null, null)
            } else {
                // why: docs/library.md, an audiobook opened without a chapter picked resumes from the source's place when that is newer than this device's
                if (part == null) pullProgress(it, item, parts)
                val i = part ?: parts.map { p -> p.id }.let { ids -> history.resumePart(item, ids)?.let(ids::indexOf) } ?: 0
                val streams = it.streams(parts[i].id).fromExtension()
                ResolvedMedia(d, sourceCalls.streamsWithWebViewHeaders(item.source, streams), i, null)
            }
        }
    }

    override suspend fun podcastExtras(source: String, itemId: String): PodcastExtras {
        val row = feedDao.get(source, itemId) ?: return PodcastExtras(emptyList(), null)
        val chapters = row.chaptersUrl?.let { fetchText(it) }?.let(::parseChaptersJson).orEmpty()
        var vtt: String? = null
        for (t in rankTranscripts(decodeTranscripts(row.transcripts))) {
            vtt = fetchText(t.url)?.let { transcriptToVtt(it, t.type) }
            if (vtt != null) break
        }
        return PodcastExtras(chapters, vtt)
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

    /** The enclosure, with the feed's chapters as a Detail and its timed transcript as a subtitle track and as cues; a slow or failing fetch leaves them out. */
    private suspend fun podcastMedia(item: PlayItem): ResolvedMedia {
        val extras = withTimeoutOrNull(EXTRAS_TIMEOUT_MILLIS) { podcastExtras(item.source, item.itemId) }
        val base = podcastStreams(item)
        val vtt = extras?.transcriptVtt
        val track = vtt?.let {
            val f = withContext(ioDispatcher) {
                val fs = systemFileSystem()
                val dir = cacheDir / TRANSCRIPTS_DIR
                fs.createDirectories(dir)
                val name = sha1Of(item.itemId.encodeToByteArray()).toHexString()
                (dir / "$name.vtt").also { f -> fs.write(f) { writeUtf8(it) } }
            }
            Subtitle(f.toString(), "und", "Transcript", format = "vtt")
        }
        val detail = extras?.chapters?.takeIf { it.isNotEmpty() }?.let { Detail(Item(item.itemId, item.type, item.title, item.url), chapters = it) }
        return ResolvedMedia(detail, if (track == null) base else base.copy(subtitles = base.subtitles + track), null, null, extras?.cues.orEmpty())
    }

    // why: user-triggered (a player opening); a source that cannot answer has no comments, whatever it throws, but a cancelled caller gets no answer
    override suspend fun hasComments(source: String, sourceId: String?): Boolean = runCatchingContained { sourceCalls.callSourceOrNull(source, sourceId) { it.hasComments() } == true }.getOrDefault(false)

    override suspend fun commentSorts(source: String, sourceId: String?): List<CommentSort> = runCatchingContained { sourceCalls.callSourceOrNull(source, sourceId) { it.commentSorts() }.orEmpty() }.getOrDefault(emptyList())

    override fun commentThreads(scope: CoroutineScope, source: String, sourceId: String?, itemId: String, sort: CommentSort?): CommentThreads = CommentThreads(scope, channels.autoload(AutoloadList.COMMENTS), { channels.sourceBusy(source) }) { cursor -> sourceCalls.callSource(source, sourceId) { it.comments(itemId, cursor, sort) } ?: Page(emptyList()) }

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

    override suspend fun hasTimedComments(source: String, sourceId: String?): Boolean = extensionDao.installed(source)?.manifestOrNull()?.capabilitiesOf(sourceId)?.contains(Capability.TIMED_COMMENTS) == true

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
        val sponsorBlock = async { sponsorBlockSegments(item) }
        val aniSkip = async { aniSkipSegments(item) }
        extensionSegments(item) + sponsorBlock.await() + aniSkip.await()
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

    /**
     * The MyAnimeList id of a work, or null. Tried in order: its MyAnimeList tracker link, a media link member holding it (a reference
     * `mal:<id>` or a myanimelist.net URL), then its AniList tracker link asked for `idMal` (a request, so last; the id is not stored, ADR 0005).
     */
    private suspend fun malIdFor(source: String, seriesId: String): String? {
        val links = tracking.links(source, seriesId).first()
        links[TrackerService.MAL]?.let { return it }
        mediaLinkMalId(source, seriesId)?.let { return it }
        val anilist = links[TrackerService.ANILIST] ?: return null
        // why: user-triggered (a video playing); AniList being down or refusing only means no AniSkip lookup
        return runCatchingExceptions { AniListClient(http).malId(anilist) }.getOrNull()
    }

    private suspend fun mediaLinkMalId(source: String, seriesId: String): String? {
        val dao = mediaLinkDao
        return dao.membersFor(source, seriesId).map { it.linkId }.distinct().firstNotNullOfOrNull { id ->
            dao.members(id).firstNotNullOfOrNull { m ->
                if (m.key.isReference) {
                    ExternalRef.parse(m.refId)?.takeIf { it.scheme == "mal" }?.id
                } else {
                    m.url?.let { MAL_URL.find(it)?.groupValues?.get(1) }
                }
            }
        }
    }

    override suspend fun aniSkipSegments(item: PlayItem): List<Segment> {
        if (!prefs.pref(IntegrationSwitch.ANISKIP.pref).first()) return emptyList()
        val entry = item.entry ?: return emptyList()
        if (item.type != ContentType.VIDEO) return emptyList()
        val episode = entry.number?.takeIf { it >= 1 && it == kotlin.math.floor(it) }?.toLong() ?: return emptyList()
        val mal = malIdFor(item.source, entry.seriesId) ?: return emptyList()
        val server = integrationServer(IntegrationServer.ANISKIP).first()
        // why: user-triggered (a video playing); AniSkip answers 404 for an episode it has no times for, and any other failure only means no segments
        return runCatchingExceptions {
            withTimeoutOrNull(10_000) {
                val body = http.get("$server/v2/skip-times/$mal/$episode") {
                    ANISKIP_TYPES.forEach { parameter("types", it) }
                    parameter("episodeLength", item.durationSeconds ?: 0)
                }.bodyAsText()
                parseAniSkip(body)
            } ?: emptyList()
        }.getOrDefault(emptyList())
    }

    override fun integrationServer(s: IntegrationServer): Flow<String> = prefs.pref(s.pref)

    override suspend fun setIntegrationServer(s: IntegrationServer, raw: String): Boolean {
        if (raw.isBlank()) {
            prefs.set(s.pref, s.default)
            return true
        }
        val url = normalizeServer(raw) ?: return false
        prefs.set(s.pref, url)
        return true
    }

    override suspend fun sponsorBlockSegments(item: PlayItem): List<Segment> {
        if (!prefs.pref(IntegrationSwitch.SPONSORBLOCK.pref).first()) return emptyList()
        val id = youtubeVideoId(item.url) ?: return emptyList()
        val server = integrationServer(IntegrationServer.SPONSORBLOCK).first()
        // why: user-triggered (a video playing); SponsorBlock answers 404 when no video under the prefix has segments, and any other failure only means no segments
        return runCatchingExceptions {
            withTimeoutOrNull(10_000) {
                val body = http.get("$server/api/skipSegments/${hashPrefix(id)}") {
                    // why: SponsorBlock has no recap category
                    parameter("categories", SponsorBlockCategories.joinToString(",", "[", "]") { "\"${it.name.lowercase()}\"" })
                }.bodyAsText()
                parseSponsorBlock(body, id)
            } ?: emptyList()
        }.getOrDefault(emptyList())
    }

    override fun deArrowConfig(): Flow<DeArrowConfig?> = combine(
        prefs.pref(IntegrationSwitch.DEARROW.pref),
        prefs.pref(IntegrationSwitch.DEARROW_TITLES.pref),
        prefs.pref(IntegrationSwitch.DEARROW_THUMBNAILS.pref),
        integrationServer(IntegrationServer.DEARROW),
        integrationServer(IntegrationServer.DEARROW_THUMBNAILS),
    ) { on, titles, thumbs, server, thumbServer ->
        if (on && (titles || thumbs)) DeArrowConfig(server, thumbServer, titles, thumbs) else null
    }.combine(prefs.pref(IntegrationSwitch.DEARROW_RANDOM_FRAME.pref)) { c, random -> c?.copy(randomFrame = random) }

    override suspend fun dislikeVotes(item: PlayItem): Votes? {
        if (!prefs.pref(IntegrationSwitch.RYD.pref).first()) return null
        val id = youtubeVideoId(item.url) ?: return null
        val server = integrationServer(IntegrationServer.RYD).first()
        // why: user-triggered (a video playing); RYD answers 404 for unknown ids and 400 for invalid ones, and any other failure only means no counts
        return runCatchingExceptions {
            withTimeoutOrNull(10_000) {
                parseVotes(http.get("$server/votes") { parameter("videoId", id) }.bodyAsText())
            }
        }.getOrNull()
    }

    override suspend fun localMedia(source: String, itemId: String): LocalMedia? {
        val e = downloads.get(source, itemId) ?: return null
        if (e.type.readable || e.type.downloadsChapters) return null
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
                path.isBookFile() -> openEpubFile(path)
                path.isBookDir() -> openBookFolder(path, e.title, itemId)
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
