package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.BookContent
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentSort
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.Creator
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.ListeningProgress
import io.gitlab.marcosfariasdev.tyba.extensionapi.LocalizedText
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaybackHint
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Post
import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.TimedComments
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlTarget

public interface ExtensionStore {
    public fun get(key: String): String?
    public fun set(key: String, value: String?)
}

public class MemoryStore : ExtensionStore {
    private val map = mutableMapOf<String, String>()
    override fun get(key: String): String? = map[key]
    override fun set(key: String, value: String?) {
        if (value == null) map.remove(key) else map[key] = value
    }
}

/** The longest `initScript` a `webview.load` takes. */
public const val MAX_WEBVIEW_INIT_SCRIPT_CHARS: Int = 64 * 1024

public const val CALL_TIMEOUT_MILLIS: Long = 30_000

/** Outer call budget of an extension that declares `webview`: a paced wait plus one capped WebView load. */
public const val WEBVIEW_CALL_TIMEOUT_MILLIS: Long = 60_000

/**
 * The calls an extension answers, as the repositories make them (docs/extensions.md): [QuickJsRuntime] answers them with an extension's
 * bundle, and a built-in source with its own class ([BuiltInSources]). [SourceCalls] opens one per call or batch and closes it after. A call
 * that a source leaves out answers that there is none, or throws [ExtensionRejected] where there is no such answer.
 */
public interface ExtensionRuntime : AutoCloseable {
    /** The source every call is made for; null when it has no sources of its own. */
    public val sourceId: String? get() = null

    public suspend fun search(query: String, cursor: String? = null): Page<Item> = notOffered("search")

    /** [section]: a [FeedSection.id] from [feeds]; null for a source without sections. */
    public suspend fun feed(cursor: String? = null, section: String? = null): Page<Item> = notOffered("feed")

    /** The source's feed sections; empty when it has only the one unnamed feed. */
    public suspend fun feeds(): List<FeedSection> = emptyList()

    public suspend fun creator(id: String): Creator = notOffered("creator")
    public suspend fun uploads(creatorId: String, cursor: String? = null): Page<Item> = notOffered("uploads")

    /** [tab]: [CreatorTab.SHORTS] or [CreatorTab.LIVE]. */
    public suspend fun tabItems(creatorId: String, tab: CreatorTab, cursor: String? = null): Page<Item> = notOffered("tabItems")
    public suspend fun playlists(creatorId: String, cursor: String? = null): Page<PlaylistRef> = notOffered("playlists")
    public suspend fun posts(creatorId: String, cursor: String? = null): Page<Post> = notOffered("posts")
    public suspend fun playlist(playlistId: String, cursor: String? = null): Page<Item> = notOffered("playlist")

    /** The playlist behind [url]; null when it is not this source's. */
    public suspend fun resolvePlaylist(url: String): PlaylistRef? = null

    /** What [url] points at; null when it is not this source's. */
    public suspend fun resolveUrl(url: String): UrlTarget? = null

    /** What a `@handle` mention points at; null when it is not this source's. */
    public suspend fun resolveHandle(handle: String): UrlTarget? = null

    public suspend fun hasComments(): Boolean = false

    /** The orders [comments] takes; empty for a source with the one order. */
    public fun commentSorts(): List<CommentSort> = emptyList()
    public suspend fun comments(id: String, cursor: String? = null, sort: CommentSort? = null): Page<Comment>? = null

    public suspend fun suggestions(query: String): List<String> = emptyList()

    public suspend fun hasSeries(): Boolean = false

    /** [languages]: the reading languages for this work (docs/library.md); null keeps the user's. */
    public suspend fun series(id: String, languages: List<String>? = null): Series = notOffered("series")

    /** [seriesRating] supplies the rating for unrated entries in the section. */
    public suspend fun section(
        seriesId: String,
        sectionId: String,
        cursor: String? = null,
        languages: List<String>? = null,
        seriesRating: ContentRating? = null,
    ): Page<Item> = notOffered("section")

    public suspend fun hasTagged(): Boolean = false

    /** The works the source lists under tag [tagId], a page at a time. */
    public suspend fun tagged(tagId: String, cursor: String? = null): Page<Item> = notOffered("tagged")

    public suspend fun hasPages(): Boolean = false

    /** A chapter's page images in reading order, and the headers to send with each. */
    public suspend fun pages(itemId: String): Pages = notOffered("pages")

    public suspend fun hasBook(): Boolean = false

    /** The entry's text: an EPUB URL or an HTML fragment, exactly one. */
    public suspend fun book(itemId: String): BookContent = notOffered("book")

    public suspend fun hasProgress(): Boolean = false

    /** Where the source last saw the listening of audiobook [itemId]; null when it has no place for it. */
    public suspend fun progress(itemId: String): ListeningProgress? = null

    /** Tells the source where the listening of [itemId] stands: chapter [partId], [positionSeconds] into it, [finished] when it was heard to the end. */
    public suspend fun setProgress(itemId: String, partId: String, positionSeconds: Double, finished: Boolean): Unit = notOffered("setProgress")

    public suspend fun detail(id: String): Detail = notOffered("detail")

    /** [playback]: what the player will do with the answer; null when nothing plays it. */
    public suspend fun streams(id: String, playback: PlaybackHint? = null): Streams = notOffered("streams")
    public suspend fun segments(source: String, itemId: String, url: String): List<Segment> = emptyList()
    public suspend fun timedComments(id: String, fromSeconds: Double): TimedComments = notOffered("timedComments")

    /** The item's text in [language], or null when the source has none. */
    public suspend fun localizedText(itemId: String, language: String): LocalizedText? = null

    /** The series' text in [language], or null when the source has none. */
    public suspend fun localizedSeriesText(seriesId: String, language: String): LocalizedText? = null

    override fun close() {}
}

private fun notOffered(call: String): Nothing = throw ExtensionRejected("The source has no $call")
