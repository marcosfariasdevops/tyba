package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.parser.Parser
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.getCapped
import io.ktor.client.request.get
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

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

private fun parseInstant(v: String, rfc: String): Long? = runCatching { java.time.ZonedDateTime.parse(rfc, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrNull()
    ?: runCatching { OffsetDateTime.parse(v).toInstant().toEpochMilli() }.getOrNull()
    ?: runCatching { Instant.parse(v).toEpochMilli() }.getOrNull()
    ?: parseLenient(v)

private val lenientDateTime: DateTimeFormatter = DateTimeFormatterBuilder().parseCaseInsensitive()
    .appendPattern("d ").appendPattern("[MMMM][MMM]").appendPattern(" yyyy HH:mm[:ss]")
    .toFormatter(Locale.ENGLISH)
private val lenientDate: DateTimeFormatter = DateTimeFormatterBuilder().parseCaseInsensitive()
    .appendPattern("d ").appendPattern("[MMMM][MMM]").appendPattern(" yyyy")
    .toFormatter(Locale.ENGLISH)
private val isoLocal: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd['T'][' ']HH:mm[:ss]", Locale.ROOT)
private val trailingZone = Regex("""\s*(Z|UTC|GMT|UT|[+-]\d{2}:?\d{2}|[A-Za-z]{2,4})$""", RegexOption.IGNORE_CASE)

private fun zoneOffset(token: String): ZoneOffset? = when {
    token.uppercase() in setOf("Z", "UT", "UTC", "GMT") -> ZoneOffset.UTC
    token[0] == '+' || token[0] == '-' -> runCatching { ZoneOffset.of(if (token.length == 5) token.substring(0, 3) + ":" + token.substring(3) else token) }.getOrNull()
    else -> zones[token.uppercase()]?.let { ZoneOffset.of(it.substring(0, 3) + ":" + it.substring(3)) }
}

private fun parseLenient(raw: String): Long? {
    // why: a wrong or missing weekday is common in hand-written feeds and must not drop the date
    val v = raw.replace(Regex("^[A-Za-z]{3,9},\\s*"), "").trim()
    val zone = trailingZone.find(v)?.takeIf { v.length > it.value.length }?.let { m -> zoneOffset(m.groupValues[1])?.let { it to v.substring(0, m.range.first).trim() } }
    val (offset, body) = zone ?: (ZoneOffset.UTC to v)
    return runCatching { LocalDateTime.parse(body, lenientDateTime).toInstant(offset).toEpochMilli() }.getOrNull()
        ?: runCatching { LocalDateTime.parse(body, isoLocal).toInstant(offset).toEpochMilli() }.getOrNull()
        ?: runCatching { LocalDate.parse(body, lenientDate).atStartOfDay().toInstant(offset).toEpochMilli() }.getOrNull()
        ?: runCatching { LocalDate.parse(body).atStartOfDay().toInstant(offset).toEpochMilli() }.getOrNull()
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
        val enclosure = if (atom) e.kids("link").firstOrNull { it.at("rel").equals("enclosure", true) } ?: e.kid("media:content") else e.kid("enclosure") ?: e.kid("media:content")
        val encUrl = if (atom && enclosure?.tagName().equals("link", true)) enclosure?.at("href") else enclosure?.at("url")
        val itemLink = if (atom) e.kids("link").firstOrNull { it.at("rel").let { r -> r == null || r == "alternate" } }?.at("href") else e.txt("link")
        val itemTitle = e.txt("title")
        val url = encUrl ?: itemLink ?: feedUrl
        if (itemTitle == null && encUrl == null && itemLink == null) return@mapNotNull null
        val group = e.kid("media:group")
        val guid = e.txt(if (atom) "id" else "guid") ?: encUrl ?: itemLink ?: itemTitle ?: return@mapNotNull null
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
            transcripts = encodeTranscripts(
                e.kids("podcast:transcript").mapNotNull { t ->
                    t.at("url")?.let { TranscriptRef(it, t.at("type")) }
                },
            ),
        )
    }
    return ParsedFeed(title, link, image, items)
}

private const val MAX_FEED_BYTES = 8L * 1024 * 1024

public suspend fun Library.fetchFeed(feedUrl: String): ParsedFeed {
    val xml = requireNotNull(http.getCapped(feedUrl, MAX_FEED_BYTES)) { "feed is larger than 8 MB: $feedUrl" }.decodeToString()
    val now = clock()
    val parsed = parseFeed(feedUrl, xml, now)
    // why: a future date is clamped to now, and without the stored time it would move to the newest refresh on every fetch
    return parsed.copy(
        items = parsed.items.map { item ->
            if (item.publishedAtMillis != now) return@map item
            val first = db.feed().get(RSS_SOURCE, item.itemId)?.publishedAtMillis ?: return@map item
            item.copy(publishedAtMillis = first)
        },
    )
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
        RSS_SOURCE,
        url,
        name = feed.title,
        url = feed.link,
        avatar = feed.image,
        addedAtMillis = db.subscriptions().get(RSS_SOURCE, url)?.addedAtMillis ?: now,
        lastRefreshMillis = now,
    )
    db.subscriptions().upsert(sub)
    rememberUrlId(sub.memberKey, sub.url)
    storeFeed(feed.items)
    return sub
}
