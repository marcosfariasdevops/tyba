package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

public const val SEARCH_TRIGGER_SETTING: String = "search.trigger"
public const val SEARCH_KEY_PREFIX: String = "search.key." // + source key (e.g. "yt.ext" or "x#live")
public val SEARCH_TRIGGERS: List<String> = listOf("!", ":", "%")
public const val DEFAULT_SEARCH_TRIGGER: String = "!"

public val SearchTriggerPref: Pref<String> =
    Pref(SEARCH_TRIGGER_SETTING, PrefScope.SYNCED, DEFAULT_SEARCH_TRIGGER, { it }) { it.takeIf { v -> v in SEARCH_TRIGGERS } }

public fun searchKeyPref(source: String): Pref<String> = stringPref(SEARCH_KEY_PREFIX + source, PrefScope.SYNCED)

public fun Library.searchKeyOverrides(): Flow<Map<String, String>> =
    db.settings().observePrefix(SEARCH_KEY_PREFIX).map { rows ->
        rows.filter { it.key.startsWith(SEARCH_KEY_PREFIX) }.associate { it.key.removePrefix(SEARCH_KEY_PREFIX) to it.value }
    }

public fun normalizeSearchKey(raw: String): String =
    raw.lowercase().filter { !it.isWhitespace() && it.toString() !in SEARCH_TRIGGERS }

/** The pseudo source behind the `loc` key: it filters the subscriptions Feed instead of searching a source. Its key is renamable like a source's. */
public const val FEED_SEARCH_SOURCE: String = "tyba#feed"

private const val FEED_SEARCH_NAME = "loc"

private val BUILT_IN_KEYS = mapOf("youtube" to "yt", "twitch" to "tw", FEED_SEARCH_NAME to "loc")

/** [names]: source key -> display name, in source order. Overrides win; the rest get a default no other source uses. */
public fun searchKeys(names: Map<String, String>, overrides: Map<String, String>): Map<String, String> {
    val slugs = names.mapValues { (_, n) -> n.lowercase().filter { it.isLetterOrDigit() } }
    val out = LinkedHashMap<String, String>()
    val taken = HashSet<String>(overrides.values)
    for ((source, slug) in slugs) {
        val key = overrides[source] ?: run {
            val others = slugs.filterKeys { it != source }.values
            val k = BUILT_IN_KEYS[slug]?.takeIf { it !in taken }
                ?: (2..slug.length).map { slug.take(it) }.firstOrNull { p -> p !in taken && others.none { it.startsWith(p) } }
                ?: slug.takeIf { it !in taken }
                ?: generateSequence(1) { it + 1 }.map { slug + it }.first { it !in taken }
            taken += k
            k
        }
        out[source] = key
    }
    return out
}

/** [searchKeys] plus the Feed's key, which comes first so a source cannot take its default. */
public fun searchKeysWithFeed(names: Map<String, String>, overrides: Map<String, String>): Map<String, String> =
    searchKeys(mapOf(FEED_SEARCH_SOURCE to FEED_SEARCH_NAME) + names, overrides)

/** "<trigger><key> term" with the Feed's key -> "term" (trimmed, maybe empty); null for anything else. */
public fun parseFeedSearch(text: String, trigger: String, keys: Map<String, String>): String? =
    parseSearchKey("$text ", trigger, keys)?.takeIf { it.first == FEED_SEARCH_SOURCE }?.second?.trim()

/** "<trigger><key> rest" -> (source key, "rest"); null when the text does not start that way or no source has that key. */
public fun parseSearchKey(text: String, trigger: String, keys: Map<String, String>): Pair<String, String>? {
    if (!text.startsWith(trigger)) return null
    val space = text.indexOf(' ')
    if (space < 0) return null
    val key = text.substring(trigger.length, space)
    val source = keys.entries.firstOrNull { it.value.equals(key, ignoreCase = true) }?.key ?: return null
    return source to text.substring(space + 1)
}
