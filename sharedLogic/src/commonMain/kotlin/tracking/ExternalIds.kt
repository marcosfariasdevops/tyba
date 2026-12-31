package io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha256Of
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey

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
    .toHexString().take(5)
