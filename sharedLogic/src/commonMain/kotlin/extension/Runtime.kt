package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.QuickJsException
import com.dokar.quickjs.QuickJsInterruptedException
import com.dokar.quickjs.binding.asyncFunction
import com.dokar.quickjs.binding.define
import com.dokar.quickjs.binding.function
import com.fleeksoft.ksoup.Ksoup
import io.gitlab.marcosfariasdev.tyba.extensionapi.BookContent
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ChatBatch
import io.gitlab.marcosfariasdev.tyba.extensionapi.ChatEndpoint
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
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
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
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.normalizedExternalIds
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay
import io.ktor.http.Url
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import okio.FileSystem
import okio.Path
import kotlin.concurrent.Volatile
import kotlin.time.Clock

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

@Serializable
internal data class HtmlNode(val text: String, val html: String, val attrs: Map<String, String>)

internal fun htmlSelect(source: String, css: String): List<HtmlNode> = Ksoup.parse(source).select(css).map { el ->
    HtmlNode(el.text(), el.outerHtml(), el.attributes().associate { it.key to it.value })
}

private val PRELUDE = """
(() => {
  const h = globalThis.__host;
  delete globalThis.__host;
  const http = Object.freeze({
    async fetch(url, opts = {}) {
      const req = { url: String(url), method: opts.method ?? "GET", headers: opts.headers ?? {}, body: opts.body ?? null };
      if (opts.binary === true) req.binary = true;
      if (typeof opts.timeoutMillis === "number") req.timeoutMillis = Math.trunc(opts.timeoutMillis);
      return JSON.parse(h.takeResponse(await h.fetch(JSON.stringify(req))));
    },
    get(url, opts = {}) { return http.fetch(url, { ...opts, method: "GET" }); },
  });
  const html = Object.freeze({ select: (source, css) => JSON.parse(h.select(String(source), String(css))) });
  const store = Object.freeze({
    get: (k) => h.storeGet(String(k)) ?? null,
    set: (k, v) => { h.storeSet(String(k), v == null ? null : String(v)); },
  });
  const grants = Object.freeze({ domains: Object.freeze(JSON.parse(h.grants())) });
  const picked = Object.freeze(JSON.parse(h.settings()));
  const settings = Object.freeze({ get: (k) => picked[String(k)] ?? null });
  Object.defineProperties(globalThis, {
    http: { value: http }, html: { value: html }, store: { value: store }, grants: { value: grants }, settings: { value: settings },
    contentLanguage: { value: String(h.contentLanguage()) },
    keptLanguages: { value: Object.freeze(JSON.parse(h.keptLanguages())) },
    // why: set per call, as only streams has one
    // why: configurable, so a bundle that declares a playback of its own at the top level still loads
    playback: { get: () => JSON.parse(h.playback()), configurable: true },
    // why: a refresh runs every followed series of a source through one runtime, so the list has to be read per call
    readingLanguages: { get: () => Object.freeze(JSON.parse(h.readingLanguages())) },
    contentRatings: { value: Object.freeze(JSON.parse(h.contentRatings())) },
  });
  if (h.hasWebView()) {
    const webview = Object.freeze({
      async load(url, opts = {}) {
        const o = opts ?? {};
        const req = {
          url: String(url),
          headers: o.headers ?? {},
          waitForSelector: o.waitForSelector ?? null,
          script: o.script ?? null,
          intercept: Array.isArray(o.intercept) ? o.intercept.map(String) : [],
          timeoutMillis: typeof o.timeoutMillis === "number" ? Math.trunc(o.timeoutMillis) : null,
          captureResponseBody: o.captureResponseBody === true,
          initScript: typeof o.initScript === "string" ? o.initScript : null,
        };
        return JSON.parse(h.takeResponse(await h.webViewLoad(JSON.stringify(req))));
      },
      cookies: (url) => JSON.parse(h.webViewCookies(String(url))),
      userAgent: () => h.webViewUserAgent() ?? null,
      clearCookies: () => { h.webViewClearCookies(); },
    });
    Object.defineProperty(globalThis, "webview", { value: webview });
  }
  globalThis.__tybaCall = async (fn, args) => {
    const ext = globalThis.extension;
    if (!ext || typeof ext[fn] !== "function") throw new Error("extension does not implement " + fn);
    // why: QuickJS rejects an async call that ran out of memory with null, which would reach Kotlin with no message
    // why: a call with no result (setProgress) resolves undefined, which JSON.stringify would pass on as no string at all
    try { return JSON.stringify((await ext[fn](...args)) ?? null); } catch (e) { throw e === null ? new Error("$QUICKJS_OUT_OF_MEMORY") : e; }
  };
})();
"""

private const val MEMORY_LIMIT = 64L * 1024 * 1024

/** The longest `initScript` a `webview.load` takes. */
public const val MAX_WEBVIEW_INIT_SCRIPT_CHARS: Int = 64 * 1024

// why: a WebView page lands in QuickJS whole; cap it well under MEMORY_LIMIT so one large page cannot exhaust the runtime
private const val MAX_WEBVIEW_HTML_CHARS = 8 * 1024 * 1024

private const val QUICKJS_OUT_OF_MEMORY = "out of memory"

// why: quickjs-kt 1.0.18 never frees the value an asyncFunction resolves with, so a runtime that fetched 1 MB pages ran out of its
// MEMORY_LIMIT after ~50 calls (a refresh reuses one runtime per source, #50). The async call resolves with a short key and the
// body crosses through a plain function, whose result is freed.
private class PendingResponses {
    private val bodies = HashMap<String, String>()
    private val lock = newLock()
    private var next = 0L

    fun put(body: String): String = lock.withLock { (next++).toString().also { bodies[it] = body } }

    fun take(key: String): String = lock.withLock { checkNotNull(bodies.remove(key)) { "no response $key" } }
}

// why: quickjs-kt 1.0.18 counts its open engines without a lock and drops the references they all use when it counts none, so engines
// that opened or closed at the same moment could take them from one still running, whose call then failed; upstream stopped counting by 1.1.4
private val engines = newLock()

private fun QuickJs.shut() = engines.withLock { close() }

public const val CALL_TIMEOUT_MILLIS: Long = 30_000

/** Outer call budget of an extension that declares `webview`: a paced wait plus one capped WebView load. */
public const val WEBVIEW_CALL_TIMEOUT_MILLIS: Long = 60_000

// why: the JS awaits between host calls, so two calls at once on one runtime would see each other's override; the per-work calls run
// alone today (callSource opens a runtime per call and a refresh runs its items in order)
internal class CallLanguages(val default: List<String>) {
    @Volatile var current: List<String>? = null
    fun now(): List<String> = current ?: default
}

// why: one call at a time runs on a runtime, as for [CallLanguages]
internal class CallPlayback {
    @Volatile var current: PlaybackHint? = null

    fun now(): String = current?.let { hintJson.encodeToString(it) } ?: "null"
}

// why: a script reads every field, so one left at its default is written too
private val hintJson = Json { encodeDefaults = true }

internal class HostFailures {
    @Volatile private var last: Throwable? = null

    /** The failure of the last host call when nothing answered it ([isNoAnswer]): the script sees only its text, and may put its own in place of it. */
    @Volatile var noAnswer: Throwable? = null
        private set

    fun clear() {
        last = null
        noAnswer = null
    }

    inline fun <T> tracked(block: () -> T): T = runCatchingExceptions(block).onFailure {
        last = it.takeIf { diagnoseSourceError(it) != SourceErrorKind.OTHER }
        noAnswer = it.takeIf(Throwable::isNoAnswer)
    }.onSuccess {
        noAnswer = null
    }.getOrThrow()

    fun originalFor(e: QuickJsException): Throwable? {
        val original = last ?: return null
        val expected = original.message?.lineSequence()?.firstOrNull() ?: return null
        // why: on Kotlin/Native the engine puts the whole stack trace in the message, whose first line starts with the exception's class
        return original.takeIf { quickJsMessageLine(e).let { it == expected || it == original.toString().lineSequence().first() } }
    }

    private fun quickJsMessageLine(e: QuickJsException): String? {
        var line = e.message?.lineSequence()?.firstOrNull() ?: return null
        while (true) {
            val prefix = listOf("JS Error: ", "Error: ").firstOrNull { line.startsWith(it) } ?: return line
            line = line.removePrefix(prefix)
        }
    }
}

/** An extension in its own QuickJS engine (docs/extensions.md): each call is a function of its bundle, whose answer goes through the host's rules. */
public class QuickJsRuntime internal constructor(
    public val manifest: Manifest,
    initial: QuickJs,
    // why: a call that timed out may still be pending in its QuickJS context, so the next call gets a context rebuilt from the same bundle
    private val fresh: suspend () -> QuickJs,
    private val dispatcher: CoroutineDispatcher,
    private val callTimeoutMillis: Long,
    public val allowedDomains: List<String>,
    /** The source every call is made for (API 1.14.0); null when the manifest has no `sources`. */
    override val sourceId: String? = null,
    private val images: ImagePrefs = ImagePrefs(),
    private val filter: ContentFilter = ContentFilter(),
    private val languages: CallLanguages = CallLanguages(filter.readingLanguages),
    private val playback: CallPlayback = CallPlayback(),
    private val hostFailures: HostFailures = HostFailures(),
) : ExtensionRuntime {
    @Volatile private var js: QuickJs = initial

    /**
     * Host text picking for [SourceCalls] (ADR 0026): the raw items before choosing, seeded first by the host.
     * Every runtime method that returns [Item], directly or inside a [Page] or [Post], must pass through [pickPage].
     */
    internal var onItems: (suspend (List<Item>) -> List<Item>)? = null

    /**
     * Host text picking for [SourceCalls] (ADR 0026): the raw detail before choosing, seeded first by the host.
     * Every runtime method that returns [Detail] must pass through [pickDetail].
     */
    internal var onDetail: (suspend (Detail) -> Detail)? = null

    /**
     * Host text picking for [SourceCalls] (ADR 0026): the raw series header before choosing, seeded first by the host.
     * Every runtime method that returns [Series] must pass through [pickSeries].
     */
    internal var onSeries: (suspend (Series) -> Series)? = null

    private suspend fun pickPage(page: Page<Item>): Page<Item> {
        val pick = onItems ?: return page
        if (page.items.isEmpty()) return page
        return page.copy(items = pick(page.items))
    }

    private suspend fun pickPosts(page: Page<Post>): Page<Post> = onItems?.let { page.pickVideos(it) } ?: page

    private suspend fun pickDetail(detail: Detail): Detail = onDetail?.invoke(detail) ?: detail

    private suspend fun pickSeries(series: Series): Series = onSeries?.invoke(series) ?: series

    override suspend fun search(query: String, cursor: String?): Page<Item> = pickPage(call("search", JsonPrimitive(query), cursor.js()))

    /** [section]: a [FeedSection.id] from [feeds]; null for an extension without sections (1.0-1.4), which ignores it. */
    override suspend fun feed(cursor: String?, section: String?): Page<Item> = pickPage(call("feed", cursor.js(), section.js()))

    /** The extension's feed sections; empty when it predates API 1.5.0 and has only the one unnamed feed. */
    override suspend fun feeds(): List<FeedSection> = if (implements("feeds")) call("feeds") else emptyList()

    private suspend fun implements(fn: String): Boolean = withContext(dispatcher) {
        try {
            js.evaluate<Boolean>("typeof globalThis.extension?.[${lenientJson.encodeToString(fn)}] === \"function\"", "has.js")
        } catch (e: QuickJsInterruptedException) {
            throw ExtensionTimedOut("${manifest.id}.$fn timed out")
        }
    }
    override suspend fun creator(id: String): Creator = call<Creator>("creator", JsonPrimitive(id)).let { it.copy(externalIds = it.externalIds.normalizedExternalIds()) }
    override suspend fun uploads(creatorId: String, cursor: String?): Page<Item> = pickPage(call("uploads", JsonPrimitive(creatorId), cursor.js()))
    override suspend fun tabItems(creatorId: String, tab: CreatorTab, cursor: String?): Page<Item> {
        require(tab == CreatorTab.SHORTS || tab == CreatorTab.LIVE) { "tabItems: $tab is not a paged item tab" }
        return pickPage(call("tabItems", JsonPrimitive(creatorId), lenientJson.encodeToJsonElement(CreatorTab.serializer(), tab), cursor.js()))
    }
    override suspend fun playlists(creatorId: String, cursor: String?): Page<PlaylistRef> = call("playlists", JsonPrimitive(creatorId), cursor.js())
    override suspend fun playlist(playlistId: String, cursor: String?): Page<Item> = pickPage(call("playlist", JsonPrimitive(playlistId), cursor.js()))

    // why: extensions before API 1.10.0 lack resolvePlaylist; calling it would be a JS error, not "not mine"
    override suspend fun resolvePlaylist(url: String): PlaylistRef? = if (implements("resolvePlaylist")) call("resolvePlaylist", JsonPrimitive(url)) else null

    // why: extensions before API 1.17.0 lack resolveUrl; they claim no link
    override suspend fun resolveUrl(url: String): UrlTarget? = if (implements("resolveUrl")) call("resolveUrl", JsonPrimitive(url)) else null

    // why: extensions before API 1.36.0 lack resolveHandle (docs/library.md); tapping a @handle falls back to Browse search
    override suspend fun resolveHandle(handle: String): UrlTarget? = if (implements("resolveHandle")) call("resolveHandle", JsonPrimitive(handle)) else null

    // why: extensions before API 1.18.0 lack comments; their items have none
    override suspend fun hasComments(): Boolean = implements("comments")

    /** The orders this source's `comments` takes (API 1.21.0); empty for an older extension, which has the one order. */
    override fun commentSorts(): List<CommentSort> = manifest.commentSortsOf(sourceId)

    // why: the sort is passed only when the manifest lists orders, so an older `comments(id, cursor, source)` still finds the source in third place
    override suspend fun comments(id: String, cursor: String?, sort: CommentSort?): Page<Comment>? = if (!implements("comments")) {
        null
    } else if (commentSorts().isEmpty()) {
        call("comments", JsonPrimitive(id), cursor.js())
    } else {
        call("comments", JsonPrimitive(id), cursor.js(), sort?.id.js())
    }

    // why: extensions before API 1.20.0 lack suggestions; they offer none
    override suspend fun suggestions(query: String): List<String> = if (implements("suggestions")) call("suggestions", JsonPrimitive(query)) else emptyList()

    // why: extensions before API 1.24.0 lack series; their sources have none. A 1.24.0 bundle exports `season` where 1.25.0 says `section`
    override suspend fun hasSeries(): Boolean = implements("series")

    /** [languages]: the reading languages for this work (docs/library.md); null keeps the runtime's. */
    override suspend fun series(id: String, languages: List<String>?): Series = pickSeries(call<Series>("series", JsonPrimitive(id), languages = languages).let { it.copy(externalIds = it.externalIds.normalizedExternalIds()) })

    /** [seriesRating] supplies the rating for unrated entries in the section. */
    override suspend fun section(
        seriesId: String,
        sectionId: String,
        cursor: String?,
        languages: List<String>?,
        seriesRating: ContentRating?,
    ): Page<Item> = pickPage(
        call(
            if (implements("section")) "section" else "season",
            JsonPrimitive(seriesId),
            JsonPrimitive(sectionId),
            cursor.js(),
            languages = languages,
            seriesRating = seriesRating,
        ),
    )

    // why: extensions before API 1.30.0 lack tagged; their tags open nothing
    override suspend fun hasTagged(): Boolean = implements("tagged")

    /** The works the source lists under tag [tagId] (API 1.30.0), a page at a time. */
    override suspend fun tagged(tagId: String, cursor: String?): Page<Item> = pickPage(call("tagged", JsonPrimitive(tagId), cursor.js()))

    // why: extensions before API 1.26.0 lack pages; their items have no page images
    override suspend fun hasPages(): Boolean = implements("pages")

    /** A chapter's page images in reading order, and the headers to send with each (API 1.26.0). */
    override suspend fun pages(itemId: String): Pages = call("pages", JsonPrimitive(itemId))

    override suspend fun hasBook(): Boolean = implements("book")

    /** The entry's text (API 1.34.0): an EPUB URL or an HTML fragment, exactly one; anything else is refused. */
    override suspend fun book(itemId: String): BookContent = call<BookContent>("book", JsonPrimitive(itemId)).also {
        if ((it.epub == null) == (it.html == null)) throw ExtensionRejected("${manifest.id}.book: return exactly one of epub or html")
        val epub = it.epub
        if (epub != null && !epub.startsWith("https://") && !epub.startsWith("http://")) throw ExtensionRejected("${manifest.id}.book: epub is not an http(s) URL")
    }

    override suspend fun hasProgress(): Boolean = Capability.PROGRESS in manifest.capabilitiesOf(sourceId) &&
        implements("progress") && implements("setProgress")

    /** Where the source last saw the listening of audiobook [itemId] (API 1.35.0); null when it has no place for it. */
    override suspend fun progress(itemId: String): ListeningProgress? = call("progress", JsonPrimitive(itemId))

    /** Tells the source where the listening of [itemId] stands (API 1.35.0): chapter [partId], [positionSeconds] into it, [finished] when it was heard to the end. */
    override suspend fun setProgress(itemId: String, partId: String, positionSeconds: Double, finished: Boolean) {
        call<JsonElement>("setProgress", JsonPrimitive(itemId), JsonPrimitive(partId), JsonPrimitive(positionSeconds), JsonPrimitive(finished))
    }

    override suspend fun posts(creatorId: String, cursor: String?): Page<Post> = pickPosts(call("posts", JsonPrimitive(creatorId), cursor.js()))
    override suspend fun detail(id: String): Detail = pickDetail(call("detail", JsonPrimitive(id)))

    override suspend fun streams(id: String, playback: PlaybackHint?): Streams {
        this.playback.current = playback
        return try {
            call("streams", JsonPrimitive(id))
        } finally {
            this.playback.current = null
        }
    }
    override suspend fun segments(source: String, itemId: String, url: String): List<Segment> = call("segments", JsonPrimitive(source), JsonPrimitive(itemId), JsonPrimitive(url))

    /** Whether the bundle has `localizedText` (API 2.1.0). */
    public suspend fun hasLocalizedText(): Boolean = implements("localizedText")

    /** The item's text in [language] (API 2.1.0), or null when the bundle offers no such translation or no `localizedText`. */
    override suspend fun localizedText(itemId: String, language: String): LocalizedText? = if (hasLocalizedText()) call<LocalizedText?>("localizedText", JsonPrimitive(itemId), JsonPrimitive(language)) else null

    /** Whether the bundle has `localizedSeriesText` (API 2.2.0). */
    public suspend fun hasLocalizedSeriesText(): Boolean = implements("localizedSeriesText")

    /** The series' text in [language] (API 2.2.0), or null when the bundle offers no such translation or no `localizedSeriesText`. */
    override suspend fun localizedSeriesText(seriesId: String, language: String): LocalizedText? = if (hasLocalizedSeriesText()) call<LocalizedText?>("localizedSeriesText", JsonPrimitive(seriesId), JsonPrimitive(language)) else null

    public suspend fun chat(id: String): ChatEndpoint {
        val ep = call<ChatEndpoint>("chat", JsonPrimitive(id))
        if (ep.unavailable != null) return ep
        val raw = ep.url ?: throw ChatUrlRejected("${manifest.id}.chat: no url")
        val url = runCatching { Url(raw) }.getOrNull()
        if (url == null || !isAllowedChatUrl(url, allowedDomains)) throw ChatUrlRejected("${manifest.id}.chat: socket not allowed: $raw")
        // why: re-serialized from the parse we checked, like AllowlistedHttp
        return ep.copy(url = url.toString())
    }

    public suspend fun chatParse(frames: List<String>): ChatBatch = call("chatParse", lenientJson.encodeToJsonElement(frames))

    override suspend fun timedComments(id: String, fromSeconds: Double): TimedComments = call("timedComments", JsonPrimitive(id), JsonPrimitive(fromSeconds))

    private fun String?.js(): JsonElement = this?.let(::JsonPrimitive) ?: JsonNull

    private suspend inline fun <reified T> call(fn: String, vararg args: JsonElement, languages: List<String>? = null, seriesRating: ContentRating? = null): T {
        // why: with sources the source id is the last argument of every call, after the call's own (optional ones as null)
        val argv = lenientJson.encodeToString(args.toList() + listOfNotNull(sourceId?.let(::JsonPrimitive)))
        // why: runs on the runtime's dispatcher so the timeout uses real time, also under runTest's virtual clock
        val out = withContext(dispatcher) {
            hostFailures.clear()
            try {
                withTimeoutOrNull(callTimeoutMillis) {
                    try {
                        this@QuickJsRuntime.languages.current = languages
                        js.evaluate<String>("await __tybaCall(${lenientJson.encodeToString(fn)}, $argv)", "call.js")
                    } catch (e: QuickJsInterruptedException) {
                        // why: a synchronous loop never suspends, so withTimeoutOrNull cannot end it; the engine's own deadline does
                        null
                    } catch (e: QuickJsException) {
                        hostFailures.originalFor(e)?.let { throw it }
                        hostFailures.noAnswer?.let(e::addSuppressed)
                        if (e.message?.contains(QUICKJS_OUT_OF_MEMORY) == true) throw ExtensionRejected("${manifest.id}.$fn ran out of memory")
                        throw e
                    } finally {
                        this@QuickJsRuntime.languages.current = null
                    }
                } ?: run {
                    replaceContext()
                    null
                }
            } finally {
                hostFailures.clear()
            }
        } ?: throw ExtensionTimedOut("${manifest.id}.$fn timed out")
        return runCatching {
            val result = lenientJson.parseToJsonElement(out).withPickedImages(images)
            val rated = if (seriesRating == null) result else result.withRatingDefault(seriesRating)
            val contentFilter = if (languages == null) filter else filter.copy(readingLanguages = languages)
            lenientJson.decodeFromJsonElement<T>(rated.filteredBy(contentFilter))
        }.getOrElse { throw ExtensionRejected("${manifest.id}.$fn returned bad data: ${it.message}") }
    }

    private suspend fun replaceContext() {
        val old = js
        js = fresh()
        old.shut()
    }

    override fun close() {
        js.shut()
    }
}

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

    public companion object {
        public suspend fun load(
            ext: VerifiedExtension,
            http: HttpFetcher,
            store: ExtensionStore,
            grantedDomains: List<String> = emptyList(),
            settings: Map<String, String> = emptyMap(),
            dispatcher: CoroutineDispatcher = Dispatchers.Default,
            callTimeoutMillis: Long? = null,
            sourceId: String? = null,
            images: ImagePrefs = ImagePrefs(),
            contentLanguage: String = "en",
            filter: ContentFilter = ContentFilter(),
            webView: WebViewBackend? = null,
            webViewSession: WebViewSessionStore? = null,
            webViewStorageDir: Path? = null,
            clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
            keptLanguages: List<String> = emptyList(),
            webViewProxies: WebViewProxies? = null,
            pacers: Pacers = Pacers(),
            rateLimit: RateLimit = RateLimit.Auto,
            sourceRelay: SourceRelay? = null,
            usage: ExtensionUsageRecorder? = null,
        ): QuickJsRuntime {
            val sources = ext.manifest.sources
            val source = when {
                sources.isEmpty() -> null
                sourceId == null -> ext.manifest.defaultSource()
                sources.any { it.id == sourceId } -> sourceId
                else -> throw ExtensionRejected("${ext.manifest.id}: unknown source $sourceId")
            }
            val grants = usableGrants(ext.manifest, grantedDomains)
            val declared = ext.manifest.settings.map { it.key }.toSet()
            val defaults = ext.manifest.settings.mapNotNull { s -> s.default?.let { s.key to it } }.toMap()
            val picked = normalizedSettings(ext.manifest, defaults + settings.filterKeys { it in declared })
            val server = serverGrants(ext.manifest, picked)
            val allowed = ext.manifest.domains + grants + server.domains
            val hasWebView = Capability.WEBVIEW in ext.manifest.capabilities
            val timeoutMillis = callTimeoutMillis ?: if (hasWebView) WEBVIEW_CALL_TIMEOUT_MILLIS else CALL_TIMEOUT_MILLIS
            val policy = WebViewPolicy(ext.manifest.id, allowed, server.exact)
            val session = webViewSession ?: MemoryWebViewSessionStore()
            val sessionHttp = if (hasWebView) CookieJarHttp(policy, session, http, clock) else http
            val guarded = AllowlistedHttp(allowed, server.exact, sessionHttp)
            val storageDir = webViewStorageDir ?: FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-webview" / sanitizedExtensionStorageName(ext.manifest.id)
            val languages = CallLanguages(filter.readingLanguages)
            val playback = CallPlayback()
            val hostFailures = HostFailures()
            val build: suspend () -> QuickJs = {
                newContext(
                    ext, guarded, store, grants, picked, contentLanguage, lenientJson.encodeToString(keptLanguages), filter, languages, playback, dispatcher, timeoutMillis,
                    hasWebView, policy, webView, webViewProxies, session, storageDir, clock, pacers, rateLimit, sourceRelay, hostFailures, usage,
                )
            }
            return QuickJsRuntime(ext.manifest, build(), build, dispatcher, timeoutMillis, allowed, source, images, filter, languages, playback, hostFailures)
        }

        private suspend fun newContext(
            ext: VerifiedExtension,
            guarded: AllowlistedHttp,
            store: ExtensionStore,
            grants: List<String>,
            picked: Map<String, String>,
            contentLanguage: String,
            keptLanguagesJson: String,
            filter: ContentFilter,
            languages: CallLanguages,
            playback: CallPlayback,
            dispatcher: CoroutineDispatcher,
            callTimeoutMillis: Long,
            hasWebView: Boolean,
            policy: WebViewPolicy,
            webView: WebViewBackend?,
            webViewProxies: WebViewProxies?,
            session: WebViewSessionStore,
            storageDir: Path,
            clock: () -> Long,
            pacers: Pacers,
            rateLimit: RateLimit,
            sourceRelay: SourceRelay?,
            hostFailures: HostFailures,
            usage: ExtensionUsageRecorder?,
        ): QuickJs {
            val js = engines.withLock { QuickJs.create(dispatcher) }
            val responses = PendingResponses()
            var loaded = false
            try {
                js.memoryLimit = MEMORY_LIMIT
                js.evaluationTimeoutMillis = callTimeoutMillis
                js.define("__host") {
                    asyncFunction("fetch") { args ->
                        hostFailures.tracked {
                            val response = guarded.fetch(lenientJson.decodeFromString<HttpRequest>(args[0] as String))
                            ChallengeDetector.detect(ext.manifest.id, response)?.let {
                                pacers.challenged(ext.manifest.id, it.kind, it.url)
                                throw it
                            }
                            if (response.status < 400) pacers.challenged(ext.manifest.id, null)
                            responses.put(lenientJson.encodeToString(response))
                        }
                    }
                    function("takeResponse") { args -> responses.take(args[0] as String) }
                    function("select") { args -> lenientJson.encodeToString(htmlSelect(args[0] as String, args[1] as String)) }
                    function("grants") { lenientJson.encodeToString(grants) }
                    function("settings") { lenientJson.encodeToString(picked) }
                    function("contentLanguage") { contentLanguage }
                    function("keptLanguages") { keptLanguagesJson }
                    function("readingLanguages") { lenientJson.encodeToString(languages.now()) }
                    function("playback") { playback.now() }
                    function("contentRatings") { lenientJson.encodeToString(filter.maxRating.andBelow().map { it.name.lowercase() }) }
                    function("storeGet") { args -> store.get(args[0] as String) }
                    function("storeSet") { args -> store.set(args[0] as String, args[1] as String?) }
                    function("hasWebView") { hasWebView }
                    asyncFunction("webViewLoad") { args ->
                        hostFailures.tracked {
                            if (!hasWebView) throw ExtensionRejected("${ext.manifest.id} does not declare webview capability")
                            val backend = webView?.takeIf { it.available } ?: throw ExtensionRejected("No WebView engine is available on this device")
                            // why: a backend without proxies is a wiring bug of the caller, not a device without a WebView engine
                            val proxies = checkNotNull(webViewProxies) { "The extension runtime was loaded with a WebView backend but no WebView proxies" }
                            val rawReq = lenientJson.decodeFromString<WebViewRequest>(args[0] as String)
                            if ((rawReq.initScript?.length ?: 0) > MAX_WEBVIEW_INIT_SCRIPT_CHARS) throw ExtensionRejected("initScript is over $MAX_WEBVIEW_INIT_SCRIPT_CHARS characters")
                            val canonicalUrl = policy.canonicalAllowedUrl(rawReq.url)
                            val host = Url(canonicalUrl).host.lowercase()
                            val loadCap = minOf(callTimeoutMillis, CALL_TIMEOUT_MILLIS)
                            val cappedTimeout = (rawReq.timeoutMillis ?: loadCap).coerceIn(1L, loadCap)
                            val normalizedReq = rawReq.copy(
                                url = canonicalUrl,
                                headers = sanitizeWebViewRequestHeaders(rawReq.headers),
                                timeoutMillis = cappedTimeout,
                            )
                            val outcome = pacers.extensionLock(ext.manifest.id).withLock {
                                val relay = sourceRelay?.proxyFor(ext.manifest.id)
                                if (rateLimit != RateLimit.Off) pacers.of(ext.manifest.id, host, relay?.deviceId).acquire(rateLimit, host)
                                val snap = session.snapshot()
                                val loaded = withTimeoutOrNull(cappedTimeout) {
                                    proxies.open(policy, relay).use { proxy ->
                                        usage?.record(ext.manifest.id, host, normalizedReq.uses())
                                        backend.loadHeadless(policy, proxy, normalizedReq, snap.cookies, storageDir)
                                    }
                                } ?: throw ExtensionTimedOut("${ext.manifest.id}.webViewLoad timed out")
                                val filteredCookies = loaded.cookies.filter(policy::isCookieAllowed)
                                val ua = loaded.userAgent?.takeIf { it.isNotBlank() } ?: snap.userAgent
                                session.replace(filteredCookies, ua)
                                WebViewLoadOutcome(loaded.result, filteredCookies, ua)
                            }
                            val filteredResult = outcome.result.copy(
                                url = runCatching { policy.canonicalAllowedUrl(outcome.result.url) }.getOrDefault(canonicalUrl),
                                html = outcome.result.html.take(MAX_WEBVIEW_HTML_CHARS),
                                intercepted = boundedInterceptedRequests(
                                    outcome.result.intercepted,
                                    policy,
                                    normalizedReq.intercept,
                                    normalizedReq.captureResponseBody,
                                ),
                                userAgent = outcome.userAgent,
                            )
                            ChallengeDetector.detectPage(ext.manifest.id, filteredResult.url, filteredResult.html)?.let {
                                pacers.challenged(ext.manifest.id, it.kind, it.url)
                                throw it
                            }
                            // why: only a check is looked for on a load, so only a noted one is answered by it
                            if (pacers.challenge(ext.manifest.id) == ChallengeKind.VERIFY) pacers.challenged(ext.manifest.id, null)
                            responses.put(lenientJson.encodeToString(filteredResult))
                        }
                    }
                    function("webViewCookies") { args ->
                        hostFailures.tracked {
                            if (!hasWebView) throw ExtensionRejected("${ext.manifest.id} does not declare webview capability")
                            val url = Url(policy.canonicalAllowedUrl(args[0] as String))
                            val now = clock()
                            val matching = session.snapshot().cookies.filter { policy.isCookieAllowed(it) && cookieMatchesUrl(it, url, now) }
                            lenientJson.encodeToString(matching)
                        }
                    }
                    function("webViewUserAgent") { if (!hasWebView) null else session.snapshot().userAgent }
                    function("webViewClearCookies") { if (hasWebView) session.clear() }
                }
                js.evaluate<Any?>(PRELUDE, "prelude.js")
                try {
                    js.evaluate<Any?>(ext.code, "${ext.manifest.id}.js")
                } catch (e: QuickJsInterruptedException) {
                    throw ExtensionRejected("${ext.manifest.id}: load timed out")
                }
                loaded = true
                return js
            } finally {
                // why: a script that fails to load, or a load that is cancelled, leaves no engine open
                if (!loaded) js.shut()
            }
        }
    }
}

/** What a load of this request uses of the hidden browser. */
private fun WebViewRequest.uses(): Set<ExtensionUse> = buildSet {
    add(ExtensionUse.HIDDEN_PAGE)
    if (!initScript.isNullOrBlank()) add(ExtensionUse.INIT_SCRIPT)
    if (intercept.isNotEmpty()) {
        add(ExtensionUse.INTERCEPT)
        // why: bodies are captured only of the requests a pattern matches
        if (captureResponseBody) add(ExtensionUse.RESPONSE_BODY)
    }
}

private fun notOffered(call: String): Nothing = throw ExtensionRejected("The source has no $call")
