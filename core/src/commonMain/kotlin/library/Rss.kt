package io.gitlab.marcosfariasdev.tyba.core.library

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.parser.Parser
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.ktor.client.request.get
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.isSuccess
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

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
    return parseInstant(v, rfc)?.coerceAtMost(now)
}

private fun parseInstant(v: String, rfc: String): Long? {
    return runCatching { java.time.ZonedDateTime.parse(rfc, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrNull()
        ?: runCatching { OffsetDateTime.parse(v).toInstant().toEpochMilli() }.getOrNull()
        ?: runCatching { Instant.parse(v).toEpochMilli() }.getOrNull()
}

private fun parseDuration(s: String?): Long? {
    val parts = s?.trim()?.split(':')?.map { it.trim().toLongOrNull() ?: return null } ?: return null
    if (parts.isEmpty() || parts.size > 3) return null
    return parts.fold(0L) { acc, p -> acc * 60 + p }
}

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
        val enclosure = e.kid("enclosure") ?: e.kid("media:content")
        val encUrl = enclosure?.at("url")
        val itemLink = if (atom) e.kids("link").firstOrNull { it.at("rel").let { r -> r == null || r == "alternate" } }?.at("href") else e.txt("link")
        val itemTitle = e.txt("title")
        val url = encUrl ?: itemLink ?: feedUrl
        if (itemTitle == null && encUrl == null && itemLink == null) return@mapNotNull null
        val group = e.kid("media:group")
        val guid = e.txt(if (atom) "id" else "guid") ?: encUrl ?: itemLink ?: itemTitle!!
        val video = enclosure?.at("type")?.startsWith("video/") == true || (atom && group != null)
        FeedItem(
            source = RSS_SOURCE,
            itemId = "$feedUrl#$guid",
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
            transcripts = encodeTranscripts(e.kids("podcast:transcript").mapNotNull { t ->
                t.at("url")?.let { TranscriptRef(it, t.at("type")) }
            }),
        )
    }
    return ParsedFeed(title, link, image, items)
}

private const val MAX_FEED_BYTES = 8L * 1024 * 1024

public suspend fun Library.fetchFeed(feedUrl: String): ParsedFeed {
    val xml = http.prepareGet(feedUrl).execute { res ->
        require(res.status.isSuccess()) { "HTTP ${res.status.value} from $feedUrl" }
        val bytes = res.bodyAsChannel().readRemaining(MAX_FEED_BYTES + 1).readByteArray()
        require(bytes.size <= MAX_FEED_BYTES) { "feed is larger than 8 MB: $feedUrl" }
        bytes.decodeToString()
    }
    return parseFeed(feedUrl, xml, clock())
}

public fun normalizeFeedUrl(input: String): String {
    val s = input.trim()
    val url = if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(s) && !Regex("^[^/]+:\\d+(/|$)").containsMatchIn(s)) s else "https://$s"
    require(url.startsWith("http://", true) || url.startsWith("https://", true)) { "not an http(s) URL: $input" }
    return url
}

public suspend fun Library.addRssFeed(input: String): Subscription {
    val url = normalizeFeedUrl(input)
    val feed = fetchFeed(url)
    val now = clock()
    val sub = Subscription(
        RSS_SOURCE, url, name = feed.title, url = feed.link, avatar = feed.image,
        addedAtMillis = db.subscriptions().get(RSS_SOURCE, url)?.addedAtMillis ?: now, lastRefreshMillis = now,
    )
    db.subscriptions().upsert(sub)
    storeFeed(feed.items)
    return sub
}
