package io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.hasDuration
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.decomposeNfd

/** Names this similar or more (edit distance over the longer length) are the same channel name (docs/library.md). */
public const val NAME_SIMILARITY: Double = 0.8

/** Titles this similar or more are the same video's title. */
public const val TITLE_SIMILARITY: Double = 0.85

/** Two copies of a video last within this many seconds of each other. */
public const val MATCH_DURATION_SECONDS: Long = 2

/** Two copies of a video were published at most this far apart. */
public const val MATCH_PUBLISHED_MILLIS: Long = 3L * 24 * 60 * 60 * 1000

/** A pair of subscriptions is suggested with this many matching videos or more. */
public const val SUGGEST_MIN_MATCHES: Int = 3

// why: a whole-word prefix this short ("tv", "the") says nothing about two channels being one
private const val PREFIX_MIN_LENGTH = 4

// why: a prefix of [PREFIX_MIN_LENGTH] characters has at least this many that are not spaces
private const val START_LENGTH = 3

/** [s] for comparing: lower case, diacritics dropped, punctuation and symbols turned into spaces, whitespace collapsed. */
public fun normalizeText(s: String): String {
    val decomposed = decomposeNfd(s.lowercase())
    val out = StringBuilder(decomposed.length)
    var gap = false
    for (c in decomposed) {
        when (c.category) {
            CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK, CharCategory.ENCLOSING_MARK -> continue
            else -> {}
        }
        if (c.isLetterOrDigit()) {
            if (gap && out.isNotEmpty()) out.append(' ')
            gap = false
            out.append(c)
        } else {
            gap = true
        }
    }
    return out.toString()
}

/** 1 for equal strings, 0 for nothing in common: one minus the edit distance over the longer length. */
public fun similarity(a: String, b: String): Double {
    if (a == b) return 1.0
    val longer = maxOf(a.length, b.length)
    if (longer == 0) return 1.0
    return 1.0 - editDistance(a, b).toDouble() / longer
}

private fun editDistance(a: String, b: String): Int {
    var prev = IntArray(b.length + 1) { it }
    var cur = IntArray(b.length + 1)
    for (i in 1..a.length) {
        cur[0] = i
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
        }
        val t = prev
        prev = cur
        cur = t
    }
    return prev[b.length]
}

/** Whether two channel names are the same name: equal without spaces, one a whole-word prefix of the other, or [NAME_SIMILARITY] alike. */
public fun similarNames(a: String, b: String): Boolean = FoldedName(a).same(FoldedName(b))

/** Whether two titles are the same title once normalized: equal, or [TITLE_SIMILARITY] alike with the same numbers in them. An empty title matches nothing. */
public fun similarTitles(a: String, b: String): Boolean = FoldedTitle(a).same(FoldedTitle(b))

private val NUMBER = Regex("\\d+")

/** A name or title normalized once, with what tells cheaply that it cannot be like another. */
private abstract class Folded(raw: String) {
    val text = normalizeText(raw)

    // why: a bit per character found once or more, and one per character found twice or more; two characters may share a bit, which only makes the refusal rarer
    private val once: Long
    private val twice: Long

    init {
        var seen = 0L
        var again = 0L
        for (c in text) {
            val bit = 1L shl (c.code and (Long.SIZE_BITS - 1))
            again = again or (seen and bit)
            seen = seen or bit
        }
        once = seen
        twice = again
    }

    /** False when the lengths or the characters alone put [other] under [least] alike; true says nothing yet. */
    protected fun canReach(other: Folded, least: Double): Boolean {
        val longer = maxOf(text.length, other.text.length)
        // why: one edit adds, drops or replaces one character, so the distance is at least the length difference and at least the characters one has over the other
        val edits = maxOf(longer - minOf(text.length, other.text.length), over(other), other.over(this))
        return 1.0 - edits.toDouble() / longer >= least
    }

    /** At least how many characters this has over [other]. */
    private fun over(other: Folded): Int = (once and other.once.inv()).countOneBits() + (twice and other.twice.inv()).countOneBits()
}

private class FoldedName(raw: String) : Folded(raw) {
    private val compact = text.replace(" ", "")

    // why: equal names and a whole-word prefix share their first characters, spaces aside, so names that start otherwise need neither check
    private val start = compact.take(START_LENGTH).fold(0L) { packed, c -> (packed shl Char.SIZE_BITS) or c.code.toLong() }

    fun same(other: FoldedName): Boolean {
        if (text.isEmpty() || other.text.isEmpty()) return false
        if (start == other.start && (compact == other.compact || startsWords(other) || other.startsWords(this))) return true
        return canReach(other, NAME_SIMILARITY) && similarity(text, other.text) >= NAME_SIMILARITY
    }

    /** Whether [other] is this name with more words after it. */
    private fun startsWords(other: FoldedName): Boolean = text.length in PREFIX_MIN_LENGTH until other.text.length && other.text[text.length] == ' ' && other.text.startsWith(text)
}

private class FoldedTitle(raw: String) : Folded(raw) {
    private val numbers by lazy(LazyThreadSafetyMode.NONE) { NUMBER.findAll(text).map { it.value }.toList() }

    fun same(other: FoldedTitle): Boolean {
        if (text.isEmpty() || other.text.isEmpty()) return false
        if (text == other.text) return true
        // why: "Episode 10" and "Episode 11" differ by one character but are two videos
        return canReach(other, TITLE_SIMILARITY) && numbers == other.numbers && similarity(text, other.text) >= TITLE_SIMILARITY
    }
}

/** An item with its title normalized once, for comparing it with many. */
private class Norm(val item: FeedItem) {
    val title = FoldedTitle(item.title)
    val duration = item.durationSeconds
    val published = item.publishedAtMillis
}

private fun Norm.matches(o: Norm): Boolean {
    val d1 = duration ?: return false
    val d2 = o.duration ?: return false
    val p1 = published ?: return false
    val p2 = o.published ?: return false
    return item.source != o.item.source && kotlin.math.abs(d1 - d2) <= MATCH_DURATION_SECONDS &&
        kotlin.math.abs(p1 - p2) <= MATCH_PUBLISHED_MILLIS && title.same(o.title)
}

/**
 * Whether [a] and [b] are one video on two sources: similar titles, durations within [MATCH_DURATION_SECONDS] and publish times
 * within [MATCH_PUBLISHED_MILLIS], all known. Says nothing of whether their channels are linked.
 */
public fun sameVideo(a: FeedItem, b: FeedItem): Boolean = Norm(a).matches(Norm(b))

/**
 * The copies among [items] (one creator's uploads, or two subscriptions'): groups of two or more [sameVideo] items, at most one per
 * source. Oldest first, an item joins the first open group whose first item it matches and that has no item of its source yet.
 */
public fun matchGroups(items: List<FeedItem>): List<List<FeedItem>> {
    val sorted = items.filter { it.durationSeconds != null && it.publishedAtMillis != null }
        .sortedWith(compareBy<FeedItem>({ it.publishedAtMillis }, { it.source }, { it.itemId }))
        .map(::Norm)
    val groups = ArrayList<MutableList<Norm>>()
    var open = 0
    for (c in sorted) {
        val p = checkNotNull(c.published)
        // why: sorted by date, so a group whose first item is older than the window can take nothing more
        while (open < groups.size && p - checkNotNull(groups[open][0].published) > MATCH_PUBLISHED_MILLIS) open++
        var joined = false
        for (i in open until groups.size) {
            val g = groups[i]
            if (g.none { it.item.source == c.item.source } && g[0].matches(c)) {
                g += c
                joined = true
                break
            }
        }
        if (!joined) groups += mutableListOf(c)
    }
    return groups.filter { it.size >= 2 }.map { g -> g.map { it.item } }
}

/**
 * Where sources stand for picking a copy: [stored] (the user's order) first, then RSS and [installed] (in install order) not in it.
 */
public fun sourceOrder(stored: List<String>, installed: List<String>): List<String> = (stored + RSS_SOURCE + installed).distinct()

/** The copy to show and play of [copies]: the one on [override] when there is one, else the one whose source comes first in [order]. */
public fun preferredCopy(copies: List<FeedItem>, order: List<String>, override: String?): FeedItem {
    require(copies.isNotEmpty()) { "No copies" }
    copies.firstOrNull { it.source == override }?.let { return it }
    val rank = order.withIndex().associate { (i, s) -> s to i }
    return copies.minWith(compareBy<FeedItem>({ rank[it.source] ?: Int.MAX_VALUE }, { it.source }, { it.itemId }))
}

/** [entry]'s position and finished mark as the history row of [copy], another copy of the same video (docs/library.md). */
public fun HistoryEntry.forCopy(copy: FeedItem): HistoryEntry = copy(
    source = copy.source, itemId = copy.itemId, type = copy.type, title = copy.title, url = copy.url,
    creatorId = copy.creatorId, creatorName = copy.creatorName, thumbnail = copy.thumbnail, thumbnails = copy.thumbnails,
    // why: a paged copy's duration column is its own page count (docs/reader.md), never the other copy's
    durationMillis = if (!copy.type.hasDuration) null else copy.durationSeconds?.let { it * 1000 } ?: durationMillis,
    partId = null, partIndex = null, partCount = null, partsKind = null, entry = copy.entry,
)

/**
 * Of [fresh] (new items of a refresh batch, in the order they would notify), the ones that are news: an item is not when it is
 * [sameVideo] as a [known] item (already in the feed) or an earlier kept item of [fresh], of the same creator by [creatorOf].
 * Items of a subscription in no creator always are.
 */
public fun firstCopies(fresh: List<FeedItem>, known: List<FeedItem>, creatorOf: (SubKey) -> Long?): List<FeedItem> {
    val seen = HashMap<Long, MutableList<Norm>>()
    for (k in known) creatorOf(SubKey(k.source, k.creatorId))?.let { seen.getOrPut(it) { ArrayList() } += Norm(k) }
    return fresh.filter { f ->
        val link = creatorOf(SubKey(f.source, f.creatorId)) ?: return@filter true
        val c = Norm(f)
        val list = seen.getOrPut(link) { ArrayList() }
        if (list.any { it.item.source != f.source && it.matches(c) }) {
            false
        } else {
            list += c
            true
        }
    }
}

/** What makes a [LinkSuggestion] likely (ADR 0006). */
public sealed interface SuggestionEvidence {
    /** A channel pair's same videos on each ([LinkSuggestion.a]'s item first), newest first (docs/library.md). */
    public data class SameVideos(val matches: List<Pair<FeedItem, FeedItem>>) : SuggestionEvidence

    /**
     * A series pair's similar titles; [sharedNumbers] is how many entry numbers both have when they are of one type, null when not.
     * [typeA] and [typeB] are the content types of [LinkSuggestion.a]'s and [LinkSuggestion.b]'s entries, null when not known.
     */
    public data class SimilarTitles(val sharedNumbers: Int?, val typeA: ContentType? = null, val typeB: ContentType? = null) : SuggestionEvidence
}

/** A pair of subscriptions that look like one channel or one work on two sources or in two types, with its [evidence] (ADR 0006 and docs/library.md). */
public data class LinkSuggestion(val a: Subscription, val b: Subscription, val evidence: SuggestionEvidence) {
    val key: String get() = linkPairKey(a.key, b.key)

    /** The same videos of a channel pair; empty for a series pair. */
    val matches: List<Pair<FeedItem, FeedItem>> get() = (evidence as? SuggestionEvidence.SameVideos)?.matches.orEmpty()

    /** How much evidence there is, for ordering: matching videos, or shared entry numbers. */
    val weight: Int get() = when (evidence) {
        is SuggestionEvidence.SameVideos -> evidence.matches.size
        is SuggestionEvidence.SimilarTitles -> evidence.sharedNumbers ?: 0
    }
}

/** How a dismissed pair is remembered: both keys, the smaller first, so the order the pair was found in does not matter. */
public fun linkPairKey(a: SubKey, b: SubKey): String {
    val x = a.source + Char(31) + a.creatorId
    val y = b.source + Char(31) + b.creatorId
    return if (x <= y) x + Char(30) + y else y + Char(30) + x
}

/** Whether [a] and [b] already share a media link or the user dismissed their pair; either way they are not suggested. */
private fun settled(a: Subscription, b: Subscription, links: MediaLinks, dismissed: Set<String>): Boolean {
    val ofA = links.of(a.memberKey).map { it.id }.toSet()
    return links.of(b.memberKey).any { it.id in ofA } || linkPairKey(a.key, b.key) in dismissed
}

/**
 * The pairs of channel [subscriptions] worth checking for a suggestion: different sources, [similarNames], not in one media link
 * already (ADR 0006) and not in [dismissed] ([linkPairKey]s).
 */
public fun nameCandidates(subscriptions: List<Subscription>, links: MediaLinks, dismissed: Set<String>): List<Pair<Subscription, Subscription>> {
    // why: a channel is never paired with a series; series pairs are [seriesCandidates]
    val channels = subscriptions.filter { it.kind == SubscriptionKind.CHANNEL }
    val names = channels.map { FoldedName(it.name) }
    val out = ArrayList<Pair<Subscription, Subscription>>()
    for (i in channels.indices) {
        for (j in i + 1 until channels.size) {
            val a = channels[i]
            val b = channels[j]
            // why: with thousands of follows there are millions of pairs, and nearly all of them end at this cheap refusal
            if (!names[i].same(names[j]) || a.source == b.source) continue
            if (settled(a, b, links, dismissed)) continue
            out += a to b
        }
    }
    return out
}

/** [pair] as a suggestion when [SUGGEST_MIN_MATCHES] or more of its items ([itemsA], [itemsB]) are the same video; null otherwise. */
public fun suggestion(pair: Pair<Subscription, Subscription>, itemsA: List<FeedItem>, itemsB: List<FeedItem>): LinkSuggestion? {
    val (a, b) = pair
    val matches = matchGroups(itemsA + itemsB).mapNotNull { g ->
        val x = g.firstOrNull { it.source == a.source && it.creatorId == a.creatorId }
        val y = g.firstOrNull { it.source == b.source && it.creatorId == b.creatorId }
        if (x != null && y != null) x to y else null
    }.sortedByDescending { it.first.publishedAtMillis }
    return if (matches.size >= SUGGEST_MIN_MATCHES) LinkSuggestion(a, b, SuggestionEvidence.SameVideos(matches)) else null
}

/**
 * The pairs of series [subscriptions] worth checking for a suggestion (ADR 0006): [similarTitles] names, on any sources, not in one
 * media link already and not in [dismissed]. Whether a same-source pair differs in type is [seriesSuggestion]'s to tell.
 */
public fun seriesCandidates(subscriptions: List<Subscription>, links: MediaLinks, dismissed: Set<String>): List<Pair<Subscription, Subscription>> {
    val series = subscriptions.filter { it.kind == SubscriptionKind.SERIES }
    val titles = series.map { FoldedTitle(it.name) }
    val out = ArrayList<Pair<Subscription, Subscription>>()
    for (i in series.indices) {
        for (j in i + 1 until series.size) {
            val a = series[i]
            val b = series[j]
            if (!titles[i].same(titles[j]) || settled(a, b, links, dismissed)) continue
            out += a to b
        }
    }
    return out
}

/**
 * A series' content type: the most common type of its feed [items], else the type cached on its member rows in [links]; null when
 * neither knows (Subscription has no type of its own).
 */
public fun seriesType(series: Subscription, items: List<FeedItem>, links: MediaLinks): ContentType? = items.groupingBy { it.type }.eachCount().maxByOrNull { it.value }?.key
    ?: links.of(series.memberKey).firstNotNullOfOrNull { l -> l.members.firstOrNull { it.key == series.memberKey }?.member?.type }

/**
 * [pair] (from [seriesCandidates]) as a suggestion, its types [typeA] and [typeB] ([seriesType]): on one source only when both types
 * are known and differ; of one type, the evidence counts the entry numbers both [itemsA] and [itemsB] have.
 */
public fun seriesSuggestion(
    pair: Pair<Subscription, Subscription>,
    itemsA: List<FeedItem>,
    itemsB: List<FeedItem>,
    typeA: ContentType?,
    typeB: ContentType?,
): LinkSuggestion? {
    val (a, b) = pair
    val sameType = typeA != null && typeA == typeB
    // why: on one source, two series of one type (or of a type not known) are two works, not one work twice
    if (a.source == b.source && (typeA == null || typeB == null || sameType)) return null
    val shared = if (sameType) {
        val numbers = itemsA.mapNotNull { it.entry?.number }.toSet()
        itemsB.mapNotNull { it.entry?.number }.toSet().count { it in numbers }
    } else {
        null
    }
    return LinkSuggestion(a, b, SuggestionEvidence.SimilarTitles(shared, typeA, typeB))
}
