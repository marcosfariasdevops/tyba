package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SAVEPOINT_ROWS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.isFresh
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWordsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import okio.ByteString.Companion.encodeUtf8

/** What [parseFeed] makes of a feed. Raise it with every change that gives another row for the same feed, or the rows of unchanged feeds keep the old one. */
internal const val FEED_PARSER_VERSION: Int = 1

// why: a server that wrongly says "not modified" hides new episodes, and a validator is an id it can know this device by, so neither lasts longer
private const val VALIDATORS_LAST_MILLIS = DAY_MILLIS

/** How old the fetch time of rows that are still listed gets before they are stamped again. */
// why: a stamp rewrites the row here and sends it to every synced device, and smart updates check most channels once a day or less, so a day
// would save them nothing; an app from before this prunes a peer's rows 90 days after their stamp, which a week leaves far off
internal const val ROWS_AGE_MILLIS: Long = 7 * DAY_MILLIS

private const val MAX_VALIDATOR_CHARS = 512

// why: no language has an empty tag, so the row is never taken for a title
private const val CHECK_LANGUAGE = ""

/**
 * What the server at [from] said its answer can be asked for by; only that address gets them back. [atMillis] is when it first answered a request
 * without any, which began the chain these belong to.
 */
@Serializable
internal data class FeedValidators(val from: String, val etag: String?, val lastModified: String?, val atMillis: Long) {
    fun headers(): Map<String, String> = buildMap {
        etag?.let { put(HttpHeaders.IfNoneMatch, it) }
        lastModified?.let { put(HttpHeaders.IfModifiedSince, it) }
    }

    fun last(now: Long): Boolean = isFresh(atMillis, now, VALIDATORS_LAST_MILLIS)

    companion object {
        /** The validators in [headers], null when there are none. */
        fun of(from: String, headers: Headers, now: Long): FeedValidators? {
            val etag = headers[HttpHeaders.ETag]?.takeIf(::fitsAHeader)
            val lastModified = headers[HttpHeaders.LastModified]?.takeIf(::fitsAHeader)
            return if (etag == null && lastModified == null) null else FeedValidators(from, etag, lastModified, now)
        }

        // why: the HTTP client refuses a header with other characters, which would fail the feed
        private fun fitsAHeader(value: String) = value.length in 1..MAX_VALIDATOR_CHARS && value.all { it in ' '..'~' }
    }
}

/**
 * What the last full pass over an RSS feed read and wrote: the body with hash [body], read by [parser] and collected by the smart playlists of
 * [collects] ([smartCollection]), gave [rows] rows, all stamped [rowsAtMillis] ([FeedChecks.wrote] sets the time they kept).
 */
@Serializable
internal data class FeedCheck(
    val parser: Int,
    val body: String,
    val rows: Int,
    val rowsAtMillis: Long,
    /** Some row has no publish time, so the lists order it by when it was fetched. */
    val undated: Boolean,
    val validators: FeedValidators?,
    /** Set by [FeedChecks.wrote]. */
    val collects: String = "",
    /** A hash of the ids of the rows, set by [FeedChecks.wrote]. */
    val ids: String = "",
)

/**
 * Remembers a [FeedCheck] per feed. It lives in `text_variants`, a table that neither syncs nor goes into a backup and that is pruned by age: what
 * a server sent this device must not reach another one, which would also take rows it lacks for written (docs/network.md).
 */
internal class FeedChecks(private val db: TybaDatabase, private val prefs: PrefStore) {
    private val feed: FeedDao get() = db.feed()
    private val variants: TextVariantDao get() = db.textVariants()

    /** The check of [feedUrl] when it still holds: same parser, same [collects], and every row it wrote is there as it was written. */
    suspend fun of(feedUrl: String, collects: String): FeedCheck? {
        val text = variants.get(RSS_SOURCE, TextVariantKind.SERIES, feedUrl, CHECK_LANGUAGE)?.title ?: return null
        val check = runCatching { lenientJson.decodeFromString<FeedCheck>(text) }.getOrNull() ?: return null
        if (check.parser != FEED_PARSER_VERSION || check.collects != collects) return null
        // why: a row that was pruned or removed no longer carries the time, whatever took it; one whose content a peer changed took the check with it (forgetFeedCheck)
        if (feed.countFetchedAt(RSS_SOURCE, feedUrl, check.rowsAtMillis) == check.rows) return check
        // why: a peer stamps the rows too, and reading the feed in full for that would make two devices keep each other reading it
        val at = feed.newestFetchedAt(RSS_SOURCE, feedUrl) ?: return null
        return check.copy(rowsAtMillis = at).takeIf { idsHash(feed.idsFetchedAt(RSS_SOURCE, feedUrl, at)) == check.ids }
    }

    private fun idsHash(ids: Collection<String>): String = ids.sorted().joinToString("\n").encodeUtf8().sha256().hex()

    /** Remembers a full pass that read [items]; call in the transaction that writes its rows, after they are offered to the smart playlists. */
    suspend fun wrote(feedUrl: String, items: List<FeedItem>, check: FeedCheck, now: Long) {
        val ids = items.mapTo(HashSet()) { it.itemId }
        // why: the rows may keep the time of an earlier pass (FeedWrites), all of them the same one
        val at = ids.firstOrNull()?.let { feed.get(RSS_SOURCE, it) }?.fetchedAtMillis ?: now
        // why: a row that just left the feed has that time too, and would be counted and stamped on with the others instead of ageing out
        val left = feed.idsFetchedAt(RSS_SOURCE, feedUrl, at) - ids
        for (chunk in left.chunked(SAVEPOINT_ROWS)) feed.setFetchedAt(RSS_SOURCE, chunk, at - 1)
        // why: the collection is read here and not when the round began, since the write collects by the rules and hidden words of now
        remember(feedUrl, check.copy(ids = idsHash(ids), rowsAtMillis = at, collects = smartCollection(db, prefs)), now)
    }

    private suspend fun remember(feedUrl: String, check: FeedCheck, now: Long) {
        variants.upsert(TextVariant(RSS_SOURCE, feedUrl, CHECK_LANGUAGE, lenientJson.encodeToString(check), fetchedAtMillis = now, kind = TextVariantKind.SERIES))
    }

    suspend fun forget(feedUrl: String) = forgetFeedCheck(variants, feedUrl)

    /**
     * What an unchanged feed still writes, null for nothing: its rows count as fetched [now] when that is [ROWS_AGE_MILLIS] old or orders undated ones, and
     * [validators] are kept when they are new or the old ones ran out.
     */
    fun unchanged(feedUrl: String, known: FeedCheck, validators: FeedValidators?, now: Long): (suspend () -> Unit)? {
        val stamp = known.undated || !isFresh(known.rowsAtMillis, now, ROWS_AGE_MILLIS)
        val old = known.validators
        val kept = if (old != null && old.last(now) && old == validators?.copy(atMillis = old.atMillis)) old else validators
        if (!stamp && kept == old) return null
        return write@{
            // why: a peer's edit that came while the feed was asked for made the check go, and it must not come back
            if (variants.get(RSS_SOURCE, TextVariantKind.SERIES, feedUrl, CHECK_LANGUAGE) == null) return@write
            if (stamp) feed.setFetchedAt(RSS_SOURCE, feedUrl, known.rowsAtMillis, now)
            remember(feedUrl, known.copy(rowsAtMillis = if (stamp) now else known.rowsAtMillis, validators = kept), now)
        }
    }
}

/** Drops what is remembered of [feedUrl], so the next round reads it in full: sync calls it when a peer's row brought other content, whose stamp can be the same. */
internal suspend fun forgetFeedCheck(variants: TextVariantDao, feedUrl: String): Unit = variants.delete(RSS_SOURCE, TextVariantKind.SERIES, feedUrl, CHECK_LANGUAGE)

// why: every round offers the items it fetched to the smart playlists, so what a hidden word kept out, or a playlist that came by sync, is
// collected by the next one; an unchanged feed offers nothing, so a change here makes the round read it in full

/** What the smart playlists take from a feed, as a short key: their rules and the hidden words. */
internal suspend fun smartCollection(db: TybaDatabase, prefs: PrefStore): String {
    val smart = db.playlists().listSmart()
    if (smart.isEmpty()) return ""
    return "${prefs.prefValue(HiddenWordsPref)}${smart.map { it.id to it.rules }}".encodeUtf8().sha256().hex()
}
