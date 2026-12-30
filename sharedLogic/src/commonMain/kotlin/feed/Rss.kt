package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.parser.Parser
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.followRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.readCapped
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.encodeTranscripts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.parseFeedDateMillis
import io.ktor.client.HttpClient
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import okio.ByteString.Companion.toByteString

private const val MAX_FEED_BYTES = 8L * 1024 * 1024

public data class ParsedFeed(val title: String, val link: String?, val image: String?, val items: List<FeedItem>)

private fun Element.kids(name: String): List<Element> = children().filter { it.tagName().equals(name, ignoreCase = true) }
private fun Element.kid(name: String): Element? = kids(name).firstOrNull()
private fun Element.at(name: String): String? = attributes().firstOrNull { it.key.equals(name, true) }?.value?.takeIf { it.isNotBlank() }
private fun Element.txt(name: String): String? = kid(name)?.text()?.trim()?.takeIf { it.isNotEmpty() }

private val zones = mapOf(
    "EST" to "-0500", "EDT" to "-0400", "CST" to "-0600", "CDT" to "-0500",
    "MST" to "-0700", "MDT" to "-0600", "PST" to "-0800", "PDT" to "-0700", "UT" to "+0000",
)

private fun parseDate(s: String?, now: Long): Long? {
    val v = s?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val rfc = zones.entries.fold(v) { acc, (z, off) -> if (acc.endsWith(" $z")) acc.removeSuffix(z) + off else acc }
    // why: a future date would sort first forever and push the next check out
    return parseFeedDateMillis(v, rfc, zones)?.coerceAtMost(now)
}

private fun parseDuration(s: String?): Long? {
    val parts = s?.trim()?.split(':')?.map { it.trim().toLongOrNull() ?: return null } ?: return null
    if (parts.isEmpty() || parts.size > 3) return null
    return parts.fold(0L) { acc, p -> acc * 60 + p }
}

/** The id of an entry of the feed at [feedUrl]: by its [guid], or the first of the others it has; null when it has none. */
internal fun rssItemId(feedUrl: String, guid: String?, enclosure: String?, link: String?, title: String?): String? = (guid ?: enclosure ?: link ?: title)?.let { "$feedUrl#$it" }

public fun parseFeed(feedUrl: String, xml: String, now: Long): ParsedFeed {
    val root = Ksoup.parse(xml, parser = Parser.xmlParser()).children().firstOrNull()
    val atom = root?.tagName().equals("feed", true)
    val channel = when {
        atom -> root
        root?.tagName().equals("rss", true) -> root?.kid("channel")
        else -> null
    } ?: throw IllegalArgumentException("not an RSS or Atom feed")
    val title = channel.txt("title") ?: feedUrl
    val link = if (atom) channel.kids("link").firstOrNull { it.at("rel").let { r -> r == null || r == "alternate" } }?.at("href") else channel.txt("link")
    val image = channel.kid("itunes:image")?.at("href") ?: channel.kid("image")?.txt("url")
    val entries = if (atom) channel.kids("entry") else channel.kids("item")
    val items = entries.mapNotNull { e ->
        val enclosure = if (atom) e.kids("link").firstOrNull { it.at("rel").equals("enclosure", true) } ?: e.kid("media:content") else e.kid("enclosure") ?: e.kid("media:content")
        val encUrl = if (atom && enclosure?.tagName().equals("link", true)) enclosure?.at("href") else enclosure?.at("url")
        val itemLink = if (atom) e.kids("link").firstOrNull { it.at("rel").let { r -> r == null || r == "alternate" } }?.at("href") else e.txt("link")
        val itemTitle = e.txt("title")
        val url = encUrl ?: itemLink ?: feedUrl
        if (itemTitle == null && encUrl == null && itemLink == null) return@mapNotNull null
        val group = e.kid("media:group")
        val id = rssItemId(feedUrl, e.txt(if (atom) "id" else "guid"), encUrl, itemLink, itemTitle) ?: return@mapNotNull null
        val video = enclosure?.at("type")?.startsWith("video/") == true || (atom && group != null)
        FeedItem(
            source = RSS_SOURCE,
            itemId = id,
            creatorId = feedUrl,
            creatorName = title,
            type = if (video) ContentType.VIDEO else ContentType.PODCAST,
            title = itemTitle ?: url,
            url = url,
            thumbnail = e.kid("itunes:image")?.at("href") ?: e.kid("media:thumbnail")?.at("url")
                ?: group?.kid("media:thumbnail")?.at("url") ?: image,
            durationSeconds = parseDuration(e.txt("itunes:duration")),
            publishedAtMillis = parseDate(if (atom) e.txt("published") ?: e.txt("updated") else e.txt("pubDate"), now),
            fetchedAtMillis = now,
            chaptersUrl = e.kid("podcast:chapters")?.takeIf { it.at("type").let { t -> t == null || t.contains("json", true) } }?.at("url"),
            transcripts = encodeTranscripts(
                e.kids("podcast:transcript").mapNotNull { t ->
                    t.at("url")?.let { TranscriptRef(it, t.at("type")) }
                },
            ),
        )
    }
    return ParsedFeed(title, link, image, items)
}

/** What a round got from a feed: the [bytes] of its body, 0 when the server sent none, the [items] to write, none when it did not change, and what goes [alongside] them in the same transaction. */
internal class FetchedFeed(val bytes: Int, val items: List<FeedItem>, val alongside: (suspend () -> Unit)?)

/** Fetches RSS and Atom feeds for a round and for a new follow. */
internal class RssFeeds(
    private val http: HttpClient,
    private val network: AppNetwork,
    private val feed: FeedDao,
    private val checks: FeedChecks,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
) {
    /** [validators]: null when the server gave none or the address was [hidden]. */
    private class Answer(val body: ByteArray, val validators: FeedValidators?, val hidden: Boolean)

    /** Fetches and parses the feed at [feedUrl] (at most 8 MB); an item keeps the publish time first stored for it. */
    suspend fun fetch(feedUrl: String): ParsedFeed = read(feedUrl, fullAnswer(feedUrl).body, clock()).first

    /**
     * Like [fetch] for a followed feed, but one that did not change since its last full pass is neither parsed nor written: the server says so
     * (304), or the body is the same. [collects] is [smartCollection]; null asks for everything and reads it whatever is remembered.
     */
    suspend fun refresh(feedUrl: String, collects: String?): FetchedFeed {
        // why: until then nobody knows whether the user hides their address, and the request would wait here anyway
        network.awaitStored()
        val known = collects?.let { checks.of(feedUrl, it) }
        val answer = ask(feedUrl, known?.validators?.takeIf { it.last(clock()) })
        val now = clock()
        if (known != null && answer == null) return FetchedFeed(0, emptyList(), checks.unchanged(feedUrl, known, known.validators, now))
        checkNotNull(answer)
        val hash = answer.body.toByteString().sha256().hex()
        if (known?.body == hash) {
            // why: behind a proxy or a tunnel no validator is kept, and those of the open address wait for it
            return FetchedFeed(answer.body.size, emptyList(), checks.unchanged(feedUrl, known, if (answer.hidden) known.validators else answer.validators, now))
        }
        val (parsed, settled) = read(feedUrl, answer.body, now)
        // why: a publish time cut to now is another one in the next round, so that feed has to be read again
        if (!settled) return FetchedFeed(answer.body.size, parsed.items, null)
        val check = FeedCheck(
            FEED_PARSER_VERSION,
            hash,
            rows = parsed.items.distinctBy { it.itemId }.size,
            rowsAtMillis = now,
            undated = parsed.items.any { it.publishedAtMillis == null },
            answer.validators,
        )
        return FetchedFeed(answer.body.size, parsed.items) { checks.wrote(feedUrl, parsed.items, check, now) }
    }

    /** Drops what is remembered of [feedUrl], for one no longer followed. */
    suspend fun forget(feedUrl: String): Unit = checks.forget(feedUrl)

    private suspend fun fullAnswer(feedUrl: String): Answer = checkNotNull(ask(feedUrl, null))

    /** The answer of [feedUrl], null when it is a 304 to [validators]. */
    private suspend fun ask(feedUrl: String, validators: FeedValidators?): Answer? {
        var hop = feedUrl
        var conditional = false
        val route = network.settings
        var hidden = false
        return http.followRedirects(
            feedUrl,
            headersFor = { url ->
                hop = url
                // why: read for each request, since the route can change while the round runs
                if (network.addressHidden) hidden = true
                val headers = validators?.takeIf { it.from == url && !hidden }?.headers().orEmpty()
                conditional = headers.isNotEmpty()
                headers
            },
        ) { res ->
            if (conditional && res.status == HttpStatusCode.NotModified) return@followRedirects null
            require(res.status.isSuccess()) { "HTTP ${res.status.value} from $feedUrl" }
            val body = if ((res.contentLength() ?: 0) > MAX_FEED_BYTES) null else res.bodyAsChannel().readCapped(MAX_FEED_BYTES)
            requireNotNull(body) { "feed is larger than 8 MB: $feedUrl" }
            // why: a route that changed while the answer came may have shown the server either address
            hidden = hidden || network.addressHidden || network.settings != route
            // why: a tag given for a tag goes on where that one began, or a server that changes it every time could follow this device for good
            val since = validators?.takeIf { conditional }?.atMillis ?: clock()
            Answer(body, if (hidden) null else FeedValidators.of(hop, res.headers, since), hidden)
        }
    }

    /** The feed, and whether the next round would read the same from this [body]. */
    private suspend fun read(feedUrl: String, body: ByteArray, now: Long): Pair<ParsedFeed, Boolean> {
        val parsed = parseFeed(feedUrl, body.decodeToString(), now)
        val settled = parsed.items.none { it.publishedAtMillis == now }
        if (settled) return parsed to true
        // why: a future date is clamped to now, and without the stored time it would move to the newest refresh on every fetch
        val items = parsed.items.map { item ->
            if (item.publishedAtMillis != now) return@map item
            val first = feed.get(RSS_SOURCE, item.itemId)?.publishedAtMillis ?: return@map item
            item.copy(publishedAtMillis = first)
        }
        return parsed.copy(items = items) to false
    }
}

public fun normalizeFeedUrl(input: String): String {
    val s = input.trim()
    val url = if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(s) && !Regex("^[^/]+:\\d+(/|$)").containsMatchIn(s)) s else "https://$s"
    require(url.startsWith("http://", true) || url.startsWith("https://", true)) { "not an http(s) URL: $input" }
    return url
}
