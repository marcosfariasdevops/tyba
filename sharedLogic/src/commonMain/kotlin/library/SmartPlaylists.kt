package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

@Serializable
public enum class TitleOp { CONTAINS, STARTS_WITH, ENDS_WITH, REGEX }

/** Case-insensitive; [negate] keeps titles that do not meet it. */
@Serializable
public data class TitleCondition(val op: TitleOp, val text: String, val negate: Boolean = false)

@Serializable
public data class SmartChannel(val source: String, val creatorId: String)

/** Every part must hold; an empty set means any (ADR 0023). An item without a duration fails a duration bound. */
@Serializable
public data class SmartRules(
    val channels: Set<SmartChannel> = emptySet(),
    val types: Set<ContentType> = emptySet(),
    val title: List<TitleCondition> = emptyList(),
    val minDurationSeconds: Long? = null,
    val maxDurationSeconds: Long? = null,
) {
    /** Throws [IllegalArgumentException] naming the first problem. */
    public fun validate() {
        for (c in title) {
            require(c.text.isNotBlank()) { "A title condition is empty" }
            if (c.op == TitleOp.REGEX) {
                try {
                    Regex(c.text)
                } catch (e: IllegalArgumentException) {
                    throw IllegalArgumentException("Invalid regex: ${c.text}", e)
                }
            }
        }
        minDurationSeconds?.let { require(it >= 0) { "Minimum duration is negative" } }
        if (minDurationSeconds != null && maxDurationSeconds != null) require(minDurationSeconds <= maxDurationSeconds) { "Minimum duration is above the maximum" }
    }

    public fun matcher(): SmartMatcher = SmartMatcher(this)
}

/** [SmartRules] with its regexes compiled once. An invalid regex (a stored rule can come from restore or sync unvalidated) matches nothing, negated or not. */
public class SmartMatcher internal constructor(private val rules: SmartRules) {
    // why: a stored rule can arrive by restore or sync without validate(); an invalid regex matches nothing, like GroupRule, so one bad playlist never fails a store
    private val title = rules.title.map { c ->
        val test: (String) -> Boolean = when (c.op) {
            TitleOp.CONTAINS -> { t -> t.contains(c.text, ignoreCase = true) }

            TitleOp.STARTS_WITH -> { t -> t.startsWith(c.text, ignoreCase = true) }

            TitleOp.ENDS_WITH -> { t -> t.endsWith(c.text, ignoreCase = true) }

            TitleOp.REGEX -> {
                val r = try {
                    Regex(c.text, RegexOption.IGNORE_CASE)
                } catch (ignored: IllegalArgumentException) {
                    null
                }
                return@map { t: String -> r?.containsMatchIn(t) == true }
            }
        }
        if (c.negate) { t: String -> !test(t) } else test
    }

    public fun matches(source: String, creatorId: String?, type: ContentType, title: String, durationSeconds: Long?): Boolean {
        if (rules.channels.isNotEmpty() && (creatorId == null || SmartChannel(source, creatorId) !in rules.channels)) return false
        if (rules.types.isNotEmpty() && type !in rules.types) return false
        rules.minDurationSeconds?.let { if (durationSeconds == null || durationSeconds < it) return false }
        rules.maxDurationSeconds?.let { if (durationSeconds == null || durationSeconds > it) return false }
        return this.title.all { it(title) }
    }

    public fun matches(e: PlaylistEntry): Boolean = matches(e.source, e.creatorId, e.type, e.title, e.durationSeconds)
    internal fun matches(f: FeedItem): Boolean = matches(f.source, f.creatorId, f.type, f.title, f.durationSeconds)
}

/** Creates the playlist and collects the matching items already in the feed. */
public suspend fun Library.createSmartPlaylist(name: String, rules: SmartRules): Long {
    val n = name.trim()
    require(n.isNotEmpty()) { "Playlist name is blank" }
    rules.validate()
    return db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val id = db.playlists().insert(Playlist(name = n, createdAtMillis = clock(), rules = rules))
            collectSmart(db.feed().list(), checkNotNull(db.playlists().get(id)))
            id
        }
    }
}

/** Items that no longer match stay; [removeUnmatched] drops them. New matches in the feed are collected. */
public suspend fun Library.setSmartRules(id: Long, rules: SmartRules) {
    rules.validate()
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val p = db.playlists().get(id) ?: return@immediateTransaction
            require(p.smart) { "Not a smart playlist" }
            db.playlists().setRules(id, rules)
            collectSmart(db.feed().list(), p.copy(rules = rules))
        }
    }
}

/** An entry with [unmatched] set when its smart playlist's rules no longer match it; always false for other playlists. */
public data class PlaylistItem(val entry: PlaylistEntry, val unmatched: Boolean)

internal fun flagUnmatched(rules: SmartRules?, entries: List<PlaylistEntry>): List<PlaylistItem> {
    val m = rules?.matcher()
    return entries.map { PlaylistItem(it, m != null && !m.matches(it)) }
}

/** Entries in playlist order, flagged against the playlist's current rules. */
public fun Library.playlistItems(id: Long): Flow<List<PlaylistItem>> = combine(db.playlists().observeEntries(id), db.playlists().observe().map { ps -> ps.firstOrNull { it.id == id }?.rules }.distinctUntilChanged()) { entries, rules -> flagUnmatched(rules, entries) }

public suspend fun Library.removeUnmatched(id: Long) {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val rules = db.playlists().get(id)?.rules ?: return@immediateTransaction
            for (i in flagUnmatched(rules, db.playlists().entries(id))) if (i.unmatched) db.playlists().deleteEntry(id, i.entry.source, i.entry.itemId)
        }
    }
}

// why: the item ids go into the query twice, so a chunk stays well under SQLite's bound-parameter limit
private const val KNOWN_CHUNK: Int = 400

/** Call inside a transaction. Appends [allItems] that match and no hidden word or members-only switch hides (ADR 0022, 0026), oldest first, skipping ones already in or removed by hand. */
internal suspend fun Library.collectSmart(allItems: List<FeedItem>, only: Playlist? = null) {
    if (allItems.isEmpty()) return
    val d = distractionsNow()
    val items = if (d.filtersAfterSql(Surface.SMART_PLAYLIST) || d.hideMembersOnly) allItems.filterNot { d.hides(Surface.SMART_PLAYLIST, it.candidate()) } else allItems
    if (items.isEmpty()) return
    val smart = only?.let(::listOf) ?: db.playlists().listSmart()
    if (smart.isEmpty()) return
    val oldestFirst = items.sortedWith(compareBy(nullsLast()) { it.publishedAtMillis })
    val now = clock()
    for (p in smart) {
        val m = checkNotNull(p.rules).matcher()
        val matching = oldestFirst.filter(m::matches)
        if (matching.isEmpty()) continue
        val skip = HashSet<Pair<String, String>>()
        for (ids in matching.map { it.itemId }.distinct().chunked(KNOWN_CHUNK)) db.playlists().knownAmong(p.id, ids).mapTo(skip) { it.source to it.itemId }
        var position = (db.playlists().maxPosition(p.id) ?: -1) + 1
        val add = matching.filter { skip.add(it.source to it.itemId) }
            .map { it.toPlaylistEntry(p.id, position++, now) }
        db.playlists().insertEntries(add)
    }
}
