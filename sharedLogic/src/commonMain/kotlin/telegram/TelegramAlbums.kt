package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPiece
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPlace
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaSource
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

// why: Telegram's albums have at most ten messages, so a page always holds more than one
private const val POSTS = 60

/** The media of the picked channels as their page shows it: each album is one post. */
internal class TelegramChannelMedia(private val telegram: Telegram) : MediaSource {
    override val creators: Flow<List<CreatorRef>> = telegram.picks.map { picks -> picks.map { it.creator } }

    override suspend fun place(creatorId: String): MediaPlace? = telegram.picks.first().firstOrNull { it.id.toString() == creatorId }?.let { if (it.content == TelegramContent.AUTOMATIC) MediaPlace.FIRST else MediaPlace.TAB }

    override suspend fun page(creatorId: String, filter: MediaFilter, oldestFirst: Boolean, cursor: String?): MediaPage {
        val pick = telegram.picks.first().chosen(creatorId)
        val kinds = TelegramMediaKind.entries.filter { filter.kind == null || it.shared == filter.kind }
        val from = if (cursor == null) null else cursor.toLongOrNull() ?: return MediaPage(emptyList(), null)
        val page = telegram.albums(pick, kinds, "", from, oldestFirst, POSTS)
        return MediaPage(page.albums.map { it.post(pick) }, page.next)
    }
}

/** Messages by date, those of one album together and in their order; [next] is where the page after goes on from. */
internal class TelegramAlbumPage(val albums: List<List<TelegramMedia>>, val next: String?)

/** One page of the messages of [kinds] that match [query], past the message [from]. Telegram lists one kind at a time, so each is asked from the same place. An album is never split between two pages. */
internal suspend fun Telegram.albums(pick: TelegramPick, kinds: List<TelegramMediaKind>, query: String, from: Long?, oldestFirst: Boolean, limit: Int): TelegramAlbumPage {
    val lists = reading {
        coroutineScope { kinds.map { kind -> async { if (oldestFirst) mediaAfter(pick.id, kind, from ?: 0, limit) else media(pick.id, kind, query, from, limit) } }.awaitAll() }
    }
    val order = if (oldestFirst) compareBy<TelegramMedia> { it.message } else compareByDescending { it.message }
    val all = lists.flatten().distinctBy { it.message }.sortedWith(order)
    var page = all.take(limit)
    val more = all.size > page.size || lists.any { it.size >= limit }
    val last = page.lastOrNull()?.album
    // why: the rest of the last album may come only with the next page, which then starts with all of it
    if (more && last != null) page = page.dropLastWhile { it.album == last }.ifEmpty { page }
    return TelegramAlbumPage(
        page.groupBy { it.album to (if (it.album == null) it.message else null) }.values.map { album -> album.sortedBy { it.message } },
        page.lastOrNull()?.message?.toString()?.takeIf { more },
    )
}

/** What [ask] answers, with a channel that is not there for the account any more as one that is gone. */
internal suspend fun <T> reading(ask: suspend () -> T): T = try {
    ask()
} catch (e: TelegramException) {
    throw if (e.refusal == TelegramRefusal.Channel) TelegramClosedException() else e
}

// why: an id may come from sync, a backup or a watch together host, and only what the person chose is read (ADR 0029)
internal fun List<TelegramPick>.chosen(channel: String?): TelegramPick = firstOrNull { channel == null || it.id.toString() == channel } ?: throw TelegramNotChosenException()

internal val TelegramPick.creator: CreatorRef get() = CreatorRef(id.toString(), title, pictureUrl(id, null))

private val TelegramMediaKind.shared: MediaKind get() = when (this) {
    TelegramMediaKind.PICTURE -> MediaKind.PICTURE
    TelegramMediaKind.VIDEO -> MediaKind.VIDEO
    TelegramMediaKind.AUDIO -> MediaKind.AUDIO
    TelegramMediaKind.DOCUMENT -> MediaKind.FILE
}

/** The pages of the chapter that messages sent together are; what else an album holds is none. */
internal val List<TelegramMedia>.pages: List<TelegramMedia> get() = filter { it.kind == TelegramMediaKind.PICTURE }

/** The chapter that the pictures sent together are in a channel of comics; null for anything else. It is as sensitive as any of its pages. */
internal fun List<TelegramMedia>.chapter(pick: TelegramPick): Item? {
    val pages = this.pages
    if (pick.content != TelegramContent.COMICS || pages.size < 2) return null
    return pages.first().copy(caption = caption, sensitive = pages.any { it.sensitive }).toItem(pick)
}

// why: Telegram shows the text of any one of an album's messages as the album's
private val List<TelegramMedia>.caption: String get() = firstOrNull { it.caption.isNotBlank() }?.caption.orEmpty()

private fun List<TelegramMedia>.post(pick: TelegramPick): MediaPost = first().let { first ->
    MediaPost(telegramItemId(first.channel, first.message), first.publishedAtMillis, caption, map { it.piece(pick) }, first.toItem(pick).url, chapter(pick), pick.creator)
}

private fun TelegramMedia.piece(pick: TelegramPick): MediaPiece {
    val item = toItem(pick)
    return MediaPiece(
        item.id,
        kind.shared,
        if (kind == TelegramMediaKind.DOCUMENT) fileName.ifBlank { item.title } else item.title,
        checkNotNull(item.contentRating),
        item.thumbnail,
        if (kind == TelegramMediaKind.PICTURE) pictureUrl(channel, message, whole = true) else null,
        item.durationSeconds,
        files.firstOrNull()?.size,
        item.takeIf { kind != TelegramMediaKind.PICTURE && it.unavailable == null },
        canBeSaved,
    )
}
