package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentPlayback
import okio.IOException

/** Probes whether this device can load a queued media reference with its own extensions and files; never plays or sends content. */
public interface WatchProbe {
    /** Null when this device can load [item]; otherwise why it cannot. */
    public suspend fun probe(item: ItemRow): LoadFailure?
}

/** [WatchProbe] over the same repositories the player and readers open from. */
public class RepositoryWatchProbe(
    private val streams: StreamRepository,
    private val series: SeriesRepository,
    private val books: LocalBookRepository,
    private val torrents: TorrentPlayback,
) : WatchProbe {
    override suspend fun probe(item: ItemRow): LoadFailure? = probeWatchItem(
        item = item,
        // why: a suggestion of another person must not make this device look for a torrent and show its address (ADR 0028)
        resolveMedia = { play ->
            if (play.source != TORRENT_SOURCE) {
                streams.resolveMedia(play).arriving?.close()
            } else if (!torrents.has(play.itemId)) {
                throw IOException("Torrent not found")
            }
        },
        chapterPages = { source, itemId -> series.chapterPages(source, itemId) },
        bookContent = { source, itemId -> streams.bookContent(source, itemId) },
        openLocalBook = { local -> books.open(local.source, local.itemId, local.title).close() },
    )
}

internal suspend fun probeWatchItem(
    item: ItemRow,
    resolveMedia: suspend (PlayItem) -> Unit,
    chapterPages: suspend (String, String) -> Unit,
    bookContent: suspend (String, String) -> Unit,
    openLocalBook: suspend (ItemRow) -> Unit,
): LoadFailure? {
    val outcome = runCatchingExceptions {
        val play = item.toPlayItem()
        when (item.type) {
            ContentType.VIDEO, ContentType.MUSIC, ContentType.LIVE -> resolveMedia(play)
            ContentType.COMIC -> chapterPages(item.source, item.itemId)
            ContentType.BOOK -> if (item.source == LOCAL_SOURCE) openLocalBook(item) else bookContent(item.source, item.itemId)
            ContentType.PODCAST, ContentType.AUDIOBOOK -> return LoadFailure.OTHER
        }
    }
    return outcome.exceptionOrNull()?.let(::failureOf)
}

private val regionError = Regex("""geo[- ]?(block|restrict)|region[- ]?(block|restrict)|(?:unavailable|not available|blocked|restricted) in (?:your|this) (?:country|region)""")
private val notFoundError = Regex("""\b(?:404|410|not found|no such file|removed|deleted)\b""")

internal fun failureOf(error: Throwable): LoadFailure {
    val causes = generateSequence(error) { cause -> cause.cause?.takeIf { it !== cause } }.take(8).toList()
    return when {
        causes.any { cause ->
            val message = cause.message.orEmpty().lowercase()
            "extension not installed" in message || "missing extension" in message || "extension missing" in message
        } -> LoadFailure.EXTENSION_MISSING

        causes.any { cause ->
            val message = cause.message.orEmpty()
            notFoundError.containsMatchIn(message.lowercase())
        } -> LoadFailure.NOT_FOUND

        causes.any { cause -> regionError.containsMatchIn(cause.message.orEmpty().lowercase()) } -> LoadFailure.REGION_BLOCKED

        else -> LoadFailure.OTHER
    }
}
