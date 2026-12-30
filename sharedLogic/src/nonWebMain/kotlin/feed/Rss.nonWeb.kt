package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.followRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.readCapped
import io.ktor.client.HttpClient
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import okio.ByteString.Companion.toByteString

private const val MAX_FEED_BYTES = 8L * 1024 * 1024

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
