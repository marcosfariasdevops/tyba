package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import io.gitlab.marcosfariasdev.tyba.extensionapi.Creator
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha256Of
import kotlinx.coroutines.flow.Flow

/** Where an [ExternalId] came from (ADR 0006). */
public enum class ExternalIdOrigin { URL, EXTENSION, USER, SERVICE }

/** An id of a local thing ([localKey]) in another catalogue ([scheme]), such as a series' id on a tracker (ADR 0006). */
@Entity(tableName = "external_ids", primaryKeys = ["localKey", "scheme"])
public data class ExternalId(
    val localKey: String,
    val scheme: String,
    val id: String,
    val origin: ExternalIdOrigin,
    val confirmed: Boolean,
    val updatedAtMillis: Long,
)

/** The [ExternalId.localKey] of each local thing that can have external ids (ADR 0006). */
public object LocalKeys {
    /** A channel or series as a media link member or subscription; the same channel in two media links has one set of ids. */
    public fun member(key: MemberKey): String = "member|" + key.kind + "|" + key.source + "|" + key.refId

    /** A tracked work. */
    public fun tracked(source: String, seriesId: String): String = "tracked|$source|$seriesId"

    /** One entry (an episode, a chapter) of a source. */
    public fun entry(source: String, itemId: String): String = "entry|$source|$itemId"
}

/** An external id as "scheme:id". */
public data class ExternalRef(val scheme: String, val id: String) {
    override fun toString(): String = "$scheme:$id"

    public companion object {
        /** [s] split at its first ':'; null when there is none or either part is blank. */
        public fun parse(s: String): ExternalRef? {
            val i = s.indexOf(':')
            if (i < 0) return null
            val scheme = s.substring(0, i)
            val id = s.substring(i + 1)
            return if (scheme.isBlank() || id.isBlank()) null else ExternalRef(scheme, id)
        }
    }
}

private val youtubeChannel = Regex("""^(?i:https?://(?:www\.|m\.)?youtube\.com)/channel/(UC[A-Za-z0-9_-]{22})(?:[/?#].*)?$""")
private val twitchChannel = Regex("""^(?i:https?://(?:www\.|m\.)?twitch\.tv)/([A-Za-z0-9_]{1,25})(?:[/?#].*)?$""")
private val twitchReserved = setOf(
    "directory", "videos", "settings", "p", "search", "downloads", "jobs", "store", "turbo", "subscriptions", "inventory", "wallet",
    "friends", "messages", "drops", "prime", "login", "signup", "privacy", "legal", "team", "moderator", "popout", "clip",
)

/**
 * The official platform id in [url], read without the network (ADR 0006): a YouTube /channel/UC... link gives `youtube:<id>`, a Twitch
 * channel link `twitch:<login>` (lowercased). Handles, /user/, /c/, video links and anything else give null.
 */
public fun externalIdOf(url: String): ExternalRef? {
    val u = url.trim()
    youtubeChannel.matchEntire(u)?.let { return ExternalRef("youtube", it.groupValues[1]) }
    val login = twitchChannel.matchEntire(u)?.groupValues?.get(1)?.lowercase() ?: return null
    return if (login in twitchReserved) null else ExternalRef("twitch", login)
}

/** The first 5 lowercase hex digits of SHA-256 over "scheme:id" (ADR 0006): what a lookup sends instead of the id. */
public fun hashPrefix(scheme: String, id: String): String = sha256Of("$scheme:$id".encodeToByteArray())
    .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }.take(5)

@Dao
public interface ExternalIdDao {
    @Query("SELECT * FROM external_ids WHERE localKey = :localKey ORDER BY scheme")
    public fun observe(localKey: String): Flow<List<ExternalId>>

    @Query("SELECT * FROM external_ids WHERE localKey = :localKey AND scheme = :scheme")
    public suspend fun get(localKey: String, scheme: String): ExternalId?

    @Query("SELECT * FROM external_ids WHERE localKey LIKE 'tracked|%'")
    public fun observeTracked(): Flow<List<ExternalId>>

    @Query("SELECT * FROM external_ids ORDER BY localKey, scheme")
    public suspend fun list(): List<ExternalId>

    @Upsert public suspend fun put(row: ExternalId)

    @Upsert public suspend fun putAll(rows: List<ExternalId>)

    @Query("DELETE FROM external_ids WHERE localKey = :localKey AND scheme = :scheme")
    public suspend fun delete(localKey: String, scheme: String)

    @Query("DELETE FROM external_ids")
    public suspend fun deleteAll()
}

// why: an automatic id never beats one the user or the service gave, and the extension's own claim beats a guess from the url
private fun ExternalIdOrigin.rank(): Int = when (this) {
    ExternalIdOrigin.URL -> 0
    ExternalIdOrigin.EXTENSION -> 1
    ExternalIdOrigin.SERVICE -> 2
    ExternalIdOrigin.USER -> 3
}

/** Stores automatic [ids] ([origin] URL or EXTENSION, unconfirmed) for [localKey]; a USER, SERVICE or confirmed row, or a higher origin, stays. */
internal suspend fun TybaDatabase.rememberExternalIds(clock: () -> Long, localKey: String, ids: Map<String, String>, origin: ExternalIdOrigin) {
    for ((scheme, id) in ids) {
        val old = externalIds().get(localKey, scheme)
        if (old != null && (old.confirmed || old.origin.rank() > origin.rank())) continue
        // why: the same id again would only bump the time and send a sync change on every refresh
        if (old != null && old.id == id && old.origin == origin) continue
        externalIds().put(ExternalId(localKey, scheme, id, origin, confirmed = false, updatedAtMillis = clock()))
    }
}

/** The platform id in [url], if any, for [key] with origin URL. */
internal suspend fun TybaDatabase.rememberUrlId(clock: () -> Long, key: MemberKey, url: String?) {
    val ref = url?.let(::externalIdOf) ?: return
    rememberExternalIds(clock, LocalKeys.member(key), mapOf(ref.scheme to ref.id), ExternalIdOrigin.URL)
}

/** What a channel header read from the source says: the id in its url (URL) and the ids it declares (EXTENSION). */
internal suspend fun TybaDatabase.rememberCreatorIds(clock: () -> Long, source: String, creator: Creator, creatorId: String = creator.id) {
    val key = MemberKey(source, SubscriptionKind.CHANNEL, creatorId)
    rememberUrlId(clock, key, creator.url)
    rememberExternalIds(clock, LocalKeys.member(key), creator.externalIds, ExternalIdOrigin.EXTENSION)
}

/** What a series header read from the source says: the id in its url (URL) and the ids it declares (EXTENSION). */
internal suspend fun TybaDatabase.rememberSeriesIds(clock: () -> Long, source: String, series: Series, seriesId: String = series.id) {
    val key = MemberKey(source, SubscriptionKind.SERIES, seriesId)
    rememberUrlId(clock, key, series.url)
    rememberExternalIds(clock, LocalKeys.member(key), series.externalIds, ExternalIdOrigin.EXTENSION)
}
