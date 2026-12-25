package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Creator
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.AdSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelClosed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BuiltInFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BuiltInSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.effectiveRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.unreadFormat
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FileServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ResolvedMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.COMIC_ARCHIVE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PagesUnsupported
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import okio.ByteString
import okio.IOException
import okio.Path

/** The id every Telegram channel is stored under; the channel is the source's or the creator's id. */
public const val TELEGRAM_SOURCE: String = "@telegram"

/** The sections of a channel; the interface shows [title] in the app's language. */
public enum class TelegramSection(internal val id: String, public val title: String, internal val type: ContentType?, internal val kinds: List<TelegramMediaKind>) {
    NEWEST("newest", "Newest", null, OPENED),
    VIDEOS("video", "Videos", ContentType.VIDEO, listOf(TelegramMediaKind.VIDEO)),
    AUDIO("audio", "Audio", ContentType.MUSIC, listOf(TelegramMediaKind.AUDIO)),
    FILES("document", "Files", null, listOf(TelegramMediaKind.DOCUMENT)),
}

private const val PAGE = 30

/** The kinds a player or a reader opens by themselves. */
private val OPENED = TelegramMediaKind.entries - TelegramMediaKind.PICTURE
private const val CHANNEL_LINK_OFFSET = 1_000_000_000_000L
private const val PICTURE_SCHEME = "tyba-telegram://"
private const val WHOLE = "/whole"
private const val LONG_CAPTION = 120

private val CAPABILITIES = setOf(Capability.SEARCH, Capability.FEED, Capability.CREATOR, Capability.DETAIL, Capability.STREAMS)
private val PLAYED = setOf(ContentType.VIDEO, ContentType.MUSIC, ContentType.AUDIOBOOK)
private val VIDEO_FILES = setOf("mp4", "m4v", "mkv", "webm", "mov", "avi", "ts", "m2ts", "mpg", "mpeg", "wmv", "flv", "3gp", "ogv")
private val AUDIO_FILES = setOf("mp3", "m4a", "flac", "ogg", "oga", "opus", "wav", "aac", "wma", "aiff", "ape", "mka")
private val BOOK_FILES = setOf("epub", "fb2", "md", "txt")
private val UNREAD_FILES = setOf("cbr", "cb7", "cbt", "pdf")
private val OPENED_FILES = VIDEO_FILES + AUDIO_FILES + BOOK_FILES + "m4b"

/** A channel or a message is not there for this account any more, or was never chosen. */
public open class TelegramGoneException(message: String) : IOException(message)

/** A chosen channel that became private or that the account left. */
public class TelegramClosedException :
    TelegramGoneException("This Telegram channel is private now, or the account left it"),
    ChannelClosed

/** The person did not choose this channel on this device: it may come from another device, or was taken out here. */
public class TelegramNotChosenException :
    TelegramGoneException("This Telegram channel is not among the chosen ones"),
    BuiltInFailure {
    override val kind: SourceErrorKind get() = SourceErrorKind.NOT_CHOSEN
}

/** The picked channels as sources of the app (ADR 0029): each is one source and one creator, and an item is one message with media. */
public class TelegramSources(
    private val telegram: Telegram,
    /** Null where the platform has none, and then nothing plays. */
    server: FileServer?,
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope]. */
    scope: CoroutineScope,
    /** [IoDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher]. */
    ioDispatcher: CoroutineDispatcher,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    clock: () -> Long,
) : BuiltInSources {
    private val files = TelegramFiles(telegram, scope, ioDispatcher)
    private val telegramWorks = TelegramWorks(telegram, ioDispatcher, clock)
    private val playback = server?.let { TelegramPlayback(files, it, scope) }

    override val id: String = TELEGRAM_SOURCE

    override val sources: Flow<List<BrowseSource>> = telegram.picks.map { picks -> picks.map { it.source() } }

    override val rated: Flow<List<BrowseSource>> = telegram.keptPicks.map { picks -> picks.map { it.source() } }

    private fun TelegramPick.source() = BrowseSource(TELEGRAM_SOURCE, id.toString(), title, icon = null, CAPABILITIES, audience, content.types)

    // why: stored pages would outlive a channel taken out, a changed content type and a sign-out, and travel to the paired devices (ADR 0029)
    override val keepsPages: Boolean get() = false

    override val lacks: Flow<(creatorId: String?) -> IOException?> = combine(telegram.state, telegram.picks) { state, picks ->
        val chosen = picks.mapTo(HashSet()) { it.id.toString() }
        return@combine { creatorId: String? ->
            when {
                state == TelegramState.Unavailable -> null
                state !is TelegramState.SignedIn -> TelegramSignedOutException()
                if (creatorId == null) chosen.isEmpty() else creatorId.substringBefore(':') !in chosen -> TelegramNotChosenException()
                else -> null
            }
        }
    }

    /** A video or a sound; a book is opened by its reader. */
    override suspend fun play(itemId: String): ResolvedMedia? = playback?.let { runtime(null).play(itemId, it) }

    override suspend fun file(itemId: String, height: Int?, audioOnly: Boolean): SourceFile? = runtime(null).file(itemId, height, audioOnly, files)

    override suspend fun picture(url: String): ByteString? = if (isTelegramPicture(url)) telegram.picture(url) ?: throw TelegramGoneException("This picture is not there any more") else null

    override val media: MediaSource = TelegramChannelMedia(telegram)

    override val works: WorkSource get() = telegramWorks

    override val ads: AdSource = TelegramAds(telegram)

    override suspend fun open(sourceId: String?): ExtensionRuntime = runtime(sourceId)

    private suspend fun runtime(sourceId: String?) = TelegramRuntime(telegram, telegram.picks.first(), telegramWorks, sourceId)
}

/** What a channel that forbids saving gives in place of a chapter to save. */
private class Forbidden(override val detail: Detail) : SourceFile {
    override val extension: String get() = ""
    override val size: Long get() = 0
    override val mayBeKept: Boolean get() = false
    override suspend fun save(into: Path, onProgress: (done: Long) -> Unit) = throw IOException("This Telegram channel forbids saving")
}

private class TelegramRuntime(private val telegram: Telegram, private val picks: List<TelegramPick>, private val works: TelegramWorks, override val sourceId: String?) : ExtensionRuntime {
    private fun chosen(channel: String?): TelegramPick = picks.chosen(channel)

    override suspend fun search(query: String, cursor: String?): Page<Item> = chosen(sourceId).let { mixed(it, OPENED, query.trim(), cursor) }

    /** One section per kind while the person did not say what the channel holds; else its one list. */
    override suspend fun feeds(): List<FeedSection> = if (chosen(sourceId).content != TelegramContent.AUTOMATIC) emptyList() else TelegramSection.entries.map { FeedSection(it.id, it.title, it.type) }

    override suspend fun feed(cursor: String?, section: String?): Page<Item> {
        val kinds = TelegramSection.entries.firstOrNull { it.id == section }?.kinds ?: OPENED
        return mixed(chosen(sourceId), kinds, "", cursor)
    }

    override suspend fun creator(id: String): Creator {
        val pick = chosen(id)
        val details = reading { telegram.channelPage(pick.id) }
        return Creator(id, pick.title, details.handle?.let { "https://t.me/$it" } ?: link(pick.id), avatar = pictureUrl(pick.id, null), description = details.about.ifBlank { null }, subscribers = details.subscribers?.toLong())
    }

    override suspend fun uploads(creatorId: String, cursor: String?): Page<Item> = mixed(chosen(creatorId), OPENED, "", cursor)

    override suspend fun detail(id: String): Detail {
        val (pick, media) = message(id)
        if (media.kind != TelegramMediaKind.PICTURE) return media.detail(pick)
        return Detail(album(pick, media).chapter(pick) ?: media.toItem(pick), description = media.caption.ifBlank { null })
    }

    override suspend fun hasSeries(): Boolean = picks.any { it.series }

    override suspend fun series(id: String, languages: List<String>?): Series = works.series(id)

    override suspend fun section(seriesId: String, sectionId: String, cursor: String?, languages: List<String>?, seriesRating: ContentRating?): Page<Item> = Page(works.section(seriesId, sectionId))

    override suspend fun hasPages(): Boolean = picks.any { it.content == TelegramContent.COMICS }

    override suspend fun pages(itemId: String): Pages {
        val (pick, media) = message(itemId)
        if (media.kind != TelegramMediaKind.PICTURE) throw PagesUnsupported(TELEGRAM_SOURCE)
        return Pages(album(pick, media).pages.map { PageImage(pictureUrl(it.channel, it.message, whole = true)) })
    }

    private suspend fun album(pick: TelegramPick, media: TelegramMedia) = reading { telegram.album(pick.id, media.message) }

    suspend fun play(id: String, playback: TelegramPlayback): ResolvedMedia {
        val (pick, media) = message(id)
        val type = media.typeIn(pick.content)
        if (media.files.isEmpty() || type !in PLAYED) throw IOException("Nothing in this Telegram message can be played")
        return playback.open(media, media.detail(pick), sound = type != ContentType.VIDEO)
    }

    /** Null for what nothing in the app opens as one file. */
    suspend fun file(id: String, height: Int?, audioOnly: Boolean, files: TelegramFiles): SourceFile? {
        val (pick, media) = message(id)
        val type = media.typeIn(pick.content)
        // why: an album is saved page by page, which asks nothing of its channel
        if (media.kind == TelegramMediaKind.PICTURE) return if (media.canBeSaved) null else Forbidden(media.detail(pick))
        if (type == null) return null
        val file = media.fileFor(height, audioOnly) ?: return null
        val extension = media.extension.takeIf { file.id == TELEGRAM_SENT_FILE && it in OPENED_FILES } ?: when (type) {
            ContentType.VIDEO -> "mp4"
            ContentType.BOOK -> "epub"
            ContentType.COMIC -> COMIC_ARCHIVE
            else -> if (media.mimeType == "audio/ogg") "ogg" else "mp3"
        }
        return files.saving(media, file, media.detail(pick), extension)
    }

    private suspend fun message(id: String): Pair<TelegramPick, TelegramMedia> {
        val (channel, message) = messageOf(id) ?: throw TelegramGoneException("Not a Telegram message")
        val pick = chosen(channel.toString())
        return pick to (reading { telegram.media(channel, message) } ?: throw TelegramGoneException("This message was deleted from its Telegram channel"))
    }

    /** The newest messages of [kinds] before [cursor], in one list; an album is one entry in a channel of comics. */
    private suspend fun mixed(pick: TelegramPick, kinds: List<TelegramMediaKind>, query: String, cursor: String?): Page<Item> {
        val before = if (cursor == null) null else cursor.toLongOrNull() ?: return Page(emptyList())
        val comics = pick.content == TelegramContent.COMICS
        val page = telegram.albums(pick, if (comics) kinds + TelegramMediaKind.PICTURE else kinds, query, before, oldestFirst = false, PAGE)
        val items = page.albums.flatMap { album ->
            // why: a search finds the one message of an album that has its text, and the chapter is all of them
            val whole = if (comics && query.isNotEmpty() && album.any { it.album != null }) album(pick, album.first()) else album
            // why: a picture on its own is no chapter, and nothing else opens one
            listOfNotNull(whole.chapter(pick)) + album.filter { it.kind != TelegramMediaKind.PICTURE }.sortedByDescending { it.message }.map { it.toItem(pick) }
        }
        return Page(items, page.next)
    }
}

private val TelegramContent.types: Set<ContentType> get() = when (this) {
    TelegramContent.AUTOMATIC -> setOf(ContentType.VIDEO, ContentType.MUSIC, ContentType.AUDIOBOOK, ContentType.BOOK, ContentType.COMIC)
    TelegramContent.VIDEO -> setOf(ContentType.VIDEO)
    TelegramContent.MUSIC -> setOf(ContentType.MUSIC)
    TelegramContent.AUDIOBOOK -> setOf(ContentType.AUDIOBOOK)
    TelegramContent.BOOK -> setOf(ContentType.BOOK)
    TelegramContent.COMICS -> setOf(ContentType.COMIC)
}

/** The item id of a message: its channel and its number, on every device. */
internal fun telegramItemId(channel: Long, message: Long): String = "$channel:$message"

/** The channel and the number of the message that [itemId] stands for; null when it is none. */
internal fun messageOf(itemId: String): Pair<Long, Long>? {
    val parts = itemId.split(':').map { it.toLongOrNull() ?: return null }
    return if (parts.size == 2) parts[0] to parts[1] else null
}

internal fun link(channel: Long) = "https://t.me/c/${-channel - CHANNEL_LINK_OFFSET}"

/** What stands for the small picture of [message], or for the [whole] one, or for the picture of [channel] without one, in an item: the image loader asks [Telegram.picture] for it. */
internal fun pictureUrl(channel: Long, message: Long?, whole: Boolean = false): String = PICTURE_SCHEME + channel + message?.let { "/$it" }.orEmpty() + if (whole) WHOLE else ""

/** Whether [url] is the picture of a Telegram channel or message, which only [Telegram.picture] can load. */
public fun isTelegramPicture(url: String): Boolean = telegramPictureOf(url) != null

/** What a [pictureUrl] stands for. */
internal data class TelegramPicture(val channel: Long, val message: Long?, val whole: Boolean)

/** What [url] stands for, or null when it is no [pictureUrl]. */
internal fun telegramPictureOf(url: String): TelegramPicture? {
    if (!url.startsWith(PICTURE_SCHEME)) return null
    val parts = url.removePrefix(PICTURE_SCHEME).removeSuffix(WHOLE).split('/').map { it.toLongOrNull() ?: return null }
    return if (parts.size in 1..2) TelegramPicture(parts[0], parts.getOrNull(1), url.endsWith(WHOLE)) else null
}

private val TelegramMedia.extension: String get() = fileName.substringAfterLast('.', "").lowercase()

/** As it was sent, or the tallest of at most [height]; the smallest where none is that low, and for its sound alone, which Telegram does not give apart. */
private fun TelegramMedia.fileFor(height: Int?, audioOnly: Boolean): TelegramMediaFile? {
    if (height == null && !audioOnly) return files.firstOrNull()
    val fitting = files.filter { !audioOnly && height != null && (it.height ?: 0) <= height }
    return fitting.maxByOrNull { it.height ?: 0 } ?: files.minByOrNull { it.size }
}

/** What it opens as, or null for a file no player or reader of the app takes. */
private fun TelegramMedia.typeIn(content: TelegramContent): ContentType? {
    val sound = if (content == TelegramContent.AUDIOBOOK || extension == "m4b") ContentType.AUDIOBOOK else ContentType.MUSIC
    return when {
        kind == TelegramMediaKind.PICTURE -> ContentType.COMIC.takeIf { content == TelegramContent.COMICS }
        kind == TelegramMediaKind.VIDEO -> ContentType.VIDEO
        kind == TelegramMediaKind.AUDIO || extension == "m4b" || extension in AUDIO_FILES -> sound
        extension in VIDEO_FILES -> ContentType.VIDEO
        extension in BOOK_FILES || mimeType == "application/epub+zip" -> ContentType.BOOK
        extension == COMIC_ARCHIVE || mimeType == "application/vnd.comicbook+zip" || (extension == "zip" && content == TelegramContent.COMICS) -> ContentType.COMIC
        mimeType.startsWith("video/") -> ContentType.VIDEO
        mimeType.startsWith("audio/") -> sound
        else -> null
    }
}

/** Why nothing opens it: a format the app knows and does not read, else no words, and the app says that it is unavailable. */
private val TelegramMedia.unopenable: String get() = (if (mimeType == "application/pdf") "pdf" else extension).takeIf { it in UNREAD_FILES }?.let(::unreadFormat).orEmpty()

private fun TelegramMedia.detail(pick: TelegramPick) = Detail(toItem(pick), description = caption.ifBlank { null })

internal fun TelegramMedia.toItem(pick: TelegramPick): Item {
    val type = typeIn(pick.content)
    val rating = effectiveRating(null, pick.audience)
    val picture = if (hasPicture) pictureUrl(channel, message) else null
    return Item(
        telegramItemId(channel, message),
        type ?: ContentType.BOOK,
        shownTitle(pick),
        "${link(channel)}/$message",
        pick.creator,
        thumbnail = picture,
        durationSeconds = durationSeconds?.toLong(),
        publishedAtMillis = publishedAtMillis,
        contentRating = if (sensitive) maxOf(rating, effectiveRating(null, Audience.ADULT)) else rating,
        unavailable = if (type == null) unopenable else null,
        entry = entryIn(pick, type),
    )
}

private fun TelegramMedia.shownTitle(pick: TelegramPick): String {
    val said = caption.lineSequence().map { it.trim() }.firstOrNull { line -> line.any { it.isLetterOrDigit() } }?.let { if (it.length > LONG_CAPTION) it.take(LONG_CAPTION).trimEnd() + "…" else it }
    val tagged = listOf(performer, title).filter { it.isNotBlank() }.joinToString(" - ").takeIf { title.isNotBlank() }
    // why: a sound's own tags name it better than what the channel wrote under it
    return (if (kind == TelegramMediaKind.AUDIO) tagged ?: said else said) ?: fileName.ifBlank { "${pick.title} #$message" }
}
